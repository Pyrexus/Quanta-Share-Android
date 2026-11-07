package app.quantashare.android.update

import android.Manifest
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.quantashare.android.BuildConfig
import app.quantashare.android.MainActivity
import app.quantashare.android.QuantaApplication
import app.quantashare.android.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class UpdateState(val release: AppRelease? = null, val checking: Boolean = false, val downloading: Boolean = false,
    val ready: Boolean = false, val bytes: Long = 0, val message: String? = null, val checkedAt: Long = 0)

/** Release metadata is public. The installed package's signer is the trust anchor for every APK. */
class AppUpdates(private val context: Context) {
    private val preferences = context.getSharedPreferences("quanta.updates", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val downloadManager = context.getSystemService(DownloadManager::class.java)
    private val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false).build()
    private val mutable = MutableStateFlow(UpdateState(release = readRelease(), checkedAt = preferences.getLong("checked_at", 0)))
    val state = mutable.asStateFlow()
    private fun readRelease(): AppRelease? = runCatching { preferences.getString("release", null)?.let { json.decodeFromString<AppRelease>(it) }
        ?.takeIf { ReleasePolicy.newer(it.version, BuildConfig.VERSION_NAME) } }.getOrNull()
    fun schedule() {
        if (BuildConfig.DEBUG) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT))
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("quanta.release-check", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ReleaseCheckWorker>(12, TimeUnit.HOURS).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }
    suspend fun check(force: Boolean = false): Boolean = mutex.withLock {
        if (BuildConfig.DEBUG) { mutable.update { it.copy(message = "Install the release app to receive signed updates.") }; return@withLock true }
        if (!force && System.currentTimeMillis() - preferences.getLong("checked_at", 0) < TimeUnit.HOURS.toMillis(6)) return@withLock true
        mutable.update { it.copy(checking = true, message = null) }
        try {
            val (release, etag) = withContext(Dispatchers.IO) {
                val request = Request.Builder().url(ReleasePolicy.API_URL).header("Accept", "application/vnd.github+json").header("X-GitHub-Api-Version", "2022-11-28")
                    .header("User-Agent", "Quanta-Share/${BuildConfig.VERSION_NAME}")
                preferences.getString("etag", null)?.let { request.header("If-None-Match", it) }
                client.newCall(request.build()).execute().use { response ->
                    when (response.code) {
                        304 -> readRelease() to preferences.getString("etag", null)
                        404 -> null to null
                        200 -> {
                            val body = response.body ?: throw IOException()
                            if (body.contentLength() > 1_048_576) throw IOException()
                            val source = body.source(); source.request(1_048_577)
                            if (source.buffer.size > 1_048_576) throw IOException()
                            val value = ReleasePolicy.select(json.decodeFromString<GitHubRelease>(source.readUtf8()), BuildConfig.VERSION_NAME)
                            value to response.header("ETag")
                        }
                        else -> throw IOException()
                    }
                }
            }
            val now = System.currentTimeMillis()
            // Keep the validator and the metadata it identifies in one atomic update.
            preferences.edit().putLong("checked_at", now).putString("etag", etag).putString("release", release?.let(json::encodeToString)).apply()
            mutable.update { it.copy(release = if (it.downloading || it.ready) it.release else release, checking = false, checkedAt = now,
                message = if (it.downloading || it.ready) it.message else if (release == null) "You're up to date." else null) }
            if (release != null && preferences.getString("notified_version", null) != release.version && notifyUpdate(release, ready = false))
                preferences.edit().putString("notified_version", release.version).apply()
            true
        } catch (cancelled: CancellationException) { mutable.update { it.copy(checking = false) }; throw cancelled }
        catch (_: Exception) { mutable.update { it.copy(checking = false, message = "Couldn't check GitHub. Try again when you're connected.") }; false }
    }
    suspend fun download() = mutex.withLock {
        val release = state.value.release ?: return@withLock
        if (state.value.downloading || state.value.ready) return@withLock
        try {
            withContext(Dispatchers.IO) {
                val oldId = preferences.getLong("download_id", -1)
                if (oldId >= 0) downloadManager.remove(oldId)
                val file = apkFile(release); if (file.exists() && !file.delete()) throw IOException()
                val directory = checkNotNull(file.parentFile)
                if (!directory.isDirectory && !directory.mkdirs()) throw IOException()
                val request = DownloadManager.Request(Uri.parse(release.url)).setTitle("Quanta Share ${release.version}")
                    .setDescription("App update · tap Quanta Share when complete to install")
                    .setMimeType("application/vnd.android.package-archive").setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                    .setAllowedOverMetered(true).setAllowedOverRoaming(false)
                    .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "updates/${file.name}")
                val id = downloadManager.enqueue(request)
                preferences.edit().putLong("download_id", id).putString("download_release", json.encodeToString(release)).apply()
            }
            mutable.update { it.copy(downloading = true, ready = false, bytes = 0, message = "Downloading with Android Download Manager.") }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { mutable.update { it.copy(message = "The update download couldn't start. Check device storage and try again.") } }
    }
    suspend fun refreshDownload() = mutex.withLock {
        val id = preferences.getLong("download_id", -1)
        if (id < 0) return@withLock
        try {
            val release = preferences.getString("download_release", null)?.let { json.decodeFromString<AppRelease>(it) } ?: return@withLock
            if (!ReleasePolicy.newer(release.version, BuildConfig.VERSION_NAME)) {
                withContext(Dispatchers.IO) {
                    downloadManager.remove(id)
                    if (ReleasePolicy.version(release.version) != null) File(context.filesDir, "updates/Quanta-Share-${release.version}.apk").delete()
                }
                preferences.edit().remove("download_id").remove("download_release").apply()
                mutable.update { it.copy(downloading = false, ready = false) }; return@withLock
            }
            withContext(Dispatchers.IO) {
                downloadManager.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
                    if (!cursor.moveToFirst()) throw IOException()
                    val bytes = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    when (cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                        DownloadManager.STATUS_SUCCESSFUL -> {
                            verifyApk(apkFile(release), release)
                            val newlyReady = !state.value.ready
                            mutable.update { it.copy(release = release, downloading = false, ready = true, bytes = bytes, message = "Ready to install. Your files and settings will be kept.") }
                            if (newlyReady) notifyUpdate(release, ready = true)
                        }
                        DownloadManager.STATUS_FAILED -> throw IOException()
                        else -> mutable.update { it.copy(release = release, downloading = true, ready = false, bytes = bytes, message = "Downloading with Android Download Manager.") }
                    }
                }
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) {
            withContext(Dispatchers.IO) { runCatching { downloadManager.remove(id) } }
            preferences.edit().remove("download_id").remove("download_release").apply()
            mutable.update { it.copy(downloading = false, ready = false, message = "The update could not be downloaded or verified. Download it again.") }
        }
    }
    suspend fun installerIntent(): Intent = mutex.withLock {
        val release = state.value.release ?: throw IOException()
        check(state.value.ready)
        if (!context.packageManager.canRequestPackageInstalls()) return@withLock Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
        // External app files are writable by other apps on older Android versions.
        // Verify a private copy so the bytes cannot change between checking and installation.
        val file = try { withContext(Dispatchers.IO) {
            val directory = File(context.filesDir, "updates")
            if (!directory.isDirectory && !directory.mkdirs()) throw IOException()
            val candidate = File(directory, "candidate-${release.version}.apk")
            try {
                apkFile(release).inputStream().use { input -> candidate.outputStream().use { output ->
                    val buffer = ByteArray(65536); var copied = 0L
                    while (true) {
                        val read = input.read(buffer); if (read < 0) break
                        copied += read; if (copied > release.bytes) throw IOException()
                        output.write(buffer, 0, read)
                    }
                } }
                verifyApk(candidate, release)
                val verified = File(directory, "Quanta-Share-${release.version}.apk")
                java.nio.file.Files.move(candidate.toPath(), verified.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
                verified
            } finally { candidate.delete() }
        } } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { mutable.update { it.copy(ready = false, downloading = false, message = "The update couldn't be prepared. Check device storage, then download it again.") }; throw error }
        Intent(Intent.ACTION_VIEW).setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.updates", file), "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    private fun apkFile(release: AppRelease): File {
        require(ReleasePolicy.version(release.version) != null)
        return File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: throw IOException(), "updates/Quanta-Share-${release.version}.apk")
    }
    @Suppress("DEPRECATION")
    private fun verifyApk(file: File, release: AppRelease) {
        require(file.isFile && file.length() == release.bytes)
        release.sha256?.let { expected ->
            val hash = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input -> val buffer = ByteArray(65536); while (true) { val read = input.read(buffer); if (read < 0) break; hash.update(buffer, 0, read) } }
            require(hash.digest().joinToString("") { "%02x".format(it) } == expected)
        }
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val candidate = context.packageManager.getPackageArchiveInfo(file.absolutePath, flags) ?: throw IOException()
        val installed = context.packageManager.getPackageInfo(context.packageName, flags)
        require(candidate.packageName == context.packageName && candidate.versionName == release.version)
        val candidateCode = if (Build.VERSION.SDK_INT >= 28) candidate.longVersionCode else candidate.versionCode.toLong()
        val installedCode = if (Build.VERSION.SDK_INT >= 28) installed.longVersionCode else installed.versionCode.toLong()
        require(candidateCode > installedCode)
        val expected = if (Build.VERSION.SDK_INT >= 28) installed.signingInfo?.apkContentsSigners else installed.signatures
        val actual = if (Build.VERSION.SDK_INT >= 28) candidate.signingInfo?.apkContentsSigners else candidate.signatures
        require(!expected.isNullOrEmpty() && !actual.isNullOrEmpty() && expected.toSet() == actual.toSet())
    }
    private fun notifyUpdate(release: AppRelease, ready: Boolean): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val intent = Intent(context, MainActivity::class.java).putExtra("open_updates", true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(context, NOTIFICATION, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (ready) "Quanta Share update ready" else "Quanta Share ${release.version} is available")
            .setContentText(if (ready) "Tap to install the verified update." else "Tap to review and download the update.")
            .setContentIntent(pending).setAutoCancel(true).build()
        return runCatching { context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification); true }.getOrDefault(false)
    }
    companion object { private const val CHANNEL = "quanta.updates"; private const val NOTIFICATION = 1_499_999_999 }
}

class ReleaseCheckWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val updates = (applicationContext as QuantaApplication).graph.updates
        updates.refreshDownload()
        return if (updates.check()) Result.success() else Result.retry()
    }
}
class UpdateDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE || intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -2) != context.getSharedPreferences("quanta.updates", Context.MODE_PRIVATE).getLong("download_id", -1)) return
        WorkManager.getInstance(context).enqueueUniqueWork("quanta.update-downloaded", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<ReleaseCheckWorker>().build())
    }
}
class UpdateFileProvider : FileProvider()
