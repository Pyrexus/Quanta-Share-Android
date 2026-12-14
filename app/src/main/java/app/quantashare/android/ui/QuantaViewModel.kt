package app.quantashare.android.ui

import android.app.Application
import android.app.Activity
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
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.network.ApiException
import app.quantashare.android.network.SharedFile
import app.quantashare.android.util.FileRules
import app.quantashare.android.util.MAX_SAFE_BYTES
import app.quantashare.android.util.ExistingUpload
import app.quantashare.android.util.UploadDuplicates
import app.quantashare.android.util.UploadDuplicatePlan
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
import androidx.credentials.exceptions.GetCredentialCancellationException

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
    private data class PendingUploads(val plan: UploadDuplicatePlan, val profileId: String, val folderId: String?, val saveToCloud: Boolean)
    private var pendingUploads: PendingUploads? = null
    private val pickerRestored = CompletableDeferred<Unit>()
    private var pendingSave: PendingSave? = null
    var hasHandledLaunchIntent = false
    var abuseEmail: String? = null
        private set
    init {
        viewModelScope.launch { graph.updates.state.collect { update -> mutable.update { it.copy(update = update) } } }
        guarded {
            try {
                graph.repository.awaitLoaded()
                pendingSave = withContext(Dispatchers.IO) { savedState.get<String>("picker_v1")?.let { Json.decodeFromString<PendingSave>(graph.openSavedState(it)) } }
            } catch (_: Exception) { savedState.remove<String>("picker_v1") }
            finally { pickerRestored.complete(Unit) }
            val currentUser = graph.accounts.currentUser
            if (graph.repository.state.value.cloudIdentity?.firebaseUid?.let { it != currentUser?.uid } == true) {
                graph.repository.cloudIdentity(null)
                graph.repository.preferences { it.copy(displayName = "") }
            }
            mutable.update { it.copy(authSignedIn = currentUser != null) }
            graph.transfers.recoverQueued(); refreshService()
            if (currentUser != null) refreshCloud()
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
    fun checkUpdate() = guarded { graph.updates.check(force = true) }
    fun downloadUpdate() = guarded { graph.updates.download() }
    fun refreshUpdate() = guarded { graph.updates.refreshDownload(); graph.updates.check() }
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
        if (next.saveToCloud && !current.saveToCloud && graph.accounts.currentUser == null) {
            openSettings(); notice("Sign in to save uploads to Cloud.")
        }
        if (next.wifiOnly != current.wifiOnly) graph.transfers.wifiOnly(next.wifiOnly)
        else graph.repository.preferences(transform)
    }
    fun upload(files: List<SelectedFile>) = guarded {
        if (submitting || pendingUploads != null || files.isEmpty()) return@guarded
        submitting = true
        mutable.update { it.copy(incomingSubmitting = true) }
        try {
            if (graph.repository.state.value.preferences.saveToCloud && graph.accounts.currentUser == null) {
                openSettings(); notice("Sign in before uploading to Cloud."); return@guarded
            }
            if (files.size > 100 && graph.repository.state.value.preferences.batchUpload) { notice("A batch can contain up to 100 files. Select fewer files or turn off Batch upload."); return@guarded }
            val identity = ensureIdentity()
            val folderId = mutable.value.cloudFolderId
            val cloud = graph.repository.state.value.preferences.saveToCloud
            val existing = existingUploads(identity, cloud)
            val plan = UploadDuplicates.plan(files, existing)
            if (plan.conflicts.isNotEmpty()) {
                pendingUploads = PendingUploads(plan, identity.id, folderId, cloud)
                mutable.update { it.copy(duplicateUpload = DuplicateUploadPrompt(plan.conflicts, plan.originals.size)) }
            } else enqueueUploads(plan.originals, folderId)
        } finally { submitting = false; mutable.update { it.copy(incomingSubmitting = false) } }
    }
    private suspend fun existingUploads(identity: CloudIdentity, includeCloud: Boolean): List<ExistingUpload> {
        val existing = mutableListOf<ExistingUpload>()
        if (includeCloud) {
            // Read every page freshly; a stale screen or a folder filter can miss existing files.
            var cursor: String? = null
            val visited = mutableSetOf<String>()
            do {
                val page = graph.api.cloud(identity.token, cursor = cursor)
                existing.addAll(page.files.map { ExistingUpload(it.name, it.size, it.share.short_url ?: it.share.url) })
                cursor = page.next_cursor
                check(cursor == null || visited.add(cursor)) { "Cloud returned a repeated page." }
            } while (cursor != null)
            if (graph.accounts.currentUser?.uid != identity.firebaseUid) throw CancellationException("Account changed during duplicate check")
        }
        existing.addAll(graph.repository.state.value.records.filter {
            it.kind == TransferKind.UPLOAD && it.cloudProfileId == identity.id &&
                it.status !in setOf(TransferStatus.CANCELLED, TransferStatus.CANCELLING)
        }.map { ExistingUpload(it.name, it.size, if (it.status == TransferStatus.COMPLETE) it.shortUrl ?: it.shareUrl else null, it.id) })
        return existing
    }
    private suspend fun enqueueUploads(files: List<SelectedFile>, folderId: String?) {
        if (files.isEmpty()) return
        val count = graph.transfers.upload(files, folderId)
        mutable.update { it.copy(incomingFiles = emptyList(), duplicateUpload = null, route = "TRANSFERS") }
        notice("$count file${if (count == 1) "" else "s"} added to transfers.")
    }
    fun dismissDuplicates() {
        if (submitting) return
        pendingUploads = null
        mutable.update { it.copy(duplicateUpload = null) }
    }
    fun resolveDuplicates(makeCopies: Boolean) = guarded {
        if (submitting) return@guarded
        val pending = pendingUploads ?: return@guarded
        submitting = true
        mutable.update { it.copy(incomingSubmitting = true) }
        try {
            val identity = ensureIdentity()
            if (identity.id != pending.profileId || graph.repository.state.value.preferences.saveToCloud != pending.saveToCloud) {
                pendingUploads = null
                mutable.update { it.copy(duplicateUpload = null) }
                notice("Your upload account changed. Confirm the selected files again.")
                return@guarded
            }
            val files = if (makeCopies) pending.plan.copies else pending.plan.originals
            if (files.isNotEmpty()) enqueueUploads(files, pending.folderId)
            else {
                mutable.update { it.copy(incomingFiles = emptyList(), duplicateUpload = null) }
                val existing = pending.plan.existing.distinctBy { it.shareUrl ?: it.recordId ?: it.name }
                val url = existing.singleOrNull()?.shareUrl
                if (url != null) openReceive(url)
                else mutable.update { it.copy(route = if (existing.any { file -> file.recordId != null }) "TRANSFERS" else "LIBRARY") }
                notice("Using the existing file${if (existing.size == 1) "" else "s"}. No duplicate upload was added.")
            }
            pendingUploads = null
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
    fun incoming(files: List<SelectedFile>) {
        if (submitting) { notice("Wait for the current selection to be added first."); return }
        pendingUploads = null
        mutable.update { it.copy(incomingFiles = files, receive = ReceiveState(), duplicateUpload = null) }
    }
    fun dismissIncoming() {
        if (submitting) return
        pendingUploads = null
        mutable.update { it.copy(incomingFiles = emptyList(), duplicateUpload = null) }
    }
    fun confirmIncoming() { val files = mutable.value.incomingFiles; if (files.isNotEmpty()) upload(files) }
    fun openReceive(input: String = "") {
        inspection?.cancel()
        pendingUploads = null
        val normalized = graph.api.webUrls.normalizeIncomingShare(input) ?: input.take(2048)
        mutable.update { it.copy(receive = ReceiveState(open = true, input = normalized), incomingFiles = emptyList(), duplicateUpload = null) }
        if (graph.api.webUrls.isShareLink(normalized)) inspectLink()
    }
    fun editReceive(input: String) {
        inspection?.cancel()
        mutable.update { it.copy(receive = ReceiveState(open = true, input = input.take(2048))) }
    }
    fun inspectLink() {
        inspection?.cancel()
        val normalized = graph.api.webUrls.normalizeIncomingShare(mutable.value.receive.input)
        val collectionToken = normalized?.let(graph.api.webUrls::parseCollection)
        val token = collectionToken ?: normalized?.let(graph.api.webUrls::parseShare)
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
    fun openSettings() { mutable.update { it.copy(route = "SETTINGS") } }
    fun canChooseFiles(): Boolean {
        if (graph.repository.state.value.preferences.saveToCloud && graph.accounts.currentUser == null) {
            openSettings(); notice("Sign in before uploading to Cloud."); return false
        }
        return true
    }
    fun prepareCloudUpload(openPicker: () -> Unit) = guarded {
        if (graph.accounts.currentUser == null) { openSettings(); notice("Sign in before uploading to Cloud."); return@guarded }
        signedIdentity()
        graph.repository.preferences { it.copy(saveToCloud = true) }
        openPicker()
    }
    private suspend fun ensureIdentity(): CloudIdentity = identityLock.withLock {
        graph.repository.awaitLoaded()
        if (graph.accounts.currentUser != null) return@withLock checkNotNull(graph.accounts.ensureCloudIdentity(graph.repository, graph.api))
        graph.repository.state.value.cloudIdentity ?: graph.api.createProfile().let { created ->
            val profile = created.profile
            CloudIdentity(created.token, profile.id, profile.name).also { graph.repository.cloudIdentity(it) }
        }
    }
    private suspend fun signedIdentity(): CloudIdentity {
        return graph.accounts.ensureCloudIdentity(graph.repository, graph.api)
            ?: throw IllegalStateException("Sign in to access Cloud.")
    }
    // Search owns its coroutine. Closing it cancels outstanding requests and leaves browsing alone.
    suspend fun searchCloud(): CloudSearchResult = withContext(Dispatchers.IO) {
        val identity = signedIdentity()
        fun checkAccount() {
            check(graph.accounts.currentUser?.uid == identity.firebaseUid &&
                graph.repository.state.value.cloudIdentity?.id == identity.id)
        }
        searchCloudFolders { folder, cursor ->
            checkAccount()
            graph.api.cloud(identity.token, folder, cursor)
        }.also { checkAccount() }
    }

    fun retrySync() {
        if (graph.accounts.currentUser != null) return refreshCloud()
        cloudCheck?.cancel()
        val guest = state.value.cloudIdentity?.takeIf { it.firebaseUid == null }
        if (guest == null) {
            mutable.update { it.copy(cloudLoading = false, cloudError = "Reconnect the profile that uploaded these files to retry sync.") }
            return
        }
        mutable.update { it.copy(cloudLoading = true, cloudError = null) }
        cloudCheck = viewModelScope.launch {
            val error = try {
                CloudPublishing.sync(graph.repository, graph.api)
                state.value.records.firstOrNull {
                    it.cloudProfileId == guest.id && it.batchId != null && it.collectionUrl == null &&
                        it.status == TransferStatus.COMPLETE && it.error != null
                }?.error
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                "Could not finish the collection link. Check your connection and retry."
            }
            mutable.update { it.copy(cloudLoading = false, cloudError = error) }
        }
    }

    fun refreshCloud() {
        cloudCheck?.cancel()
        if (graph.accounts.currentUser == null) {
            mutable.update { it.copy(authSignedIn = false, cloud = app.quantashare.android.network.CloudListing(), cloudLoading = false, cloudError = null) }
            return
        }
        mutable.update { it.copy(cloudLoading = true, cloudError = null) }
        cloudCheck = viewModelScope.launch {
            try {
                val identity = signedIdentity()
                CloudPublishing.sync(graph.repository, graph.api, refreshCloudIdentity = { graph.accounts.ensureCloudIdentity(graph.repository, graph.api) })
                val folder = mutable.value.cloudFolderId
                val sort = mutable.value.cloudSort
                var listing = graph.api.cloud(identity.token, folder, sort = sort)
                val files = listing.files.toMutableList()
                val folders = listing.folders
                var pages = 0
                while (listing.next_cursor != null && ++pages < 100) {
                    listing = graph.api.cloud(identity.token, folder, listing.next_cursor, sort)
                    files.addAll(listing.files)
                }
                if (graph.accounts.currentUser?.uid != identity.firebaseUid) throw CancellationException("Account changed during cloud sync")
                mutable.update { it.copy(authSignedIn = true, cloud = listing.copy(files = files.distinctBy { file -> file.id }, folders = folders), cloudLoading = false) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { mutable.update { it.copy(cloudLoading = false, cloudError = "Quanta Cloud could not sync. Reconnect and refresh to try again.") } }
        }
    }
    fun browseCloud(id: String?, name: String) { mutable.update { it.copy(cloudFolderId = id, cloudFolderName = name, cloud = app.quantashare.android.network.CloudListing()) }; refreshCloud() }
    fun sortCloud(sort: String) {
        if (sort !in setOf("latest", "oldest", "biggest", "smallest")) return
        mutable.update { it.copy(cloudSort = sort) }; refreshCloud()
    }
    fun createFolder(name: String) = guarded { val identity = signedIdentity(); graph.api.createFolder(identity.token, name, mutable.value.cloudFolderId); refreshCloud() }
    fun renameCloud(id: String, name: String) = guarded { graph.api.renameCloud(signedIdentity().token, id, name); refreshCloud() }
    fun moveCloud(id: String, folderId: String?) = guarded { graph.api.moveCloud(signedIdentity().token, id, folderId); refreshCloud(); notice("File moved.") }
    fun removeCloud(id: String) = guarded { graph.api.removeCloud(signedIdentity().token, id); refreshCloud(); notice("Removed from Quanta Cloud.") }
    fun saveProfile(name: String) = guarded {
        val clean = name.trim().filterNot { it.isISOControl() || it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' }.take(80).trimEnd { it.isHighSurrogate() }
        if (clean.isBlank()) { notice("Enter a name to use on your profile."); return@guarded }
        val identity = signedIdentity()
        graph.accounts.updateProfile(graph.repository, graph.api, checkNotNull(identity.firebaseUid), clean)
        notice("Your profile name was updated.")
    }
    fun restoreProfile(token: String) = guarded {
        graph.api.urls.profileToken(token.trim())
        if (graph.accounts.currentUser == null) { openSettings(); notice("Sign in before connecting your previous Cloud library."); return@guarded }
        graph.repository.preserveLegacyToken(token.trim())
        graph.accounts.ensureCloudIdentity(graph.repository, graph.api, force = true)
        browseCloud(null, "My Cloud"); notice("Your Quanta Cloud is connected.")
    }
    fun signIn(activity: Activity) = viewModelScope.launch {
        if (mutable.value.authLoading) return@launch
        mutable.update { it.copy(authLoading = true, authError = null) }
        try {
            graph.accounts.signIn(activity)
            val identity = signedIdentity()
            mutable.update { it.copy(authSignedIn = true, cloud = app.quantashare.android.network.CloudListing(), cloudFolderId = null, cloudFolderName = "My Cloud") }
            refreshCloud(); notice("Welcome, ${identity.name.ifBlank { "you’re signed in" }}.")
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: GetCredentialCancellationException) { notice("Sign-in cancelled. Try again whenever you’re ready.") }
        catch (_: Exception) {
            mutable.update { it.copy(authSignedIn = graph.accounts.currentUser != null, authError = if (!graph.accounts.configured) "Google sign-in is not configured in this build yet." else "Sign-in could not finish. Check your connection and try again.") }
        } finally { mutable.update { it.copy(authLoading = false) } }
    }
    fun signOut(activity: Activity) = viewModelScope.launch {
        if (mutable.value.authLoading) return@launch
        mutable.update { it.copy(authLoading = true, authError = null) }
        cloudCheck?.cancel()
        try {
            val identity = graph.repository.state.value.cloudIdentity
            if (identity?.firebaseUid != null) {
                try { kotlinx.coroutines.withTimeoutOrNull(3_000) { graph.api.firebaseLogout(identity.token) } }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { /* An offline session still expires at its original Firebase expiry. */ }
            }
            graph.accounts.signOut(activity)
            notice("Signed out. Sign in with the same account to restore your Cloud.")
        } finally {
            graph.accounts.clearSession()
            pendingUploads = null
            withContext(kotlinx.coroutines.NonCancellable) {
                graph.accounts.clearCloudIdentity(graph.repository)
                mutable.update { it.copy(authSignedIn = false, authLoading = false, cloud = app.quantashare.android.network.CloudListing(), cloudFolderId = null, cloudFolderName = "My Cloud", cloudLoading = false, cloudError = null, duplicateUpload = null) }
            }
        }
    }
}
