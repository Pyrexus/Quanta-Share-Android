package app.quantashare.android.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.quantashare.android.BuildConfig
import app.quantashare.android.data.Preferences
import app.quantashare.android.data.SelectedFile
import app.quantashare.android.network.SharedCollection
import app.quantashare.android.network.SharedFile
import app.quantashare.android.network.UrlPolicy
import app.quantashare.android.ui.theme.LocalAurora
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.util.FileRules
import app.quantashare.android.util.QrImageReader
import kotlin.math.absoluteValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable fun ReceiveSheet(state: ReceiveState, actions: AppActions) {
    var preview by remember(state.token) { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val urls = remember { UrlPolicy(BuildConfig.API_ORIGIN) }
    val a = LocalAurora.current
    val pickQr = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            scanning = true; scanError = null
            try {
                val link = QrImageReader.read(context.contentResolver, uri, urls)
                actions.editReceive(link)
                actions.inspectLink()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { scanError = if (error is java.io.IOException) error.message else "This image could not be read. Choose another QR image." }
            finally { scanning = false }
        }
    }
    AuroraSheet(actions.dismissReceive, accent = a.magenta, spacing = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GlowIcon(QuantaIcons.Download, a.magenta, size = 50.dp, iconSize = 23.dp, corner = 17.dp)
            Column(Modifier.weight(1f)) {
                Text("Bring it here.", style = MaterialTheme.typography.headlineMedium, color = a.ink)
                Text("Paste a link or choose a QR image to open a shared file.", style = MaterialTheme.typography.bodyMedium, color = a.inkMuted)
            }
        }
        OutlinedTextField(state.input, actions.editReceive, Modifier.fillMaxWidth().testTag("receive.input"), label = { Text("Quanta Share link") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false), singleLine = true, shape = RoundedCornerShape(20.dp),
            leadingIcon = { Icon(QuantaIcons.Link, null, Modifier.size(19.dp)) },
            trailingIcon = { IconButton(actions.pasteLink) { Icon(QuantaIcons.Copy, "Paste a link from clipboard", Modifier.size(19.dp)) } }, isError = state.error != null, colors = auroraFieldColors(a.magenta))
        SoftButton(if (scanning) "Reading QR image…" else "Choose QR from gallery", { scanError = null; try { pickQr.launch("image/*") } catch (_: Exception) { scanError = "The gallery could not be opened. Try pasting the link instead." } },
            Modifier.fillMaxWidth().testTag("receive.scanQr"), icon = QuantaIcons.Image, accent = a.coral, enabled = !scanning && !state.loading, loading = scanning)
        scanError?.let { NoticeCard(it, error = true) }
        state.error?.let { NoticeCard(it, error = true) }
        if (state.file == null && state.collection == null) AuroraButton(if (state.loading) "Checking link…" else "Open link", actions.inspectLink, Modifier.fillMaxWidth().testTag("receive.inspect"),
            trailing = if (state.loading) null else QuantaIcons.Arrow, enabled = state.input.isNotBlank() && !state.loading && !scanning, loading = state.loading, colors = listOf(a.magenta, a.coral, a.amber))
        state.file?.let { file ->
            GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), tint = a.kind(FileRules.kind(file.name, file.mime))) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    file.sender_name?.let { Text("Shared by $it", style = MaterialTheme.typography.labelLarge, color = a.magenta) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        FileBadge(file.name, file.mime)
                        Column(Modifier.weight(1f)) {
                            Text(file.name, style = MaterialTheme.typography.titleMedium, color = a.ink)
                            Text("${FileRules.size(file.size)} · ${FileRules.kind(file.name, file.mime)}", style = MaterialTheme.typography.labelMedium, color = a.inkMuted)
                        }
                    }
                    if (file.one_time) Text("One-time download. Preview is disabled; save the file to claim it.", style = MaterialTheme.typography.bodySmall, color = a.amber)
                    file.expires_at?.let { Text("Expires ${java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(it))}", style = MaterialTheme.typography.labelMedium, color = a.inkMuted) }
                }
            }
            if (!file.one_time) SoftButton(if (preview) "Close preview" else "Preview file", { preview = !preview }, Modifier.fillMaxWidth(), icon = if (preview) QuantaIcons.Close else QuantaIcons.Play, accent = a.iris)
            AnimatedVisibility(preview && !file.one_time, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) { MediaPreview(file.name, file.mime, file.size, state.token) }
            AuroraButton("Save file", { state.token?.let { actions.download(it, file) } }, Modifier.fillMaxWidth().testTag("receive.download"), icon = QuantaIcons.Download, enabled = !state.loading)
            Text("You choose the folder. We check the full file before saving it. Only open files from people you trust.", style = MaterialTheme.typography.bodySmall, color = a.inkMuted)
            QuietButton("Report this file", { actions.report(state.token) }, color = a.inkMuted)
        }
        state.collection?.let { CollectionViewer(it, actions) }
    }
}

