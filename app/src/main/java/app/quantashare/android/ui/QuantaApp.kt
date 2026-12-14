package app.quantashare.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.quantashare.android.R
import app.quantashare.android.data.AppState
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.util.FileRules

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", QuantaIcons.Home),
    TRANSFERS("Transfers", QuantaIcons.Transfers),
    LIBRARY("Cloud", QuantaIcons.Cloud),
    SETTINGS("Profile", QuantaIcons.Profile),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun QuantaApp(
    state: AppState,
    ui: TransientState = TransientState(),
    actions: AppActions = AppActions(),
    canLock: Boolean = true,
    historyError: String? = null,
) {
    var tabName by rememberSaveable { mutableStateOf(Tab.HOME.name) }
    val tab = Tab.valueOf(tabName)
    var detailsId by rememberSaveable { mutableStateOf<String?>(null) }
    var info by rememberSaveable { mutableStateOf<String?>(null) }
    var confirm by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmId by rememberSaveable { mutableStateOf<String?>(null) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var cloudSearch by rememberSaveable { mutableStateOf("") }
    var cloudFileId by rememberSaveable { mutableStateOf<String?>(null) }
    val duration = LocalMotion.current
    LaunchedEffect(ui.route) {
        ui.route?.let { route ->
            if (Tab.entries.any { it.name == route }) tabName = route
            actions.routeConsumed()
        }
    }
    LaunchedEffect(searchOpen, ui.authSignedIn) {
        if (searchOpen && ui.authSignedIn) actions.browseCloud(null, "My Cloud")
    }
    LaunchedEffect(tab) { if (tab == Tab.LIBRARY) actions.refreshCloud() }
    BackHandler(searchOpen) { searchOpen = false }
    BackHandler(
        !searchOpen && tab != Tab.HOME &&
            detailsId == null &&
            info == null &&
            confirm == null &&
            !ui.receive.open &&
            ui.incomingFiles.isEmpty(),
    ) {
        tabName = Tab.HOME.name
    }
    val details: (String) -> Unit = { detailsId = it }
    val remove: (String) -> Unit = {
        confirm = "remove"
        confirmId = it
    }
    val cancel: (String) -> Unit = {
        confirm = "cancel"
        confirmId = it
    }
    val canClear =
        state.records.none {
            it.status.pending ||
                it.kind == TransferKind.UPLOAD &&
                    it.status !in setOf(TransferStatus.COMPLETE, TransferStatus.CANCELLED)
        }
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val wide = maxWidth >= 840.dp
        Row(Modifier.fillMaxSize()) {
            if (wide)
                NavigationRail(
                    Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Spacer(Modifier.size(26.dp))
                    Tab.entries
                        .filter { it != Tab.SETTINGS }
                        .forEach { item ->
                            NavigationRailItem(
                                tab == item,
                                { tabName = item.name },
                                icon = { Icon(item.icon, null) },
                                label = { Text(item.label) },
                                modifier =
                                    Modifier.padding(vertical = 4.dp)
                                        .testTag("nav.${item.name.lowercase()}"),
                                colors =
                                    NavigationRailItemDefaults.colors(
                                        indicatorColor =
                                            MaterialTheme.colorScheme.primary,
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                            )
                        }
                }
            Scaffold(
                Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopAppBar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(11.dp),
                            ) {
                                androidx.compose.foundation.Image(
                                    painterResource(R.drawable.ic_quanta_mark),
                                    null,
                                    Modifier.size(32.dp),
                                )
                                Text(
                                    "Quanta Share",
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                {
                                    searchQuery = ""
                                    searchOpen = true
                                },
                                Modifier.size(48.dp).testTag("nav.search").semantics {
                                    contentDescription = "Search files across Cloud, shares and this device"
                                },
                            ) {
                                Icon(QuantaIcons.Search, null, Modifier.size(24.dp))
                            }
                            IconButton(
                                { tabName = Tab.SETTINGS.name },
                                Modifier.size(48.dp).testTag("nav.settings").semantics {
                                    contentDescription = "Open profile and settings"
                                },
                            ) {
                                if (ui.authSignedIn) {
                                    ProfileAvatar(
                                        state.cloudIdentity?.name,
                                        state.cloudIdentity?.photoUrl,
                                        Modifier.size(40.dp),
                                    )
                                } else {
                                    ProfileCompanion(Modifier.size(40.dp), animated = false)
                                }
                            }
                        },
                        expandedHeight = 64.dp,
                        colors =
                            TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                            ),
                    )
                },
                bottomBar = {
                    if (!wide) {
                        Surface(
                            Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(32.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            tonalElevation = 2.dp,
                        ) {
                            NavigationBar(
                                Modifier.heightIn(min = 72.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets(0, 0, 0, 0),
                            ) {
                                Tab.entries
                                    .filter { it != Tab.SETTINGS }
                                    .forEach { item ->
                                        NavigationBarItem(
                                            tab == item,
                                            { tabName = item.name },
                                            icon = { Icon(item.icon, null, Modifier.size(23.dp)) },
                                            label = { Text(item.label) },
                                            modifier =
                                                Modifier.testTag("nav.${item.name.lowercase()}"),
                                            colors =
                                                NavigationBarItemDefaults.colors(
                                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                                ),
                                        )
                                    }
                            }
                        }
                    }
                },
            ) { padding ->
                Box(
                    Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        Modifier.widthIn(max = 1024.dp)
                            .fillMaxSize()
                            .padding(horizontal = if (wide) 28.dp else 20.dp, vertical = 10.dp),
                    ) {
                        if (historyError != null)
                            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                                Text(
                                    "Local history needs attention",
                                    style = MaterialTheme.typography.headlineMedium,
                                )
                                NoticeCard(historyError, error = true)
                                TextButton({ confirm = "reset" }) { Text("Reset local history") }
                            }
                        else if (searchOpen)
                            SearchScreen(
                                state = state,
                                ui = ui,
                                initialQuery = searchQuery,
                                onQueryChange = { searchQuery = it },
                                onBack = { searchOpen = false },
                                openCloud = { id ->
                                    cloudSearch = searchQuery
                                    cloudFileId = id
                                    searchOpen = false
                                    tabName = Tab.LIBRARY.name
                                },
                                openRecord = { id, _ ->
                                    searchOpen = false
                                    detailsId = id
                                },
                            )
                        else
                            AnimatedContent(
                                tab,
                                transitionSpec = {
                                    val direction =
                                        if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                    (fadeIn(tween(duration)) +
                                            slideInHorizontally(tween(duration)) {
                                                direction * it / 16
                                            } +
                                            scaleIn(tween(duration), initialScale = 0.98f))
                                        .togetherWith(
                                            fadeOut(tween(duration / 2)) +
                                                slideOutHorizontally(tween(duration)) {
                                                    -direction * it / 16
                                                } +
                                                scaleOut(tween(duration), targetScale = 0.98f),
                                        )
                                },
                                label = "Navigation",
                            ) { page ->
                                when (page) {
                                    Tab.HOME ->
                                        HomeScreen(
                                            state.records,
                                            ui.service,
                                            actions.chooseFiles,
                                            { actions.openReceive("") },
                                            { tabName = Tab.TRANSFERS.name },
                                            { tabName = Tab.LIBRARY.name },
                                            details,
                                            actions.refreshService,
                                        )
                                    Tab.TRANSFERS ->
                                        TransfersScreen(
                                            state.records,
                                            actions.pause,
                                            actions.resume,
                                            cancel,
                                            details,
                                            actions.saveElsewhere,
                                            remove,
                                            actions.chooseFiles,
                                        )
                                    Tab.LIBRARY ->
                                        CloudScreen(
                                            state,
                                            ui,
                                            actions,
                                            details,
                                            initialQuery = cloudSearch,
                                            initialFileId = cloudFileId,
                                            onInitialFileConsumed = { cloudFileId = null },
                                        )
                                    Tab.SETTINGS ->
                                        SettingsScreen(
                                            state.preferences,
                                            actions,
                                            canLock,
                                            canClear,
                                            { info = it },
                                            { confirm = "reset" },
                                            state.cloudIdentity,
                                            ui.authLoading,
                                            ui.authError,
                                            ui.update,
                                        )
                                }
                            }
                    }
                }
            }
        }
    }
    if (ui.receive.open) ReceiveSheet(ui.receive, actions)
    if (ui.incomingFiles.isNotEmpty() && ui.duplicateUpload == null)
        IncomingFilesSheet(
            ui.incomingFiles,
            actions.confirmIncoming,
            actions.dismissIncoming,
            state.preferences,
            actions,
            ui.incomingSubmitting,
        )
    ui.duplicateUpload?.let { duplicate ->
        AlertDialog(
            onDismissRequest = actions.dismissDuplicates,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(QuantaIcons.Copy, null) },
            title = { Text("A file with this name exists") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Use the existing file, or keep both by uploading a renamed copy. Matching names do not always mean matching contents.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Column(
                        Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        duplicate.conflicts.forEach { conflict ->
                            Surface(
                                Modifier.fillMaxWidth(),
                                MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                Column(
                                    Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        conflict.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        if (conflict.inSelection) "Already in this selection"
                                        else "Already in your library",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (conflict.selectedSize != conflict.existingSize)
                                        Text(
                                            "Selected: ${FileRules.size(conflict.selectedSize)} · Existing: ${FileRules.size(conflict.existingSize)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    Text(
                                        "Copy: ${conflict.copyName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    if (duplicate.remainingCount > 0)
                        Text(
                            "${duplicate.remainingCount} other file${if (duplicate.remainingCount == 1) "" else "s"} will upload as usual.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                }
            },
            confirmButton = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        { actions.resolveDuplicates(true) },
                        modifier =
                            Modifier.fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("duplicates.copy"),
                        shapes = ButtonDefaults.shapes(),
                        enabled = !ui.incomingSubmitting,
                    ) {
                        Text("Upload copies")
                    }
                    FilledTonalButton(
                        { actions.resolveDuplicates(false) },
                        modifier =
                            Modifier.fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("duplicates.existing"),
                        shapes = ButtonDefaults.shapes(),
                        enabled = !ui.incomingSubmitting,
                    ) {
                        Text("Use existing")
                    }
                }
            },
            dismissButton = {
                TextButton(actions.dismissDuplicates, enabled = !ui.incomingSubmitting) {
                    Text("Cancel")
                }
            },
        )
    }
    detailsId?.let { id ->
        state.records
            .find { it.id == id }
            ?.let { FileDetailsSheet(it, { detailsId = null }, actions, remove) }
    }
    info?.let { InfoSheet(it, { info = null }, actions.docs) }
    confirm?.let { kind ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(if (kind == "cancel") QuantaIcons.Close else QuantaIcons.Delete, null) },
            title = {
                Text(
                    when (kind) {
                        "cancel" -> "Stop this transfer?"
                        "reset" -> "Clear local history?"
                        else -> "Remove this saved entry?"
                    },
                )
            },
            text = {
                Text(
                    when (kind) {
                        "cancel" ->
                            "We’ll stop the transfer and request cleanup of unfinished copies. Your original file is kept."
                        "reset" ->
                            "This removes saved links and transfer history from this device. Hosted files and files in your chosen folders stay available."
                        else ->
                            "This removes the entry from this device. The hosted link and any files you saved stay available."
                    },
                )
            },
            confirmButton = {
                TextButton({
                    val id = confirmId
                    confirm = null
                    confirmId = null
                    when (kind) {
                        "cancel" -> id?.let(actions.cancel)
                        "reset" -> actions.reset()
                        else -> id?.let(actions.remove)
                    }
                }) {
                    Text(
                        if (kind == "cancel") "Stop transfer"
                        else if (kind == "reset") "Clear history" else "Remove",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = { TextButton({ confirm = null }) { Text("Keep it") } },
        )
    }
}
