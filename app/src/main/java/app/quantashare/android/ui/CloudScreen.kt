package app.quantashare.android.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.quantashare.android.QuantaApplication
import app.quantashare.android.data.AppState
import app.quantashare.android.network.CloudFile
import app.quantashare.android.network.CloudFolder
import app.quantashare.android.network.SharedFile
import app.quantashare.android.ui.theme.Aurora
import app.quantashare.android.ui.theme.LocalAurora
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.util.FileRules
import java.text.DateFormat
import java.util.Date

/** Cloud categories share the file-kind hues so the storage bar and the file list agree. */
private fun Aurora.category(name: String): Color = when (name) { "images" -> coral; "videos" -> magenta; "audio" -> sky; "documents" -> mint; else -> amber }

@Composable fun CloudScreen(state: AppState, ui: TransientState, actions: AppActions, localDetails: (String) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("All files") }
    var device by rememberSaveable { mutableStateOf(false) }
    var folderDialog by rememberSaveable { mutableStateOf(false) }
    var folderName by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<CloudFile?>(null) }
    val sort = ui.cloudSort.replaceFirstChar { it.uppercase() }
    var sortMenu by remember { mutableStateOf(false) }
    val a = LocalAurora.current
    val view = state.preferences.cloudView
    val repository = (LocalContext.current.applicationContext as QuantaApplication).graph.repository
    val labels = mapOf("Images" to "images", "Videos" to "videos", "Audio" to "audio", "Documents" to "documents", "Other" to "other")
    val matching = ui.cloud.files.filter { it.name.contains(search.trim(), true) && (category == "All files" || it.category == labels[category]) }
    val visible = when (sort) { "Oldest" -> matching.sortedBy { it.created_at }; "Biggest" -> matching.sortedByDescending { it.size }; "Smallest" -> matching.sortedBy { it.size }; else -> matching.sortedByDescending { it.created_at } }
    val folders = ui.cloud.folders.filter { it.parent_id == ui.cloudFolderId }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AuroraChip(!device, { device = false }, "Quanta Cloud", accent = a.sky, icon = QuantaIcons.Cloud)
            AuroraChip(device, { device = true }, "This device", accent = a.coral, icon = QuantaIcons.System)
        }
        if (device) LibraryScreen(state.records, localDetails, actions.favorite, actions.chooseFiles, view) { mode -> actions.preferences { it.copy(cloudView = mode) } }
        else LazyVerticalGrid(if (view == "grid") GridCells.Adaptive(150.dp) else GridCells.Fixed(1), Modifier.testTag("cloud.files"), contentPadding = PaddingValues(bottom = 28.dp + LocalDockInset.current), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    ScreenHeader(ui.cloudFolderName, "Your files, everywhere you sign in.", Modifier.arrive(0))
                    StorageCard(ui, Modifier.arrive(1))
                    Row(Modifier.arrive(2), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AuroraButton("Upload files", { if (ui.authSignedIn) actions.chooseCloudFiles() else actions.openSettings() }, Modifier.weight(1f), icon = QuantaIcons.Upload, height = 52.dp, colors = listOf(a.sky, a.iris, a.magenta))
                        SoftButton("New folder", { if (ui.authSignedIn) folderDialog = true else actions.openSettings() }, Modifier.weight(1f), icon = QuantaIcons.Folder, accent = a.amber)
                    }
                    if (ui.cloudFolderId != null) QuietButton("← My Cloud", { actions.browseCloud(null, "My Cloud") }, color = a.sky)
                    SearchField(search, { search = it.take(220) })
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("All files") + labels.keys) { label -> AuroraChip(category == label, { category = label }, label, accent = labels[label]?.let { a.category(it) } ?: a.sky) }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${visible.size} file${if (visible.size == 1) "" else "s"}", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = a.inkMuted)
                        Box {
                            IconButton({ sortMenu = true }, Modifier.testTag("cloud.sort")) { Icon(QuantaIcons.Sort, "Sort files: $sort", Modifier.size(21.dp), tint = a.inkMuted) }
                            DropdownMenu(sortMenu, { sortMenu = false }, shape = RoundedCornerShape(18.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                listOf("Latest", "Oldest", "Biggest", "Smallest").forEach { order -> DropdownMenuItem(text = { Text(order) }, onClick = { sortMenu = false; actions.sortCloud(order.lowercase()) }, leadingIcon = { if (order == sort) Icon(QuantaIcons.Check, null, Modifier.size(18.dp), tint = a.sky) }) }
                            }
                        }
                        FileViewMenu(view) { mode -> actions.preferences { it.copy(cloudView = mode) } }
                    }
                }
            }
            ui.cloudError?.let { error -> item(span = { GridItemSpan(maxLineSpan) }) { NoticeCard(error, error = true, action = { QuietButton("Retry", actions.refreshCloud, color = MaterialTheme.colorScheme.error) }) } }
            if (ui.cloudLoading && ui.cloud.files.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) { LiquidProgress(null, Modifier.fillMaxWidth(.5f), height = 6.dp, colors = listOf(a.sky, a.iris, a.magenta)) } }
            if (search.isBlank() && category == "All files" && folders.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Folders", style = MaterialTheme.typography.titleMedium, color = a.ink)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(folders, key = { "folder-${it.id}" }) { folder ->
                            GlassCard(onClick = { actions.browseCloud(folder.id, folder.name) }, shape = RoundedCornerShape(20.dp), tint = a.amber) {
                                Row(Modifier.padding(start = 10.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    GlowIcon(QuantaIcons.Folder, a.amber, size = 36.dp, iconSize = 18.dp, corner = 12.dp)
                                    Text(folder.name, style = MaterialTheme.typography.titleSmall, color = a.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
            if (visible.isEmpty() && !ui.cloudLoading) item(span = { GridItemSpan(maxLineSpan) }) {
                GlassCard(Modifier.fillMaxWidth(), elevated = false) {
                    AuroraEmpty(if (!ui.authSignedIn) "Sign in to Quanta Cloud" else if (ui.cloud.stats.total_files == 0L) "Your Cloud starts here" else "No matching files", if (!ui.authSignedIn) "Sign in from Profile to save and restore your files." else "Upload photos, videos, music, documents, or any other file.", QuantaIcons.Cloud, a.sky,
                        action = if (!ui.authSignedIn) { { SoftButton("Open profile", actions.openSettings, icon = QuantaIcons.Profile, accent = a.sky) } } else null)
                }
            }
            items(visible, key = { it.id }) { file ->
                val accent = a.category(file.category)
                GlassCard(Modifier.fillMaxWidth().testTag("cloud.file.${file.id}").animateItem(), onClick = { selected = file }, shape = RoundedCornerShape(22.dp)) {
                    if (view == "grid") Column {
                        Box(Modifier.fillMaxWidth().aspectRatio(1.35f).padding(6.dp).clip(RoundedCornerShape(17.dp))
                            .background(Brush.linearGradient(listOf(accent.copy(alpha = if (a.dark) .26f else .16f), accent.copy(alpha = .04f)))), contentAlignment = Alignment.Center) {
                            if (file.category == "images") MediaPreview(file.name, file.mime, file.size, file.share.token, sourceUri = repository.localSource(file.share.token, file.id), cloudFileId = if (file.download_url != null) file.id else null, thumbnail = true)
                            else FileBadge(file.name, file.mime)
                        }
                        Column(Modifier.fillMaxWidth().padding(start = 13.dp, end = 13.dp, bottom = 13.dp, top = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(file.name, style = MaterialTheme.typography.titleSmall, color = a.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(FileRules.size(file.size), style = MaterialTheme.typography.labelMedium, color = a.inkMuted)
                        }
                    } else Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(accent.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
                            if (file.category == "images") MediaPreview(file.name, file.mime, file.size, file.share.token, sourceUri = repository.localSource(file.share.token, file.id), cloudFileId = if (file.download_url != null) file.id else null, thumbnail = true)
                            else FileBadge(file.name, file.mime, Modifier.size(48.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(file.name, style = MaterialTheme.typography.titleSmall, color = a.ink, maxLines = if (view == "details") 2 else 1, overflow = TextOverflow.Ellipsis)
                            Text("${FileRules.size(file.size)} · ${FileRules.kind(file.name, file.mime)}", style = MaterialTheme.typography.labelMedium, color = a.inkMuted)
                            if (view == "details") Text("Added ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(file.created_at))}", style = MaterialTheme.typography.labelSmall, color = a.inkMuted)
                        }
                        Icon(QuantaIcons.Chevron, null, Modifier.size(17.dp), tint = accent)
                    }
                }
            }
        }
    }
    if (folderDialog) AuroraDialog({ folderDialog = false }, "New folder", QuantaIcons.Folder, a.amber,
        body = { OutlinedTextField(folderName, { folderName = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("Folder name") }, singleLine = true, shape = RoundedCornerShape(18.dp), colors = auroraFieldColors(a.amber)) },
        actions = {
            AuroraButton("Create", { actions.createFolder(folderName); folderDialog = false; folderName = "" }, Modifier.fillMaxWidth(), enabled = folderName.isNotBlank(), height = 50.dp, colors = listOf(a.amber, a.coral, a.magenta))
            QuietButton("Cancel", { folderDialog = false }, Modifier.fillMaxWidth(), color = a.inkMuted)
        })
    selected?.let { CloudDetailsSheet(it, { selected = null }, actions, ui.cloud.folders) }
}

/** Storage at a glance: total, file count, and a bar split by file kind. */
@Composable private fun StorageCard(ui: TransientState, modifier: Modifier = Modifier) {
    val a = LocalAurora.current
    val motion = LocalMotion.current
    val categories = ui.cloud.stats.categories.filter { it.files > 0 }
    val total = categories.sumOf { it.bytes }.coerceAtLeast(1)
    val grow by animateFloatAsState(if (categories.isEmpty()) 0f else 1f, tween(if (motion == 0) 0 else 900, easing = EaseOutExpo), label = "Storage bar")
    GlassCard(modifier.fillMaxWidth().animateContentSize(), shape = RoundedCornerShape(28.dp), tint = a.sky) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Column { Text(FileRules.size(ui.cloud.stats.total_bytes), style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"), color = a.ink); Text("stored in Quanta Cloud", style = MaterialTheme.typography.bodySmall, color = a.inkMuted) }
                Column(horizontalAlignment = Alignment.End) { Text("${ui.cloud.stats.total_files}", style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"), color = a.ink); Text("files", style = MaterialTheme.typography.bodySmall, color = a.inkMuted) }
            }
            if (categories.isNotEmpty()) {
                val track = MaterialTheme.colorScheme.surfaceContainerHigh
                Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                    drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2))
                    var x = 0f
                    val gap = 3.dp.toPx()
                    categories.forEach { stats ->
                        val w = (size.width * grow) * (stats.bytes.toFloat() / total)
                        if (w > gap) drawRoundRect(a.category(stats.category), Offset(x, 0f), Size(w - gap, size.height), CornerRadius(size.height / 2))
                        x += w
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.forEach { stats ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(8.dp).clip(PillShape).background(a.category(stats.category)))
                            Text(stats.category.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelMedium, color = a.ink)
                            Text(FileRules.size(stats.bytes), style = MaterialTheme.typography.labelMedium, color = a.inkMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun CloudDetailsSheet(file: CloudFile, dismiss: () -> Unit, actions: AppActions, folders: List<CloudFolder>) {
    val repository = (LocalContext.current.applicationContext as QuantaApplication).graph.repository
    val a = LocalAurora.current
    var rename by remember { mutableStateOf(false) }
    var name by remember(file.id) { mutableStateOf(file.name) }
    var remove by remember { mutableStateOf(false) }
    var move by remember { mutableStateOf(false) }
    var preview by remember(file.id) { mutableStateOf(false) }
    val url = file.share.short_url ?: file.share.url
    AuroraSheet(dismiss, accent = a.sky) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            FileBadge(file.name, file.mime)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(file.name, style = MaterialTheme.typography.headlineSmall, color = a.ink)
                Text("${FileRules.size(file.size)} · Quanta Cloud", style = MaterialTheme.typography.labelMedium, color = a.inkMuted)
            }
        }
        if (preview) {
            MediaPreview(file.name, file.mime, file.size, file.share.token, sourceUri = repository.localSource(file.share.token, file.id), cloudFileId = if (file.download_url != null) file.id else null)
            QuietButton("Close preview", { preview = false }, color = a.inkMuted)
        } else SoftButton("Preview file", { preview = true }, Modifier.fillMaxWidth(), icon = QuantaIcons.Play, accent = a.sky)
        AuroraButton("Download file", { actions.download(file.share.token, SharedFile(file.name, file.size, file.mime, file.created_at, file.share.download_url, preview_url = file.share.preview_url, cloud_file_id = if (file.download_url != null) file.id else null)) }, Modifier.fillMaxWidth(), icon = QuantaIcons.Download, colors = listOf(a.sky, a.iris, a.magenta))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FileAction("Share link", QuantaIcons.Share, { actions.share(url) }, Modifier.weight(1f), accent = a.magenta)
            FileAction("Copy link", QuantaIcons.Copy, { actions.copy(url) }, Modifier.weight(1f), accent = a.iris)
        }
        QrShareCard(url) { actions.saveQr(url) }
        Spacer(Modifier.height(2.dp))
        Text("Manage file", style = MaterialTheme.typography.titleMedium, color = a.ink)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FileAction("Rename", QuantaIcons.Edit, { rename = true }, Modifier.weight(1f), accent = a.coral)
            FileAction("Move", QuantaIcons.Folder, { move = true }, Modifier.weight(1f), accent = a.amber)
            FileAction("Remove", QuantaIcons.Delete, { remove = true }, Modifier.weight(1f), destructive = true)
        }
    }
    if (rename) AuroraDialog({ rename = false }, "Rename file", QuantaIcons.Edit, a.coral,
        body = { OutlinedTextField(name, { name = it.take(255) }, Modifier.fillMaxWidth(), label = { Text("File name") }, singleLine = true, shape = RoundedCornerShape(18.dp), colors = auroraFieldColors(a.coral)) },
        actions = {
            AuroraButton("Save", { actions.renameCloud(file.id, name); rename = false; dismiss() }, Modifier.fillMaxWidth(), enabled = name.isNotBlank(), height = 50.dp)
            QuietButton("Cancel", { rename = false }, Modifier.fillMaxWidth(), color = a.inkMuted)
        })
    if (remove) AuroraDialog({ remove = false }, "Remove from your Cloud?", QuantaIcons.Delete, MaterialTheme.colorScheme.error,
        body = { Text("This removes the file from your personal cloud library. Existing share links remain available.", style = MaterialTheme.typography.bodyMedium, color = a.inkMuted) },
        actions = {
            SoftButton("Remove", { actions.removeCloud(file.id); remove = false; dismiss() }, Modifier.fillMaxWidth(), accent = MaterialTheme.colorScheme.error)
            QuietButton("Keep", { remove = false }, Modifier.fillMaxWidth(), color = a.inkMuted)
        })
    if (move) AuroraDialog({ move = false }, "Move to folder", QuantaIcons.Folder, a.amber,
        body = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FolderOption("My Cloud", QuantaIcons.Cloud, a.sky) { actions.moveCloud(file.id, null); move = false; dismiss() }
                folders.forEach { folder -> FolderOption(folder.name, QuantaIcons.Folder, a.amber) { actions.moveCloud(file.id, folder.id); move = false; dismiss() } }
            }
        },
        actions = { QuietButton("Cancel", { move = false }, Modifier.fillMaxWidth(), color = a.inkMuted) })
}

@Composable private fun FolderOption(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, accent: Color, click: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), onClick = click, shape = RoundedCornerShape(16.dp), elevated = false) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlowIcon(icon, accent, size = 34.dp, iconSize = 17.dp, corner = 11.dp)
            Text(label, style = MaterialTheme.typography.titleSmall, color = LocalAurora.current.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