@Composable fun IncomingFilesSheet(files: List<SelectedFile>, confirm: () -> Unit, dismiss: () -> Unit, preferences: Preferences = Preferences(), actions: AppActions = AppActions(), submitting: Boolean = false) {
    var previewUri by remember(files) { mutableStateOf<String?>(null) }
    val a = LocalAurora.current
    AuroraSheet(dismiss, accent = a.iris, spacing = 14.dp) {
        Text("Ready to share?", style = MaterialTheme.typography.headlineMedium, color = a.ink)
        Text("${files.size} file${if (files.size == 1) "" else "s"} selected. ${if (files.size > 1 && preferences.batchUpload) "One link, one beautiful collection." else "A private link for each file."}", style = MaterialTheme.typography.bodyMedium, color = a.inkMuted)
        files.forEach { file ->
            GlassCard(Modifier.fillMaxWidth(), onClick = { previewUri = if (previewUri == file.uri) null else file.uri }, shape = RoundedCornerShape(20.dp), elevated = false) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FileBadge(file.name, file.mime)
                    Column(Modifier.weight(1f)) { Text(file.name, style = MaterialTheme.typography.titleSmall, color = a.ink, maxLines = 2, overflow = TextOverflow.Ellipsis); Text("${FileRules.size(file.size)} · Tap to preview", style = MaterialTheme.typography.labelMedium, color = a.inkMuted) }
                    Icon(if (previewUri == file.uri) QuantaIcons.Close else QuantaIcons.Play, null, Modifier.size(18.dp), tint = a.inkMuted)
                }
            }
            AnimatedVisibility(previewUri == file.uri, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) { MediaPreview(file.name, file.mime, file.size, sourceUri = file.uri) }
        }
        GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), elevated = false) {
            if (files.size > 1) { UploadOption("Batch upload", "One link with a swipeable gallery", preferences.batchUpload, accent = a.iris) { value -> actions.preferences { it.copy(batchUpload = value) } }; OptionDivider() }
            UploadOption("Save to Quanta Cloud", "Keep these files in your personal cloud", preferences.saveToCloud, accent = a.sky) { value -> actions.preferences { it.copy(saveToCloud = value) } }
            OptionDivider()
            UploadOption(if (preferences.displayName.isNotBlank()) "Share as ${preferences.displayName}" else "Share with your name", if (preferences.displayName.isBlank()) "Set your name in Profile first" else "Turn off to share anonymously", preferences.shareWithName, preferences.displayName.isNotBlank(), accent = a.coral) { value -> actions.preferences { it.copy(shareWithName = value) } }
            OptionDivider()
            UploadOption("One-time download", "One recipient per file. Interrupted downloads can resume.", preferences.oneTimeShare, !submitting, tag = "incoming.oneTime", accent = a.amber) { value -> actions.preferences { it.copy(oneTimeShare = value) } }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Link expiry", style = MaterialTheme.typography.titleMedium, color = a.ink)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to "Never", 3600L to "1 hour", 86400L to "1 day", 604800L to "7 days", 2592000L to "30 days").forEach { (seconds, label) ->
                    AuroraChip(preferences.shareExpiresIn == seconds, { actions.preferences { it.copy(shareExpiresIn = seconds) } }, label, accent = a.magenta, enabled = !submitting)
                }
            }
            Text("Starts when the upload completes. Your Cloud copy is kept.", style = MaterialTheme.typography.bodySmall, color = a.inkMuted)
        }
        AuroraButton(if (submitting) "Starting upload…" else "Share ${if (files.size == 1) "file" else "files"}", confirm, Modifier.fillMaxWidth().testTag("incoming.confirm"), icon = QuantaIcons.Upload, enabled = !submitting, loading = submitting, height = 58.dp)
        QuietButton("Not now", dismiss, Modifier.fillMaxWidth(), color = a.inkMuted)
    }
}

