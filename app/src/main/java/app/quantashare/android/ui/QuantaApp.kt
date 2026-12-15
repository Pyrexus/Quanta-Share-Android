package app.quantashare.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowHeightSizeClass
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.quantashare.android.R
import app.quantashare.android.data.AppState
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.util.FileRules

internal enum class Tab(val label: String, val icon: ImageVector) {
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
    val duration = LocalMotion.current
    LaunchedEffect(ui.route) {
        ui.route?.let { route ->
            if (Tab.entries.any { it.name == route }) {
                searchOpen = false
                tabName = route
            }
            actions.routeConsumed()
        }
    }
    LaunchedEffect(tab) { if (tab == Tab.LIBRARY) actions.refreshCloud() }
    BackHandler(searchOpen && detailsId == null) { searchOpen = false }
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
    QuantaScaffold(
        tab, searchOpen, state, ui,
        onSelect = { tabName = it.name },
        onSearch = {
            searchQuery = ""
            searchOpen = true
            actions.requestMediaAccess?.invoke(true)
        },
    ) { navigation ->
        if (historyError != null)
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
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
                actions = actions,
                openRecord = details,
            )
        else
            navigation.AnimatedContent(
                transitionSpec = {
                    (fadeIn(tween(duration)) togetherWith fadeOut(tween(duration))).using(null)
                },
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
                            retrySync = actions.retrySync,
                            syncing = ui.cloudLoading,
                            syncError = ui.cloudError,
                            signedIn = ui.authSignedIn,
                            profileId = state.cloudIdentity?.id,
                            cancelConfirmed = actions.cancel,
                        )
                    Tab.LIBRARY ->
                        CloudScreen(
                            state,
                            ui,
                            actions,
                            details,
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LockScreen(error: String?, canLock: Boolean, unlock: () -> Unit, setup: () -> Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Icon(QuantaIcons.Lock, null, Modifier.size(38.dp), tint = MaterialTheme.colorScheme.primary)
            Text(
                "Quanta Share is locked",
                style = MaterialTheme.typography.headlineLarge,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "Unlock to see your files and saved links.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (error != null) {
                Text(
                    error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
            Button(
                unlock,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("lock.unlock"),
                shapes = ButtonDefaults.shapes(),
            ) { Text("Unlock Quanta Share") }
            if (!canLock) TextButton(setup) { Text("Set up a device screen lock") }
        }
    }
}

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalMaterial3WindowSizeClassApi::class,
)
@Composable
internal fun QuantaScaffold(
    tab: Tab,
    searchOpen: Boolean,
    state: AppState,
    ui: TransientState,
    onSelect: (Tab) -> Unit = {},
    onSearch: () -> Unit = {},
    content: @Composable (Transition<Tab>) -> Unit,
) {
    val navigation = updateTransition(tab, label = "Navigation")
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val window = WindowSizeClass.calculateFromSize(DpSize(maxWidth, maxHeight))
        val short = window.heightSizeClass == WindowHeightSizeClass.Compact
        val verticalPadding = (maxHeight * .012f).coerceIn(4.dp, 10.dp)
        val smallTitle = maxWidth < 360.dp || LocalDensity.current.fontScale > 1.2f
        val rail = window.widthSizeClass == WindowWidthSizeClass.Expanded ||
            (short && window.widthSizeClass == WindowWidthSizeClass.Medium)
        val gutter = when (window.widthSizeClass) {
            WindowWidthSizeClass.Compact -> (maxWidth * .05f).coerceIn(12.dp, 20.dp)
            WindowWidthSizeClass.Medium -> 24.dp
            else -> 28.dp
        }
        Row(Modifier.fillMaxSize()) {
            if (rail && !searchOpen)
                NavigationRail(
                    Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    if (!short) Spacer(Modifier.size(26.dp))
                    Tab.entries
                        .filter { it != Tab.SETTINGS }
                        .forEach { item ->
                            NavigationRailItem(
                                tab == item,
                                { onSelect(item) },
                                icon = { Icon(item.icon, null) },
                                label = { Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                    if (searchOpen) Spacer(Modifier.statusBarsPadding())
                    else TopAppBar(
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
                                    style = if (smallTitle)
                                        MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onSearch,
                                Modifier.size(48.dp).testTag("nav.search").semantics {
                                    contentDescription = "Search files across Cloud, shares and this device"
                                },
                            ) {
                                Icon(
                                    QuantaIcons.Search, null,
                                    Modifier.size(40.dp)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                                        .padding(8.dp),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            IconButton(
                                { onSelect(Tab.SETTINGS) },
                                Modifier.size(48.dp).testTag("nav.settings").semantics {
                                    contentDescription = "Open profile and settings"
                                },
                            ) {
                                ProfileFlip(navigation, state, ui.authSignedIn)
                            }
                        },
                        expandedHeight = if (short) 52.dp else 64.dp,
                        colors =
                            TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                            ),
                    )
                },
                bottomBar = {
                    if (!rail && !searchOpen) {
                        NavigationPill(navigation, state.records.count { it.status.pending }, onSelect)
                    }
                },
            ) { padding ->
                Box(
                    Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        Modifier.widthIn(max = if (rail) 1024.dp else 760.dp)
                            .fillMaxSize()
                            .padding(horizontal = gutter, vertical = verticalPadding),
                    ) {
                        content(navigation)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileFlip(navigation: Transition<Tab>, state: AppState, signedIn: Boolean) {
    val motion = LocalMotion.current
    val angle by navigation.animateFloat(
        transitionSpec = { tween(motion, easing = EaseInOut) },
        label = "Profile flip",
    ) { if (it == Tab.SETTINGS) 180f else 0f }
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(40.dp).clearAndSetSemantics {}) {
        val avatar = Modifier.matchParentSize().graphicsLayer {
            cameraDistance = 12f * density
            rotationY = angle
            alpha = if (angle < 90f) 1f else 0f
        }
        if (signedIn) ProfileAvatar(state.cloudIdentity?.name, state.cloudIdentity?.photoUrl, avatar)
        else ProfileCompanion(avatar, animated = false)
        Icon(
            QuantaIcons.Settings, null,
            Modifier.matchParentSize().graphicsLayer {
                cameraDistance = 12f * density
                rotationY = angle - 180f
                alpha = if (angle >= 90f) 1f else 0f
            }.background(colors.primaryContainer, CircleShape).padding(8.dp),
            tint = colors.onPrimaryContainer,
        )
    }
}

@Composable
private fun NavigationPill(navigation: Transition<Tab>, pending: Int, select: (Tab) -> Unit) {
    val tab = navigation.targetState
    val colors = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    val destinations = Tab.entries.filter { it != Tab.SETTINGS }
    Box(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            Modifier.widthIn(max = 440.dp).fillMaxWidth(),
            shape = CircleShape,
            color = colors.surfaceContainer,
            shadowElevation = 3.dp,
            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = .60f)),
        ) {
            BoxWithConstraints(Modifier.padding(6.dp)) {
                val slot = maxWidth / destinations.size
                if (tab in destinations) {
                    val index by navigation.animateFloat(
                        transitionSpec = { if (initialState == Tab.SETTINGS) snap() else tween(motion) },
                        label = "Tab indicator",
                    ) { destinations.indexOf(it).coerceAtLeast(0).toFloat() }
                    Box(Modifier.matchParentSize()) {
                        Box(
                            Modifier.offset { androidx.compose.ui.unit.IntOffset((slot * index).roundToPx(), 0) }
                                .width(slot).fillMaxHeight()
                                .background(colors.primaryContainer, CircleShape)
                                .border(1.dp, colors.primary.copy(alpha = .32f), CircleShape),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                    destinations.forEach { item ->
                        val active = tab == item
                        val interactions = remember { MutableInteractionSource() }
                        val lift by navigation.animateFloat(
                            transitionSpec = { tween(motion) },
                            label = "Selected destination",
                        ) { if (it == item) 1f else 0f }
                        val ink = lerp(colors.onSurfaceVariant, colors.onPrimaryContainer, lift)
                        val hasTransfers = item == Tab.TRANSFERS && pending > 0
                        Column(
                            Modifier.weight(1f).heightIn(min = 56.dp).clip(CircleShape)
                                .selectable(active, interactionSource = interactions, indication = null, role = Role.Tab) {
                                    select(item)
                                }
                                .testTag("nav.${item.name.lowercase()}")
                                .semantics {
                                    if (hasTransfers) stateDescription = if (pending == 1) "1 active transfer" else "$pending active transfers"
                                }
                                .padding(horizontal = 3.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.indication(interactions, ripple(bounded = false, radius = 20.dp))) {
                                Icon(
                                    item.icon, null, Modifier.size(23.dp).graphicsLayer {
                                        scaleX = 1f + .12f * lift
                                        scaleY = scaleX
                                        translationY = -1.dp.toPx() * lift
                                    },
                                    tint = ink,
                                )
                                if (hasTransfers) {
                                    Box(
                                        Modifier.align(Alignment.TopEnd).size(8.dp)
                                            .background(colors.primary, CircleShape),
                                    )
                                }
                            }
                            Text(
                                item.label, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = if (LocalDensity.current.fontScale > 1.3f) MaterialTheme.typography.labelSmall
                                    else MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}
