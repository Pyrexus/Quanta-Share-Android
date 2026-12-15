package app.quantashare.android

import android.Manifest
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Snackbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.ui.AppActions
import app.quantashare.android.ui.LocalCompanionSeed
import app.quantashare.android.ui.LockScreen
import app.quantashare.android.ui.mediaAccess
import app.quantashare.android.ui.mediaPermissions
import app.quantashare.android.ui.rememberCompanionSeed
import app.quantashare.android.ui.PendingSave
import app.quantashare.android.ui.QuantaApp
import app.quantashare.android.ui.QuantaViewModel
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.ui.theme.LocalOled
import app.quantashare.android.ui.theme.QuantaTheme
import app.quantashare.android.util.FileRules
import app.quantashare.android.util.BrandedQr
import app.quantashare.android.util.companionSeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private val model by lazy { ViewModelProvider(this)[QuantaViewModel::class.java] }
    private val unlocked = MutableStateFlow(false)
    private val authenticationError = MutableStateFlow<String?>(null)
    private val canLock = MutableStateFlow(false)
    private lateinit var biometric: BiometricPrompt
    private var authenticationPurpose = "unlock"
    private var pendingPicker = ""
    private var pendingQrUrl: String? = null
    private val qrPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val url = pendingQrUrl; pendingQrUrl = null
        if (uri != null && url != null) lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val bitmap = BrandedQr.create(
                        url, poster = true,
                        seed = companionSeed(applicationContext, model.state.value.cloudIdentity),
                    )
                    try { contentResolver.openOutputStream(uri, "w")?.use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } ?: error("Destination unavailable") }
                    finally { bitmap.recycle() }
                }
                model.notice("Your Quanta QR is saved.")
            } catch (_: Exception) { model.notice("The QR could not be saved. Choose another location and try again.") }
        }
    }
    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri -> runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
            lifecycleScope.launch {
                try {
                    val files = model.selected(uris)
                    lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                    if (files.isNotEmpty()) model.incoming(files)
                } catch (_: Exception) { model.notice("The selected files could not be opened. Choose them again.") }
            }
        }
    }
    private val savePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data?.takeIf { result.resultCode == RESULT_OK && it.scheme == "content" }
        uri?.let {
            val flags = (result.data?.flags ?: 0) and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            runCatching { contentResolver.takePersistableUriPermission(it, flags) }
        }
        lifecycleScope.launch {
            lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
            model.saved(uri?.toString())
        }
    }
    private val mediaPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // Search checks live grants on resume, including changes made in Android Settings.
        getSharedPreferences("quanta.ui", MODE_PRIVATE).edit().putBoolean("media_asked", true).apply()
    }
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        val next = pendingPicker; pendingPicker = ""
        if (next == "upload") filePicker.launch(arrayOf("*/*")) else if (next == "save") launchSavePicker()
    }
    private val credential = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) authenticated() else authenticationError.value = "Authentication cancelled. Unlock whenever you’re ready."
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingPicker = savedInstanceState?.getString("pending_picker").orEmpty()
        pendingQrUrl = savedInstanceState?.getString("pending_qr")
        authenticationPurpose = savedInstanceState?.getString("authentication_purpose") ?: "unlock"
        enableEdgeToEdge()
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT >= 28) window.navigationBarDividerColor = android.graphics.Color.TRANSPARENT
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.decorView.filterTouchesWhenObscured = true
        if (Build.VERSION.SDK_INT >= 31) window.setHideOverlayWindows(true)
        biometric = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { authenticated() }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { authenticationError.value = "Authentication didn’t finish. Try again when you’re ready." }
            override fun onAuthenticationFailed() { authenticationError.value = "That didn’t match. Try again." }
        })
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            val ready by model.ready.collectAsStateWithLifecycle()
            val historyError by model.historyError.collectAsStateWithLifecycle()
            val ui by model.ui.collectAsStateWithLifecycle()
            val session by unlocked.collectAsStateWithLifecycle()
            val authError by authenticationError.collectAsStateWithLifecycle()
            val lockAvailable by canLock.collectAsStateWithLifecycle()
            val snackbar = remember { SnackbarHostState() }
            LaunchedEffect(model) { model.messages.collect { snackbar.showSnackbar(it) } }
            QuantaTheme(state.preferences) {
                val locked = ready && state.preferences.appLock && !session
                val oled = LocalOled.current
                LaunchedEffect(oled) {
                    // Transfer progress may arrive on a worker thread. Update the
                    // Android window only on main, and only when its theme changes.
                    withContext(Dispatchers.Main.immediate) {
                        WindowCompat.getInsetsController(window, window.decorView).apply {
                            isAppearanceLightStatusBars = !oled; isAppearanceLightNavigationBars = !oled
                        }
                    }
                }
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize()) {
                        if (!ready) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                            Text("Quanta Share", style = MaterialTheme.typography.headlineMedium)
                            if (LocalMotion.current == 0) LoadingIndicator(progress = { .5f }, modifier = Modifier.size(56.dp))
                            else LoadingIndicator(Modifier.size(56.dp), color = MaterialTheme.colorScheme.primary)
                        } else if (locked) {
                            LockScreen(
                                authError, lockAvailable,
                                unlock = { authenticate("unlock") },
                                setup = { openExternal(Intent(Settings.ACTION_SECURITY_SETTINGS)) },
                            )
                        } else CompositionLocalProvider(LocalCompanionSeed provides rememberCompanionSeed(state.cloudIdentity)) {
                            QuantaApp(state, ui, actions(), lockAvailable, historyError)
                        }
                        if (!locked) SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp, vertical = 104.dp)) { data ->
                            Snackbar(data, shape = MaterialTheme.shapes.large)
                        }
                    }
                }
            }
        }
        if (!model.hasHandledLaunchIntent) { model.hasHandledLaunchIntent = true; handleIncoming(intent) }
    }
    private fun actions() = AppActions(
        chooseFiles = { if (safeToInteract() && model.canChooseFiles()) requestPicker("upload") }, openReceive = model::openReceive, editReceive = model::editReceive,
        chooseCloudFiles = { if (safeToInteract()) model.prepareCloudUpload { requestPicker("upload") } },
        inspectLink = model::inspectLink, dismissReceive = model::dismissReceive,
        pasteLink = {
            val clipboard = getSystemService(ClipboardManager::class.java)
            val text = runCatching { clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.take(2048) }.getOrNull()
            if (text == null) model.notice("Copy a Quanta Share link first.") else model.openReceive(text)
        },
        download = { token, file -> if (safeToInteract()) lifecycleScope.launch { try { model.prepareSave(PendingSave(token, file)); requestPicker("save") } catch (_: Exception) { model.notice("The save picker could not be opened. Try again.") } } },
        pause = { model.pause(it) }, resume = { model.resume(it) }, cancel = { model.cancel(it) }, remove = { model.remove(it) },
        favorite = { model.favorite(it) }, preferences = { model.preferences(it) },
        appLock = { value -> authenticate(if (value) "enable" else "disable") }, reset = { model.reset() },
        refreshService = model::refreshService, confirmIncoming = model::confirmIncoming, dismissIncoming = model::dismissIncoming, routeConsumed = model::routeConsumed,
        resolveDuplicates = model::resolveDuplicates, dismissDuplicates = model::dismissDuplicates,
        saveElsewhere = { record -> lifecycleScope.launch { try { model.prepareSave(PendingSave(recordId = record.id)); requestPicker("save") } catch (_: Exception) { model.notice("Choose a save location again.") } } },
        copy = ::copyPrivate, share = ::sharePrivate, openFile = ::openSavedFile,
        docs = { kind -> if (kind in setOf("docs", "developers")) openExternal(Intent(Intent.ACTION_VIEW, Uri.parse(model.graph.api.webUrls.endpoint(kind).toString()))) },
        report = ::report,
        openRepository = {
            openExternal(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Pyrexus/Quanta-Share-Android")))
        },
        supportDevelopment = {
            contactSupport("Support Quanta Share development", "How can I contribute financially to Quanta Share for Android?")
        },
        retrySync = model::retrySync,
        searchCloud = model::searchCloud,
        requestMediaAccess = ::requestMediaAccess,
        openSearchDocument = ::openDocument,
        refreshCloud = model::refreshCloud, browseCloud = model::browseCloud, createFolder = { model.createFolder(it) },
        renameCloud = { id, name -> model.renameCloud(id, name) }, removeCloud = { model.removeCloud(it) },
        moveCloud = { id, folder -> model.moveCloud(id, folder) },
        saveProfile = { model.saveProfile(it) }, restoreProfile = { model.restoreProfile(it) },
        copyRecovery = { value ->
            if (safeToInteract() && runCatching { model.graph.api.urls.profileToken(value) }.isSuccess) {
                val clip = ClipData.newPlainText("Private Quanta Cloud recovery key", value)
                clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
                getSystemService(ClipboardManager::class.java).setPrimaryClip(clip); model.notice("Recovery key copied. Keep it private.")
            }
        },
        saveQr = { url -> if (safeToInteract() && model.graph.api.webUrls.isShareLink(url)) { pendingQrUrl = url; qrPicker.launch("Quanta-Share-QR.png") } },
        signIn = { if (safeToInteract()) model.signIn(this) }, signOut = { if (safeToInteract()) model.signOut(this) }, openSettings = model::openSettings,
        sortCloud = model::sortCloud,
        checkUpdate = { model.checkUpdate() }, downloadUpdate = { model.downloadUpdate() },
        updateNotifications = {
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
                !getSharedPreferences("quanta.ui", MODE_PRIVATE).getBoolean("notifications_asked", false)) {
                getSharedPreferences("quanta.ui", MODE_PRIVATE).edit().putBoolean("notifications_asked", true).apply()
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else openExternal(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        },
        installUpdate = {
            if (safeToInteract()) lifecycleScope.launch {
                try { openExternal(model.graph.updates.installerIntent()) }
                catch (_: Exception) { model.notice("This update couldn't be opened. Download it again from Profile.") }
            }
        },
    )
    private fun safeToInteract(): Boolean = !model.state.value.preferences.appLock || unlocked.value
    private fun requestMediaAccess(automatic: Boolean) {
        if (!safeToInteract()) return
        val access = mediaAccess()
        val asked = getSharedPreferences("quanta.ui", MODE_PRIVATE).getBoolean("media_asked", false)
        if (access.full || (automatic && (asked || access.any))) return
        val permissions = mediaPermissions()
        if (asked && !access.selectedOnly && permissions.none { shouldShowRequestPermissionRationale(it) }) {
            openExternal(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        } else {
            mediaPermission.launch(permissions)
        }
    }
    private fun requestPicker(kind: String) {
        val prompts = getSharedPreferences("quanta.ui", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !prompts.getBoolean("notifications_asked", false)) {
            prompts.edit().putBoolean("notifications_asked", true).apply(); pendingPicker = kind
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (kind == "upload") filePicker.launch(arrayOf("*/*")) else launchSavePicker()
    }
    private fun launchSavePicker() = lifecycleScope.launch {
        val pending = model.pendingSave() ?: return@launch
        val record = pending.recordId?.let { model.graph.repository.record(it) }
        val name = pending.file?.name ?: record?.name ?: "Shared file"
        val mime = pending.file?.mime ?: record?.mime ?: "application/octet-stream"
        openExternal(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(FileRules.mime(mime))
            .putExtra(Intent.EXTRA_TITLE, FileRules.name(name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION), save = true)
    }
    private fun copyPrivate(value: String) {
        if (!safeToInteract() || !model.graph.api.webUrls.isShareLink(value)) return
        val clip = ClipData.newPlainText("Quanta Share link", value)
        clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        runCatching { getSystemService(ClipboardManager::class.java).setPrimaryClip(clip) }
            .onSuccess { model.notice("Private link copied. Share it thoughtfully.") }
            .onFailure { model.notice("Clipboard access isn’t available. Use Share link instead.") }
    }
    private fun sharePrivate(value: String) {
        if (!safeToInteract() || !model.graph.api.webUrls.isShareLink(value)) return
        openExternal(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, value), "Share your Quanta link"))
    }
    private fun openSavedFile(record: TransferRecord) {
        if (!safeToInteract()) return
        val uri = record.destinationUri?.let(Uri::parse)?.takeIf { it.scheme == "content" } ?: return
        openDocument(uri, record.mime)
    }
    private fun openDocument(uri: Uri, mime: String) {
        if (!safeToInteract() || uri.scheme != "content") return
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, FileRules.mime(mime))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        openExternal(Intent.createChooser(view, "Open file"))
    }
    private fun report(token: String?) {
        val link = token?.let { runCatching { model.graph.api.webUrls.shareUrl(it) }.getOrNull() }
        val body = "Please describe the issue and any relevant details.\n\n${link?.let { "File link: $it\n" } ?: ""}"
        contactSupport("Quanta Share support / content report", body)
    }
    private fun contactSupport(subject: String, body: String) {
        val email = model.abuseEmail
        if (email == null) {
            model.notice("No support address is available. Check the website for contact information.")
            openExternal(Intent(Intent.ACTION_VIEW, Uri.parse(model.graph.api.webUrls.origin.toString())))
            return
        }
        val uri = Uri.parse("mailto:${Uri.encode(email)}?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}")
        openExternal(Intent(Intent.ACTION_SENDTO, uri))
    }
    private fun openExternal(intent: Intent, save: Boolean = false) {
        try { if (save) savePicker.launch(intent) else startActivity(intent) }
        catch (_: Exception) { model.notice("No app could open this action. Install a suitable file, browser, or email app and try again.") }
    }
    private fun authenticate(purpose: String) {
        authenticationPurpose = purpose; authenticationError.value = null
        if (!getSystemService(KeyguardManager::class.java).isDeviceSecure) { authenticationError.value = "Set a device screen lock in Android Settings to use app lock."; model.notice("Set a device screen lock before enabling app lock."); return }
        try {
            if (Build.VERSION.SDK_INT >= 30) biometric.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Quanta Share")
                .setSubtitle("Use your biometrics or device screen lock").setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL).build())
            else {
                @Suppress("DEPRECATION") val intent = getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent("Quanta Share", "Confirm your device screen lock")
                if (intent != null) credential.launch(intent) else authenticationError.value = "Device authentication isn’t available."
            }
        } catch (_: Exception) { authenticationError.value = "Device authentication could not start. Please try again." }
    }
    private fun authenticated() {
        authenticationError.value = null; unlocked.value = true
        when (authenticationPurpose) { "enable" -> model.preferences { it.copy(appLock = true) }; "disable" -> model.preferences { it.copy(appLock = false) } }
        authenticationPurpose = "unlock"
    }
    override fun onResume() {
        super.onResume(); canLock.value = getSystemService(KeyguardManager::class.java).isDeviceSecure
        model.refreshUpdate()
    }
    override fun onStop() { if (model.state.value.preferences.appLock) unlocked.value = false; super.onStop() }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("pending_picker", pendingPicker); outState.putString("authentication_purpose", authenticationPurpose)
        outState.putString("pending_qr", pendingQrUrl)
        super.onSaveInstanceState(outState)
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handleIncoming(intent) }
    private fun handleIncoming(incoming: Intent) = lifecycleScope.launch {
        try {
            model.graph.repository.awaitLoaded()
            if (incoming.getBooleanExtra("open_transfers", false)) model.openTransfers()
            if (incoming.getBooleanExtra("open_updates", false)) model.openSettings()
            when (incoming.action) {
                Intent.ACTION_VIEW -> incoming.data?.toString()?.let(model.graph.api.webUrls::normalizeIncomingShare)?.let(model::openReceive)
                Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> {
                    val streams = if (incoming.action == Intent.ACTION_SEND_MULTIPLE) IntentCompat.getParcelableArrayListExtra(incoming, Intent.EXTRA_STREAM, Uri::class.java).orEmpty().filterIsInstance<Uri>()
                        else listOfNotNull(IntentCompat.getParcelableExtra(incoming, Intent.EXTRA_STREAM, Uri::class.java))
                    val clip = incoming.clipData
                    val uris = (streams + if (clip == null) emptyList() else (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }).distinct().filter { it.scheme == "content" }
                    if (uris.isNotEmpty()) model.incoming(model.selected(uris))
                    else incoming.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.take(2048)?.takeIf { it.isNotBlank() }?.let(model::openReceive)
                }
            }
        } catch (_: Exception) { model.notice("This shared item could not be opened. Choose the file inside Quanta Share instead.") }
    }
}