@Composable private fun OptionDivider() { Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(LocalAurora.current.hairline)) }

@Composable private fun UploadOption(title: String, detail: String, checked: Boolean, enabled: Boolean = true, tag: String = "", accent: Color = LocalAurora.current.iris, change: (Boolean) -> Unit) {
    val a = LocalAurora.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(8.dp).clip(PillShape).background(if (checked && enabled) accent else a.inkFaint.copy(alpha = .5f)))
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall, color = if (enabled) a.ink else a.inkFaint); Text(detail, style = MaterialTheme.typography.bodySmall, color = a.inkMuted) }
        Switch(checked, change, enabled = enabled, colors = auroraSwitchColors(accent), modifier = if (tag.isEmpty()) Modifier else Modifier.testTag(tag))
    }
}

/** Swipeable gallery. Neighbouring pages shrink and fade so the current file sits forward. */
@Composable fun CollectionViewer(collection: SharedCollection, actions: AppActions) {
    val pager = rememberPagerState(pageCount = { collection.files.size })
    val scope = rememberCoroutineScope()
    val a = LocalAurora.current
    val motion = LocalMotion.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(collection.name, style = MaterialTheme.typography.headlineSmall, color = a.ink)
        collection.sender_name?.let { Text("Shared by $it", style = MaterialTheme.typography.labelLarge, color = a.magenta) }
        HorizontalPager(pager, Modifier.fillMaxWidth().height(540.dp), pageSpacing = 14.dp) { index ->
            val file = collection.files[index]
            val offset = ((pager.currentPage - index) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
            GlassCard(Modifier.fillMaxWidth().graphicsLayer { if (motion > 0) { val s = 1f - offset * .08f; scaleX = s; scaleY = s; alpha = 1f - offset * .45f } }, shape = RoundedCornerShape(28.dp), elevated = false) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(file.name, style = MaterialTheme.typography.titleMedium, color = a.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (!file.share.one_time) MediaPreview(file.name, file.mime, file.size, file.share.token)
                    else Text("One-time download · preview unavailable", style = MaterialTheme.typography.bodyMedium, color = a.amber)
                    Text(FileRules.size(file.size), style = MaterialTheme.typography.labelMedium, color = a.inkMuted)
                    AuroraButton("Download this file", { actions.download(file.share.token, SharedFile(file.name, file.size, file.mime, file.created_at, file.share.download_url, collection.sender_name, file.share.preview_url, file.share.expires_at, file.share.one_time)) }, Modifier.fillMaxWidth(), icon = QuantaIcons.Download, height = 52.dp)
                }
            }
        }
        if (collection.files.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            QuietButton("Previous", { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }, enabled = pager.currentPage > 0)
            Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "File ${pager.currentPage + 1} of ${collection.files.size}" }, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                if (collection.files.size <= 12) collection.files.indices.forEach { i ->
                    val w by animateFloatAsState(if (i == pager.currentPage) 18f else 6f, tween(if (motion == 0) 0 else 260, easing = EaseOutExpo), label = "Pager dot")
                    Box(Modifier.height(6.dp).width(w.dp).clip(PillShape).background(if (i == pager.currentPage) a.iris else a.inkFaint.copy(alpha = .4f)))
                } else Text("${pager.currentPage + 1} / ${collection.files.size}", style = MaterialTheme.typography.labelLarge, color = a.ink)
            }
            QuietButton("Next", { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }, enabled = pager.currentPage + 1 < collection.files.size)
        }
    }
}
