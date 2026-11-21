package app.quantashare.android

import android.app.Application
import android.util.Log
import androidx.work.Configuration
import app.quantashare.android.data.TransferRepository
import app.quantashare.android.network.QuantaApi
import app.quantashare.android.network.UrlPolicy
import app.quantashare.android.security.AndroidVaultKey
import app.quantashare.android.security.EncryptedFileCache
import app.quantashare.android.security.VaultCipher
import app.quantashare.android.security.GoogleAccountManager
import app.quantashare.android.transfer.AndroidContentAccess
import app.quantashare.android.transfer.TransferCoordinator
import app.quantashare.android.transfer.TransferEngine
import app.quantashare.android.transfer.TransferNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.util.Base64

class QuantaApplication : Application(), Configuration.Provider {
    val graph: AppGraph by lazy { AppGraph(this) }
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setMinimumLoggingLevel(Log.ERROR).setJobSchedulerJobIdRange(1_500_000_000, 1_500_010_000).build()
    override fun onCreate() {
        super.onCreate()
        cacheDir.listFiles()?.filter { it.isFile && it.name.startsWith("quanta-preview-") }?.forEach { it.delete() }
        graph.notifications.createChannel()
        graph.updates.schedule()
    }
}

class AppGraph(application: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val key = AndroidVaultKey()
    private val vault = VaultCipher { key.get() }
    val repository = TransferRepository(application.noBackupFilesDir.resolve("vault"), vault, scope)
    val cache = EncryptedFileCache(application.noBackupFilesDir.resolve("transfers"), vault)
    val api = QuantaApi(UrlPolicy(BuildConfig.API_ORIGIN), webUrls = UrlPolicy(BuildConfig.WEB_ORIGIN))
    val accounts = GoogleAccountManager(application)
    val content = AndroidContentAccess(application.contentResolver)
    val engine = TransferEngine(repository, cache, api, content, refreshCloudIdentity = { accounts.ensureCloudIdentity(repository, api) })
    val notifications = TransferNotifications(application, repository)
    val updates = app.quantashare.android.update.AppUpdates(application)
    val transfers = TransferCoordinator(application, repository, cache, engine, api, content, notifications, scope, refreshCloudIdentity = { accounts.ensureCloudIdentity(repository, api) })
    fun sealSavedState(value: String): String = Base64.getEncoder().encodeToString(vault.encrypt(value.toByteArray(Charsets.UTF_8), "quanta:pending-picker:v1"))
    fun openSavedState(value: String): String {
        require(value.length < 65536)
        val plain = vault.decrypt(Base64.getDecoder().decode(value), "quanta:pending-picker:v1")
        return try { plain.toString(Charsets.UTF_8) } finally { plain.fill(0) }
    }
}
