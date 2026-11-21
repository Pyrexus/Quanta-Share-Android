package app.quantashare.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.quantashare.android.R
import app.quantashare.android.data.AppState
import app.quantashare.android.data.AppTheme
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.ui.theme.LocalAurora
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.ui.theme.LocalOled
import app.quantashare.android.util.FileRules

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", QuantaIcons.Home), TRANSFERS("Transfers", QuantaIcons.Transfers), LIBRARY("Cloud", QuantaIcons.Cloud), SETTINGS("Profile", QuantaIcons.Profile)
}

/** Space the floating dock occupies over scrolling content; lists pad their end by this much. */
val LocalDockInset = staticCompositionLocalOf<Dp> { 0.dp }

@Composable fun QuantaApp(state: AppState, ui: TransientState = TransientState(), actions: AppActions = AppActions(), canLock: Boolean = true, historyError: String? = null) {
    var tabName by rememberSaveable { mutableStateOf(Tab.HOME.name) }
    val tab = Tab.valueOf(tabName)
    var detailsId by rememberSaveable { mutableStateOf<String?>(null) }
    var info by rememberSaveable { mutableStateOf<String?>(null) }
    var confirm by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmId by rememberSaveable { mutableStateOf<String?>(null) }
    val duration = LocalMotion.current
    val oled = LocalOled.current
    val aurora = LocalAurora.current
    LaunchedEffect(ui.route) { ui.route?.let { route -> if (Tab.entries.any { it.name == route }) tabName = route; actions.routeConsumed() } }
    LaunchedEffect(tab) { if (tab == Tab.LIBRARY) actions.refreshCloud() }
    BackHandler(tab != Tab.HOME && detailsId == null && info == null && confirm == null && !ui.receive.open && ui.incomingFiles.isEmpty()) { tabName = Tab.HOME.name }
    val details: (String) -> Unit = { detailsId = it }
    val remove: (String) -> Unit = { confirm = "remove"; confirmId = it }
    val cancel: (String) -> Unit = { confirm = "cancel"; confirmId = it }
    val canClear = state.records.none { it.status.pending || it.kind == TransferKind.UPLOAD && it.status !in setOf(TransferStatus.COMPLETE, TransferStatus.CANCELLED) }
    val navTabs = listOf(Tab.HOME, Tab.TRANSFERS, Tab.LIBRARY)
    val tabs = listOf(
        AuroraTab(Tab.HOME.label, Tab.HOME.icon, "nav.home", aurora.iris),
        AuroraTab(Tab.TRANSFERS.label, Tab.TRANSFERS.icon, "nav.transfers", aurora.mint),
        AuroraTab(Tab.LIBRARY.label, Tab.LIBRARY.icon, "nav.library", aurora.sky),
    )
    val activeTransfers = state.records.count { it.status.pending }
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val wide = maxWidth >= 840.dp
        AuroraBackdrop(Modifier.fillMaxWidth().height(460.dp), intensity = if (tab == Tab.HOME) 1f else .7f)
        Row(Modifier.fillMaxSize()) {
            if (wide) AuroraNavRail(tabs, navTabs.indexOf(tab).coerceAtLeast(0), { tabName = navTabs[it].name }, Modifier.statusBarsPadding().navigationBarsPadding())
            Column(Modifier.weight(1f).fillMaxSize()) {
                TopBar(state, oled, activeTransfers, { tabName = Tab.SETTINGS.name }, { actions.preferences { it.copy(theme = if (oled) AppTheme.LIGHT else AppTheme.OLED) } }) { tabName = Tab.TRANSFERS.name }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    CompositionLocalProvider(LocalDockInset provides if (wide) 16.dp else 104.dp) {
                        Box(Modifier.widthIn(max = 1024.dp).fillMaxSize().edgeFade(top = 18.dp, bottomClear = if (wide) 0.dp else navInset + 46.dp, bottomFade = if (wide) 18.dp else 56.dp).padding(horizontal = if (wide) 28.dp else 20.dp).then(if (wide) Modifier.navigationBarsPadding() else Modifier)) {
                            if (historyError != null) Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                                Text("Local history needs attention", style = MaterialTheme.typography.headlineMedium)
                                NoticeCard(historyError, error = true)
                                SoftButton("Reset local history", { confirm = "reset" }, accent = MaterialTheme.colorScheme.error)
                            } else AnimatedContent(tab, transitionSpec = { pageTransition(initialState.ordinal, targetState.ordinal, duration) }, label = "Navigation") { page ->
                                when (page) {
                                    Tab.HOME -> HomeScreen(state.records, ui.service, actions.chooseFiles, { actions.openReceive("") }, { tabName = Tab.TRANSFERS.name }, { tabName = Tab.LIBRARY.name }, details, actions.refreshService)
                                    Tab.TRANSFERS -> TransfersScreen(state.records, actions.pause, actions.resume, cancel, details, actions.saveElsewhere, remove, actions.chooseFiles)
                                    Tab.LIBRARY -> CloudScreen(state, ui, actions, details)
                                    Tab.SETTINGS -> SettingsScreen(state.preferences, actions, canLock, canClear, { info = it }, { confirm = "reset" }, state.cloudIdentity, ui.authLoading, ui.authError, ui.update)
                                }
                            }
                        }
                    }
                    if (!wide) AuroraNavBar(tabs, navTabs.indexOf(tab), { tabName = navTabs[it].name },
                        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 12.dp).widthIn(max = 520.dp))
                }
            }
        }
    }
    if (ui.receive.open) ReceiveSheet(ui.receive, actions)
    if (ui.incomingFiles.isNotEmpty() && ui.duplicateUpload == null) IncomingFilesSheet(ui.incomingFiles, actions.confirmIncoming, actions.dismissIncoming, state.preferences, actions, ui.incomingSubmitting)
    ui.duplicateUpload?.let { duplicate ->
        AuroraDialog(onDismiss = actions.dismissDuplicates, icon = QuantaIcons.Copy, accent = aurora.amber, title = "A file with this name exists", body = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Use the existing file, or keep both by uploading a renamed copy. Matching names do not always mean matching contents.", style = MaterialTheme.typography.bodyMedium, color = aurora.inkMuted)
                Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    duplicate.conflicts.forEach { conflict ->
                        GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), elevated = false) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(conflict.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(if (conflict.inSelection) "Already in this selection" else "Already in your library", style = MaterialTheme.typography.bodySmall, color = aurora.inkMuted)
                                if (conflict.selectedSize != conflict.existingSize) Text("Selected: ${FileRules.size(conflict.selectedSize)} · Existing: ${FileRules.size(conflict.existingSize)}", style = MaterialTheme.typography.labelMedium, color = aurora.inkMuted)
                                Text("Copy: ${conflict.copyName}", style = MaterialTheme.typography.bodySmall, color = aurora.iris, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                if (duplicate.remainingCount > 0) Text("${duplicate.remainingCount} other file${if (duplicate.remainingCount == 1) "" else "s"} will upload as usual.", style = MaterialTheme.typography.bodySmall, color = aurora.inkMuted)
            }
        }, actions = {
            AuroraButton("Upload copies", { actions.resolveDuplicates(true) }, Modifier.fillMaxWidth().testTag("duplicates.copy"), enabled = !ui.incomingSubmitting, height = 52.dp)
            SoftButton("Use existing", { actions.resolveDuplicates(false) }, Modifier.fillMaxWidth().testTag("duplicates.existing"), enabled = !ui.incomingSubmitting)
            QuietButton("Cancel", actions.dismissDuplicates, Modifier.fillMaxWidth(), color = aurora.inkMuted, enabled = !ui.incomingSubmitting)
        })
    }
    detailsId?.let { id -> state.records.find { it.id == id }?.let { FileDetailsSheet(it, { detailsId = null }, actions, remove) } }
    info?.let { InfoSheet(it, { info = null }, actions.docs) }
    confirm?.let { kind ->
        val error = MaterialTheme.colorScheme.error
        AuroraDialog(onDismiss = { confirm = null }, icon = if (kind == "cancel") QuantaIcons.Close else QuantaIcons.Delete, accent = error,
            title = when (kind) { "cancel" -> "Stop this transfer?"; "reset" -> "Clear local history?"; else -> "Remove this saved entry?" },
            body = { Text(when (kind) { "cancel" -> "We’ll stop the transfer and request cleanup of unfinished copies. Your original file is kept."; "reset" -> "This removes saved links and transfer history from this device. Hosted files and files in your chosen folders stay available."; else -> "This removes the entry from this device. The hosted link and any files you saved stay available." }, style = MaterialTheme.typography.bodyMedium, color = aurora.inkMuted) },
            actions = {
                SoftButton(if (kind == "cancel") "Stop transfer" else if (kind == "reset") "Clear history" else "Remove", { val id = confirmId; confirm = null; confirmId = null; when (kind) { "cancel" -> id?.let(actions.cancel); "reset" -> actions.reset(); else -> id?.let(actions.remove) } }, Modifier.fillMaxWidth(), accent = error)
                QuietButton("Keep it", { confirm = null }, Modifier.fillMaxWidth(), color = aurora.inkMuted)
            })
    }
}

