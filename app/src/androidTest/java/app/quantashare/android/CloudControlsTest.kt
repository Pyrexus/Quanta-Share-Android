package app.quantashare.android

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.quantashare.android.data.AppTheme
import app.quantashare.android.data.AppState
import app.quantashare.android.data.CloudIdentity
import app.quantashare.android.data.Preferences
import app.quantashare.android.data.SelectedFile
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferRepository
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.network.CloudFile
import app.quantashare.android.network.CloudListing
import app.quantashare.android.network.CloudStats
import app.quantashare.android.network.RemoteShare
import app.quantashare.android.security.VaultCipher
import app.quantashare.android.ui.AppActions
import app.quantashare.android.ui.CloudScreen
import app.quantashare.android.ui.DuplicateUploadPrompt
import app.quantashare.android.ui.QuantaApp
import app.quantashare.android.ui.SettingsScreen
import app.quantashare.android.ui.IncomingFilesSheet
import app.quantashare.android.ui.TransientState
import app.quantashare.android.ui.theme.QuantaTheme
import app.quantashare.android.util.UploadNameConflict
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Exercise real controls with synthetic data; no account consent or upload is required. */
@RunWith(AndroidJUnit4::class)
class CloudControlsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun uploadOptionsKeepExpiryAndOneTimeSelectionBeforeConfirmation() {
        var preferences by mutableStateOf(Preferences(saveToCloud = false))
        val confirmed = AtomicReference<Preferences?>(null)
        compose.setContent {
            QuantaTheme(Preferences(theme = AppTheme.LIGHT)) {
                IncomingFilesSheet(listOf(SelectedFile("content://fixture/notes", "notes.txt", 4096, "text/plain")),
                    confirm = { confirmed.set(preferences) }, dismiss = {}, preferences = preferences,
                    actions = AppActions(preferences = { preferences = it(preferences) }))
            }
        }
        compose.onNodeWithText("1 day").performScrollTo().performClick()
        compose.onNodeWithTag("incoming.oneTime").performScrollTo().performClick()
        compose.screenshot("share-controls-light", includeOverlay = true)
        compose.onNodeWithTag("incoming.confirm").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(86400L, confirmed.get()?.shareExpiresIn); assertEquals(true, confirmed.get()?.oneTimeShare) }
    }

    @Test fun updatesSubpageSeparatesDownloadFromVerifiedInstallation() {
        val downloads = AtomicInteger(); val installs = AtomicInteger()
        val checks = AtomicInteger(); val notifications = AtomicInteger()
        val release = app.quantashare.android.update.AppRelease("1.5.0", "https://github.com/Pyrexus/Quanta-Share-Releases/releases/download/v1.5.0/Quanta-Share.apk", 123456)
        var update by mutableStateOf(app.quantashare.android.update.UpdateState(release = release))
        compose.setContent {
            QuantaTheme(Preferences(theme = AppTheme.LIGHT)) {
                Surface(Modifier.fillMaxSize().padding(20.dp)) {
                    SettingsScreen(Preferences(), AppActions(
                        checkUpdate = { checks.incrementAndGet() },
                        downloadUpdate = { downloads.incrementAndGet() },
                        installUpdate = { installs.incrementAndGet() },
                        updateNotifications = { notifications.incrementAndGet() },
                    ),
                        canLock = true, canClear = true, info = {}, reset = {}, update = update)
                }
            }
        }
        compose.onNodeWithTag("settings.list").performScrollToNode(hasTestTag("settings.updates"))
        compose.onNodeWithTag("settings.updates").performScrollTo().performClick()
        compose.onNodeWithTag("updates.list").assertIsDisplayed()
        compose.onNodeWithTag("updates.back").assertIsDisplayed()
        compose.onNodeWithText("Version 1.5.0 available").assertIsDisplayed()
        compose.onNodeWithTag("updates.install").assertDoesNotExist()
        compose.onNodeWithTag("updates.download").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, downloads.get()); update = update.copy(ready = true, message = "Ready to install. Your files and settings will be kept.") }
        compose.onNodeWithTag("updates.list").assertIsDisplayed()
        compose.onNodeWithTag("updates.download").assertDoesNotExist()
        compose.onNodeWithTag("updates.install").performScrollTo().assertIsDisplayed()
        compose.screenshot("app-update-light")
        compose.onNodeWithTag("updates.install").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, installs.get()) }
        compose.onNodeWithTag("updates.check").performScrollTo().performClick()
        compose.onNodeWithText("Update notifications").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, checks.get())
            assertEquals(1, notifications.get())
        }
        compose.onNodeWithTag("updates.back").performClick()
        compose.onNodeWithTag("settings.list").assertIsDisplayed()
    }

    @Test fun signedInProfileCanSaveAnEditedNameAndReachBottomSignOut() {
        val saved = AtomicReference<String?>(null)
        val signOuts = AtomicInteger()
        var identity by mutableStateOf(CloudIdentity("fixture-token", "fixture-profile", "Alex", firebaseUid = "fixture-user"))
        compose.setContent {
            QuantaTheme(Preferences(theme = AppTheme.LIGHT)) {
                Surface(Modifier.fillMaxSize().padding(20.dp)) {
                    SettingsScreen(Preferences(), AppActions(
                        saveProfile = { saved.set(it); identity = identity.copy(name = it) },
                        signOut = { signOuts.incrementAndGet() },
                    ), canLock = true, canClear = true, info = {}, reset = {}, identity = identity)
                }
            }
        }
        compose.onNodeWithText("Alex").assertIsDisplayed()
        compose.screenshot("profile-signed-in")
        compose.onNodeWithTag("profile.editName").performClick()
        compose.onNodeWithTag("profile.name").performTextReplacement("Alex North")
        compose.screenshot("profile-edit", includeOverlay = true)
        compose.onNodeWithText("Save name").performClick()
        compose.runOnIdle { assertEquals("Alex North", saved.get()) }
        compose.onNodeWithText("Alex North").assertIsDisplayed()
        compose.onNodeWithTag("settings.list").performScrollToNode(hasTestTag("profile.signOut"))
        compose.onNodeWithTag("profile.signOut").assertIsDisplayed()
        compose.screenshot("profile-bottom")
        compose.onNodeWithTag("profile.signOut").performClick()
        compose.runOnIdle { assertEquals(1, signOuts.get()) }
    }

    @Test fun aboutSubpageShowsSupportOptionsAndProjectAttribution() {
        val infoPages = mutableListOf<String>()
        val docPages = mutableListOf<String>()
        val reports = AtomicInteger()
        compose.setContent {
            QuantaTheme(Preferences(theme = AppTheme.LIGHT)) {
                Surface(Modifier.fillMaxSize().padding(20.dp)) {
                    SettingsScreen(
                        Preferences(),
                        AppActions(
                            docs = { docPages += it },
                            report = { reports.incrementAndGet() },
                        ),
                        canLock = true,
                        canClear = true,
                        info = { infoPages += it },
                        reset = {},
                    )
                }
            }
        }
        compose.onNodeWithTag("settings.list").performScrollToNode(hasTestTag("settings.about"))
        compose.onNodeWithTag("settings.about").performScrollTo().performClick()
        compose.onNodeWithTag("about.list").assertIsDisplayed()
        compose.onNodeWithTag("about.back").assertIsDisplayed()
        compose.onNodeWithText("A project from Quanta Lab").assertIsDisplayed()
        compose.screenshot("about-support", includeOverlay = true)
        compose.onNodeWithText("Privacy & content policy").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("privacy"), infoPages) }
        compose.onNodeWithTag("about.back").performClick()
        compose.onNodeWithTag("settings.list").assertIsDisplayed()
        compose.onNodeWithTag("settings.about").performScrollTo().performClick()
        compose.onNodeWithText("Developer docs").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("docs"), docPages) }
        compose.onNodeWithText("Support & report misuse").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, reports.get()) }
    }

    @Test fun cloudViewsChangeFileLayoutAndPersistTheSelectedMode() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "cloud-controls-${UUID.randomUUID()}")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val cipher = VaultCipher { SecretKeySpec(ByteArray(32) { it.toByte() }, "AES") }
        val repository = TransferRepository(directory, cipher, scope)
        val listing = CloudListing(files = listOf(cloudFile("alpha", "Meeting notes.txt"), cloudFile("beta", "Project brief.pdf")), stats = CloudStats(total_files = 2, total_bytes = 8192))
        try {
            runBlocking { repository.awaitLoaded() }
            compose.setContent {
                val state by repository.state.collectAsState()
                val uiScope = rememberCoroutineScope()
                QuantaTheme(Preferences(theme = AppTheme.LIGHT)) {
                    Surface(Modifier.fillMaxSize().padding(20.dp)) {
                        CloudScreen(state, TransientState(cloud = listing, authSignedIn = true), AppActions(
                            preferences = { update -> uiScope.launch { repository.preferences(update) } },
                        ), localDetails = {})
                    }
                }
            }
            compose.onNodeWithTag("cloud.files").performScrollToNode(hasTestTag("cloud.file.alpha"))
            val gridWidth = compose.onNodeWithTag("cloud.file.alpha").fetchSemanticsNode().boundsInRoot.width
            compose.screenshot("cloud-grid")
            for (mode in listOf("list", "grid", "details")) {
                compose.onNodeWithTag("cloud.files").performScrollToNode(hasTestTag("files.view"))
                compose.onNodeWithTag("files.view").performClick()
                compose.onNodeWithTag("files.view.$mode").performClick()
                compose.waitUntil(5_000) { repository.state.value.preferences.cloudView == mode }
                compose.onNodeWithContentDescription("Change file view: $mode").assertIsDisplayed()
                compose.onNodeWithTag("cloud.files").performScrollToNode(hasTestTag("cloud.file.alpha"))
                val width = compose.onNodeWithTag("cloud.file.alpha").fetchSemanticsNode().boundsInRoot.width
                if (mode != "grid") assertTrue("List/details should use a full-width file row", width > gridWidth * 1.5f)
                compose.screenshot("cloud-$mode")
            }
            val restored = TransferRepository(directory, cipher, scope)
            runBlocking { restored.awaitLoaded() }
            assertEquals("details", restored.state.value.preferences.cloudView)
            compose.onNodeWithTag("cloud.file.alpha").performClick()
            compose.onNodeWithText("Rename").performScrollTo().assertIsDisplayed()
            compose.screenshot("cloud-file-actions", includeOverlay = true)
        } finally {
            scope.cancel()
            directory.deleteRecursively()
        }
    }

    @Test fun globalSearchFiltersCloudSharedAndDeviceFilesAndReturnsBack() {
        setSearchFixture()
        openSearch("Aurora", "all")
        compose.onNodeWithText("Aurora Cloud.jpg").assertIsDisplayed()
        compose.onNodeWithText("Aurora Shared.pdf").assertIsDisplayed()
        compose.onNodeWithText("Aurora Device.txt").assertIsDisplayed()
        compose.screenshot("search-all-scopes")

        compose.onNodeWithTag("search.scope.cloud").performClick()
        compose.onNodeWithText("Aurora Cloud.jpg").assertIsDisplayed()
        compose.onNodeWithText("Aurora Shared.pdf").assertDoesNotExist()
        compose.onNodeWithText("Aurora Device.txt").assertDoesNotExist()

        compose.onNodeWithTag("search.scope.shared").performClick()
        compose.onNodeWithText("Aurora Shared.pdf").assertIsDisplayed()
        compose.onNodeWithText("Aurora Cloud.jpg").assertDoesNotExist()
        compose.onNodeWithText("Aurora Device.txt").assertDoesNotExist()

        compose.onNodeWithTag("search.scope.device").performClick()
        compose.onNodeWithText("Aurora Device.txt").assertIsDisplayed()
        compose.onNodeWithText("Aurora Cloud.jpg").assertDoesNotExist()
        compose.onNodeWithText("Aurora Shared.pdf").assertDoesNotExist()
        compose.onNodeWithTag("search.back").performClick()
        compose.onNodeWithTag("home.choose").assertIsDisplayed()
    }

    @Test fun sourceSelectionWorksWithoutTextAndSurvivesClosingDetails() {
        setSearchFixture()
        compose.onNodeWithTag("nav.search").performClick()
        compose.onNodeWithTag("search.scope.device").performClick()
        compose.onNodeWithText("Aurora Device.txt").assertIsDisplayed().performClick()
        compose.onNodeWithTag("details.name").assertIsDisplayed()
        androidx.test.espresso.Espresso.pressBack()
        compose.onNodeWithTag("details.name").assertDoesNotExist()
        compose.onNodeWithText("Aurora Device.txt").assertIsDisplayed()
        compose.onNodeWithText("Unrelated Device file.txt").assertIsDisplayed()
        compose.onNodeWithText("Aurora Cloud.jpg").assertDoesNotExist()
    }

    @Test fun globalSearchFiltersByFileTypeAndClearsFilters() {
        setSearchFixture()
        openSearch("Aurora", "all")
        compose.onNodeWithTag("search.filters").performClick()
        compose.onNodeWithTag("search.filter.File type.IMAGE").performScrollTo().performClick()
        compose.screenshot("search-filters", includeOverlay = true)
        compose.onNodeWithTag("search.apply").performClick()
        compose.onNodeWithText("Aurora Cloud.jpg").assertIsDisplayed()
        compose.onNodeWithText("Aurora Shared.pdf").assertDoesNotExist()
        compose.onNodeWithText("Aurora Device.txt").assertDoesNotExist()
        compose.onNodeWithText("Clear filters").performClick()
        compose.onNodeWithText("Aurora Shared.pdf").assertIsDisplayed()
    }

    @Test fun globalSearchCloudResultOpensItsDetails() {
        setSearchFixture()
        openSearch("Aurora", "cloud")
        compose.onNodeWithTag("search.result.cloud-aurora").performClick()
        compose.onNodeWithText("Preview file").assertIsDisplayed()
    }

    @Test fun globalSearchDeviceResultOpensItsDetails() {
        setSearchFixture()
        openSearch("Aurora", "device")
        compose.onNodeWithTag("search.result.device-aurora").performClick()
        compose.onNodeWithTag("details.name").assertTextContains("Aurora Device.txt")
        compose.onNodeWithText("Preview file").assertIsDisplayed()
    }

    private fun setSearchFixture() {
        val records = listOf(
            TransferRecord(
                id = "shared-aurora",
                kind = TransferKind.UPLOAD,
                name = "Aurora Shared.pdf",
                mime = "application/pdf",
                size = 4096,
                status = TransferStatus.COMPLETE,
                shareUrl = "https://quanta-share.100coldice.workers.dev/s/Ui123456",
            ),
            TransferRecord(
                id = "device-aurora",
                kind = TransferKind.DOWNLOAD,
                name = "Aurora Device.txt",
                mime = "text/plain",
                size = 2048,
                status = TransferStatus.COMPLETE,
                destinationUri = "content://fixture/device-aurora",
            ),
            TransferRecord(
                id = "device-other",
                kind = TransferKind.DOWNLOAD,
                name = "Unrelated Device file.txt",
                mime = "text/plain",
                size = 512,
                status = TransferStatus.COMPLETE,
                destinationUri = "content://fixture/device-other",
            ),
        )
        val cloudListing = CloudListing(
            files = listOf(
                cloudFile("cloud-aurora", "Aurora Cloud.jpg"),
                cloudFile("cloud-other", "Another Cloud file.txt"),
            ),
            stats = CloudStats(total_files = 2, total_bytes = 8192),
        )
        compose.setContent {
            QuantaTheme(Preferences(theme = AppTheme.LIGHT)) {
                QuantaApp(
                    AppState(records = records),
                    TransientState(cloud = cloudListing, authSignedIn = true),
                    AppActions(browseCloud = { _, _ -> }, refreshCloud = {}),
                )
            }
        }
    }

    private fun openSearch(query: String, scope: String) {
        compose.onNodeWithTag("nav.search").performClick()
        compose.onNodeWithTag("search.input").performTextReplacement(query)
        compose.onNodeWithTag("search.scope.$scope").performClick()
    }

    @Test fun duplicateDialogOffersExistingCopyAndCancelWithoutStackingUploadSheet() {
        val result = AtomicReference<Boolean?>(null)
        val cancelled = AtomicInteger()
        val prompt = DuplicateUploadPrompt(listOf(UploadNameConflict("notes.txt", "notes (1).txt", 4096, 2048, false)), remainingCount = 1)
        var ui by mutableStateOf(TransientState(duplicateUpload = prompt, incomingFiles = listOf(SelectedFile("content://fixture/notes", "notes.txt", 4096, "text/plain"))))
        compose.setContent {
            QuantaTheme(Preferences(theme = AppTheme.OLED)) {
                QuantaApp(AppState(), ui, AppActions(
                    resolveDuplicates = { result.set(it); ui = ui.copy(duplicateUpload = null, incomingFiles = emptyList()) },
                    dismissDuplicates = { cancelled.incrementAndGet(); ui = ui.copy(duplicateUpload = null, incomingFiles = emptyList()) },
                ))
            }
        }
        compose.onNodeWithTag("incoming.confirm").assertDoesNotExist()
        compose.onNodeWithText("Copy: notes (1).txt").assertIsDisplayed()
        compose.onNodeWithText("1 other file will upload as usual.").assertIsDisplayed()
        compose.screenshot("duplicate-warning", includeOverlay = true)
        compose.onNodeWithTag("duplicates.existing").performClick()
        compose.runOnIdle { assertEquals(false, result.get()); ui = ui.copy(duplicateUpload = prompt) }
        compose.onNodeWithTag("duplicates.copy").performClick()
        compose.runOnIdle { assertEquals(true, result.get()); ui = ui.copy(duplicateUpload = prompt) }
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertEquals(1, cancelled.get()) }
        compose.onNodeWithTag("duplicates.copy").assertDoesNotExist()
    }

    private fun cloudFile(id: String, name: String) = CloudFile(id, name, 4096, "application/pdf", "documents", created_at = 1_790_000_000_000,
        share = RemoteShare("Ui123456", "https://quanta-share.100coldice.workers.dev/s/Ui123456", "https://quanta-share.100coldice.workers.dev/d/Ui123456"))
}
