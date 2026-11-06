package app.quantashare.android.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.quantashare.android.QuantaApplication
import app.quantashare.android.data.Preferences
import app.quantashare.android.data.CloudIdentity
import app.quantashare.android.data.SelectedFile
import app.quantashare.android.data.ServiceStatus
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.network.ApiException
import app.quantashare.android.network.SharedFile
import app.quantashare.android.util.FileRules
import app.quantashare.android.util.MAX_SAFE_BYTES
import app.quantashare.android.transfer.CloudPublishing
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable data class PendingSave(val token: String? = null, val file: SharedFile? = null, val recordId: String? = null)

class QuantaViewModel(application: Application, private val savedState: SavedStateHandle) : AndroidViewModel(application) {
    val graph = (application as QuantaApplication).graph
    val state = graph.repository.state
    val ready = graph.repository.ready
    val historyError = graph.repository.error
    private val mutable = MutableStateFlow(TransientState())
    val ui = mutable.asStateFlow()
    private val notices = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = notices.asSharedFlow()
    private var inspection: Job? = null
    private var statusCheck: Job? = null
    private var cloudCheck: Job? = null
    private val identityLock = Mutex()
    private var submitting = false
    private val pickerRestored = CompletableDeferred<Unit>()
    private var pendingSave: PendingSave? = null
    var hasHandledLaunchIntent = false
    var abuseEmail: String? = null
        private set
    init {
        guarded {
            try {
                graph.repository.awaitLoaded()
                pendingSave = withContext(Dispatchers.IO) { savedState.get<String>("picker_v1")?.let { Json.decodeFromString<PendingSave>(graph.openSavedState(it)) } }
            } catch (_: Exception) { savedState.remove<String>("picker_v1") }
            finally { pickerRestored.complete(Unit) }
            graph.transfers.recoverQueued(); refreshService()
        }
    }
    suspend fun prepareSave(value: PendingSave) {
        pickerRestored.await()
        val sealed = withContext(Dispatchers.IO) { graph.sealSavedState(Json.encodeToString(value)) }
        savedState["picker_v1"] = sealed; pendingSave = value
    }
    suspend fun pendingSave(): PendingSave? { pickerRestored.await(); return pendingSave }
    fun saved(uri: String?) = guarded {
        pickerRestored.await()
        val pending = pendingSave
        if (uri == null) { savedState.remove<String>("picker_v1"); pendingSave = null; return@guarded }
        if (pending == null) { notice("Choose Save file again to start this download."); return@guarded }
        if (pending.recordId != null) graph.transfers.saveElsewhere(pending.recordId, uri)
        else if (pending.token != null && pending.file != null) graph.transfers.download(pending.token, pending.file, uri)
        savedState.remove<String>("picker_v1"); pendingSave = null
        mutable.update { it.copy(receive = ReceiveState(), route = "TRANSFERS") }
        notice("Download added. We’ll verify it before saving.")
    }
    fun notice(text: String) { notices.tryEmit(text) }
    private fun guarded(block: suspend () -> Unit) = viewModelScope.launch {
        try { block() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { notice("That action could not finish. Check your device storage or connection and try again.") }
    }
    fun refreshService() {
        statusCheck?.cancel()
        mutable.update { it.copy(service = it.service.copy(checking = true)) }
        statusCheck = viewModelScope.launch {
            try {
                val config = graph.api.config()
                abuseEmail = config.abuse_email?.takeIf { it.length <= 254 && android.util.Patterns.EMAIL_ADDRESS.matcher(it).matches() && '\r' !in it && '\n' !in it }
                mutable.update { it.copy(service = ServiceStatus(config.enabled, false, if (!config.enabled) "Sharing is temporarily paused. Your saved links are still here." else null)) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { mutable.update { it.copy(service = ServiceStatus(null, false, "The service could not be reached. Check your connection, then retry.")) } }
        }
    }
    fun preferences(transform: (Preferences) -> Preferences) = guarded {
        val current = graph.repository.state.value.preferences
        val next = transform(current)
        if (next.wifiOnly != current.wifiOnly) graph.transfers.wifiOnly(next.wifiOnly)
        else graph.repository.preferences(transform)
    }
    fun upload(files: List<SelectedFile>) = guarded {
        if (submitting) return@guarded
        submitting = true
        mutable.update { it.copy(incomingSubmitting = true) }
        try {
            if (files.size > 100 && graph.repository.state.value.preferences.batchUpload) { notice("A batch can contain up to 100 files. Select fewer files or turn off Batch upload."); return@guarded }
            ensureIdentity()
            val count = graph.transfers.upload(files, mutable.value.cloudFolderId)
            mutable.update { it.copy(incomingFiles = emptyList(), route = "TRANSFERS") }
            notice("$count file${if (count == 1) "" else "s"} added to transfers.")
        } finally { submitting = false; mutable.update { it.copy(incomingSubmitting = false) } }
    }
    suspend fun selected(uris: List<Uri>): List<SelectedFile> = withContext(Dispatchers.IO) {
        uris.distinct().filter { it.scheme == "content" }.map { uri ->
            val resolver = getApplication<Application>().contentResolver
            var name = "Shared file"; var size = -1L
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIndex >= 0 && !cursor.isNull(nameIndex)) name = cursor.getString(nameIndex).take(4096)
                        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex).takeIf { it in 0..MAX_SAFE_BYTES } ?: -1L
                    }
                }
            }
            SelectedFile(uri.toString(), FileRules.name(name), size, FileRules.mime(runCatching { resolver.getType(uri) }.getOrNull()))
        }
    }
    fun incoming(files: List<SelectedFile>) { mutable.update { it.copy(incomingFiles = files, receive = ReceiveState()) } }
    fun dismissIncoming() { mutable.update { it.copy(incomingFiles = emptyList()) } }
    fun confirmIncoming() { val files = mutable.value.incomingFiles; if (files.isNotEmpty()) upload(files) }
    fun openReceive(input: String = "") {
        inspection?.cancel()
        val normalized = graph.api.urls.normalizeIncomingShare(input) ?: input.take(2048)
        mutable.update { it.copy(receive = ReceiveState(open = true, input = normalized), incomingFiles = emptyList()) }
        if (graph.api.urls.isShareLink(normalized)) inspectLink()
    }
    fun editReceive(input: String) {
        inspection?.cancel()
        mutable.update { it.copy(receive = ReceiveState(open = true, input = input.take(2048))) }
    }
    fun inspectLink() {
        inspection?.cancel()
        val normalized = graph.api.urls.normalizeIncomingShare(mutable.value.receive.input)
        val collectionToken = normalized?.let(graph.api.urls::parseCollection)
        val token = collectionToken ?: normalized?.let(graph.api.urls::parseShare)
        if (token == null) { mutable.update { it.copy(receive = it.receive.copy(error = "Use a full Quanta Share link. Other links can’t be opened here.")) }; return }
        mutable.update { it.copy(receive = it.receive.copy(input = normalized.orEmpty(), loading = true, error = null, file = null, collection = null)) }
        inspection = viewModelScope.launch {
            try {
                if (collectionToken != null) {
                    val collection = graph.api.collection(collectionToken)
                    mutable.update { it.copy(receive = it.receive.copy(loading = false, collection = collection, token = token)) }
                } else {
                    val file = graph.api.share(token).let { it.copy(name = FileRules.name(it.name), mime = FileRules.mime(it.mime)) }
                    mutable.update { it.copy(receive = it.receive.copy(loading = false, file = file, token = token)) }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { mutable.update { it.copy(receive = it.receive.copy(loading = false, error = if (error is ApiException) error.message else "The link could not be checked. Try again when you’re connected.")) } }
        }
    }
    fun dismissReceive() { inspection?.cancel(); mutable.update { it.copy(receive = ReceiveState()) } }
    fun downloaded(token: String, file: SharedFile, destination: String) = guarded {
        graph.transfers.download(token, file, destination)
        mutable.update { it.copy(receive = ReceiveState(), route = "TRANSFERS") }
        notice("Download added. We’ll verify it before saving.")
    }
    fun pause(id: String) = guarded { graph.transfers.pause(id) }
    fun resume(id: String) = guarded { graph.transfers.resume(id) }
    fun cancel(id: String) = guarded { graph.transfers.cancel(id) }
    fun remove(id: String) = guarded { graph.transfers.remove(id); notice("Removed from this device.") }
    fun saveElsewhere(id: String, uri: String) = guarded { graph.transfers.saveElsewhere(id, uri) }
    fun favorite(id: String) = guarded { graph.repository.update(id) { it.copy(favorite = !it.favorite) } }
    fun reset() = guarded { graph.transfers.resetLocal(); notice("Local history cleared.") }
    fun routeConsumed() { mutable.update { it.copy(route = null) } }
    fun openTransfers() { mutable.update { it.copy(route = "TRANSFERS") } }
    private suspend fun ensureIdentity(): CloudIdentity = identityLock.withLock {
        graph.repository.awaitLoaded()
        graph.repository.state.value.cloudIdentity ?: graph.api.createProfile().let { created ->
            var profile = created.profile
            val name = graph.repository.state.value.preferences.displayName
            if (name.isNotBlank()) profile = graph.api.updateProfile(created.token, name)
            CloudIdentity(created.token, profile.id, profile.name).also { graph.repository.cloudIdentity(it) }
        }
    }
    fun refreshCloud() {
        cloudCheck?.cancel()
        mutable.update { it.copy(cloudLoading = true, cloudError = null) }
        cloudCheck = viewModelScope.launch {
            try {
                val identity = ensureIdentity()
                CloudPublishing.sync(graph.repository, graph.api)
                val folder = mutable.value.cloudFolderId
                var listing = graph.api.cloud(identity.token, folder)
                val files = listing.files.toMutableList()
                val folders = listing.folders
                var pages = 0
                while (listing.next_cursor != null && ++pages < 100) {
                    listing = graph.api.cloud(identity.token, folder, listing.next_cursor)
                    files.addAll(listing.files)
                }
                mutable.update { it.copy(cloud = listing.copy(files = files.distinctBy { file -> file.id }, folders = folders), cloudLoading = false) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { mutable.update { it.copy(cloudLoading = false, cloudError = "Quanta Cloud could not sync. Your uploaded files are safe; reconnect and refresh.") } }
        }
    }
    fun browseCloud(id: String?, name: String) { mutable.update { it.copy(cloudFolderId = id, cloudFolderName = name, cloud = app.quantashare.android.network.CloudListing()) }; refreshCloud() }
    fun createFolder(name: String) = guarded { val identity = ensureIdentity(); graph.api.createFolder(identity.token, name, mutable.value.cloudFolderId); refreshCloud() }
    fun renameCloud(id: String, name: String) = guarded { graph.api.renameCloud(ensureIdentity().token, id, name); refreshCloud() }
    fun moveCloud(id: String, folderId: String?) = guarded { graph.api.moveCloud(ensureIdentity().token, id, folderId); refreshCloud(); notice("File moved.") }
    fun removeCloud(id: String) = guarded { graph.api.removeCloud(ensureIdentity().token, id); refreshCloud(); notice("Removed from Quanta Cloud.") }
    fun saveProfile(name: String) = guarded {
        val identity = ensureIdentity(); val profile = graph.api.updateProfile(identity.token, name)
        graph.repository.cloudIdentity(identity.copy(name = profile.name)); graph.repository.preferences { it.copy(displayName = profile.name) }
        notice("Profile saved.")
    }
    fun restoreProfile(token: String) = guarded {
        graph.api.urls.profileToken(token.trim())
        val profile = graph.api.profile(token.trim())
        graph.repository.cloudIdentity(CloudIdentity(token.trim(), profile.id, profile.name)); graph.repository.preferences { it.copy(displayName = profile.name) }
        browseCloud(null, "My Cloud"); notice("Your Quanta Cloud is connected.")
    }
}