/**
 * Masks scrolling content so it dissolves under the top bar and before the floating dock,
 * rather than ghosting through the glass. [bottomClear] is the band at the bottom kept empty.
 */
private fun Modifier.edgeFade(top: Dp, bottomClear: Dp, bottomFade: Dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val h = size.height.coerceAtLeast(1f)
        val clearStart = ((h - bottomClear.toPx()) / h).coerceIn(0f, 1f)
        val fadeStart = ((h - bottomClear.toPx() - bottomFade.toPx()) / h).coerceIn(0f, clearStart)
        val topEnd = (top.toPx() / h).coerceIn(0f, fadeStart)
        drawRect(Brush.verticalGradient(0f to Color.Transparent, topEnd to Color.Black, fadeStart to Color.Black, clearStart to Color.Transparent, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }

/** Tabs to the right slide in from the right, tabs to the left from the left; a small settle in scale sells depth. */
private fun pageTransition(from: Int, to: Int, duration: Int): ContentTransform {
    if (duration == 0) return EnterTransition.None togetherWith ExitTransition.None
    val direction = if (to >= from) 1 else -1
    return (fadeIn(tween(duration, delayMillis = duration / 6)) + slideInHorizontally(tween(duration + 120, easing = EaseOutExpo)) { direction * it / 9 } + scaleIn(tween(duration + 120, easing = EaseOutExpo), initialScale = .98f))
        .togetherWith(fadeOut(tween(duration / 2)) + slideOutHorizontally(tween(duration, easing = EaseOutExpo)) { -direction * it / 14 })
}

@Composable private fun TopBar(state: AppState, oled: Boolean, active: Int, profile: () -> Unit, toggleTheme: () -> Unit, transfers: () -> Unit) {
    val a = LocalAurora.current
    Row(Modifier.fillMaxWidth().statusBarsPadding().height(60.dp).padding(start = 20.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.Image(painterResource(R.drawable.ic_quanta_mark), "Quanta Share", Modifier.size(30.dp))
        Spacer(Modifier.size(10.dp))
        Text("Quanta Share", style = MaterialTheme.typography.titleLarge, color = a.ink)
        Spacer(Modifier.weight(1f))
        if (active > 0) Row(Modifier.clip(CircleShape).background(a.mint.copy(alpha = if (a.dark) .16f else .12f)).border(1.dp, a.mint.copy(alpha = .3f), CircleShape)
            .semantics { contentDescription = "$active transfer${if (active == 1) "" else "s"} in progress" }
            .padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            QuietButton("$active live", transfers, color = a.mint, icon = null)
        }
        IconButton(toggleTheme, Modifier.testTag("theme.toggle")) { Icon(if (oled) QuantaIcons.Sun else QuantaIcons.Moon, if (oled) "Switch to light theme" else "Switch to OLED theme", tint = a.inkMuted) }
        IconButton(profile, Modifier.testTag("nav.settings").semantics { contentDescription = "Open profile and settings" }) {
            ProfileAvatar(state.cloudIdentity?.name, state.cloudIdentity?.photoUrl, Modifier.size(34.dp))
        }
    }
}

/** House dialog: glass panel, accent-washed icon, stacked full-width actions. */
@Composable fun AuroraDialog(onDismiss: () -> Unit, title: String, icon: ImageVector? = null, accent: androidx.compose.ui.graphics.Color = LocalAurora.current.iris,
    body: @Composable () -> Unit, actions: @Composable () -> Unit) {
    val a = LocalAurora.current
    AlertDialog(onDismissRequest = onDismiss, shape = RoundedCornerShape(30.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 0.dp,
        icon = icon?.let { { GlowIcon(it, accent, size = 52.dp, iconSize = 24.dp, corner = 18.dp) } },
        title = { Text(title, style = MaterialTheme.typography.headlineSmall, color = a.ink) },
        text = body,
        confirmButton = { Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) { actions() } })
}
