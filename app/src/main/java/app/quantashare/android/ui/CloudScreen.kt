package app.quantashare.android.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.quantashare.android.data.AppState
import app.quantashare.android.QuantaApplication
import app.quantashare.android.network.CloudFile
import app.quantashare.android.network.CloudFolder
import app.quantashare.android.network.SharedFile
import app.quantashare.android.util.FileRules

@Composable fun CloudScreen(state: AppState, ui: TransientState, actions: AppActions, localDetails: (String) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("All files") }
    var device by rememberSaveable { mutableStateOf(false) }
    var folderDialog by rememberSaveable { mutableStateOf(false) }
    var folderName by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<CloudFile?>(null) }
    val sort = ui.cloudSort.replaceFirstChar { it.uppercase() }
    var sortMenu by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val repository = (LocalContext.current.applicationContext as QuantaApplication).graph.repository
    val labels = mapOf("Images" to "images", "Videos" to "videos", "Audio" to "audio", "Documents" to "documents", "Other" to "other")
    val matching = ui.cloud.files.filter { it.name.contains(search.trim(), true) && (category == "All files" || it.category == labels[category]) }
    val visible = when (sort) { "Oldest" -> matching.sortedBy { it.created_at }; "Biggest" -> matching.sortedByDescending { it.size }; "Smallest" -> matching.sortedBy { it.size }; else -> matching.sortedByDescending { it.created_at } }
    val folders = ui.cloud.folders.filter { it.parent_id == ui.cloudFolderId }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!device, { device = false }, label = { Text("Quanta Cloud") }, leadingIcon = { Icon(QuantaIcons.Cloud, null, Modifier.size(17.dp)) })
                FilterChip(device, { device = true }, label = { Text("This device") })
            }
            Box {
                IconButton({ sortMenu = true }, Modifier.testTag("cloud.sort")) { Icon(QuantaIcons.Sort, "Sort files: $sort") }
                DropdownMenu(sortMenu, { sortMenu = false }) {
                    listOf("Latest", "Oldest", "Biggest", "Smallest").forEach { order -> DropdownMenuItem(text = { Text(order) }, onClick = { sortMenu = false; actions.sortCloud(order.lowercase()) }, leadingIcon = { if (order == sort) Icon(QuantaIcons.Check, null, Modifier.size(18.dp)) }) }
                }
            }
        }
        if (device) LibraryScreen(state.records, localDetails, actions.favorite, actions.chooseFiles)
        else LazyVerticalGrid(GridCells.Adaptive(155.dp), contentPadding = PaddingValues(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Eyebrow("YOUR FILES, EVERYWHERE", QuantaIcons.Cloud)
                    Text(ui.cloudFolderName, style = MaterialTheme.typography.headlineLarge)
                    Surface(Modifier.fillMaxWidth().animateContentSize(), RoundedCornerShape(20.dp), color = colors.primaryContainer) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column { Text(FileRules.size(ui.cloud.stats.total_bytes), style = MaterialTheme.typography.headlineMedium, color = colors.onPrimaryContainer); Text("stored in Quanta Cloud", style = MaterialTheme.typography.bodySmall, color = colors.onPrimaryContainer) }
                                Column(horizontalAlignment = Alignment.End) { Text("${ui.cloud.stats.total_files}", style = MaterialTheme.typography.headlineMedium, color = colors.onPrimaryContainer); Text("files", style = MaterialTheme.typography.bodySmall, color = colors.onPrimaryContainer) }
                            }
                            if (ui.cloud.stats.categories.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(ui.cloud.stats.categories.filter { it.files > 0 }) { stats ->
                                    Column { Text(stats.category.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall, color = colors.onPrimaryContainer); Text(FileRules.size(stats.bytes), style = MaterialTheme.typography.bodySmall, color = colors.onPrimaryContainer) }
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button({ if (ui.authSignedIn) actions.chooseCloudFiles() else actions.openSettings() }, Modifier.weight(1f)) { Icon(QuantaIcons.Upload, null, Modifier.size(18.dp)); Text("Upload files", Modifier.padding(start = 8.dp)) }
                        OutlinedButton({ if (ui.authSignedIn) folderDialog = true else actions.openSettings() }, Modifier.weight(1f)) { Icon(QuantaIcons.Folder, null, Modifier.size(18.dp)); Text("New folder", Modifier.padding(start = 8.dp)) }
                    }
                    if (ui.cloudFolderId != null) TextButton({ actions.browseCloud(null, "My Cloud") }) { Text("← My Cloud") }
                    OutlinedTextField(search, { search = it.take(220) }, Modifier.fillMaxWidth().testTag("library.search"), placeholder = { Text("Find a file…") }, leadingIcon = { Icon(QuantaIcons.Search, null) }, singleLine = true, shape = RoundedCornerShape(18.dp))
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(listOf("All files") + labels.keys) { label -> FilterChip(category == label, { category = label }, label = { Text(label) }) } } }
            ui.cloudError?.let { error -> item(span = { GridItemSpan(maxLineSpan) }) { NoticeCard(error, error = true, action = { TextButton(actions.refreshCloud) { Text("Retry") } }) } }
            if (ui.cloudLoading && ui.cloud.files.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) } }
            if (search.isBlank() && category == "All files" && folders.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Folders", style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(folders, key = { "folder-${it.id}" }) { folder ->
                            Card({ actions.browseCloud(folder.id, folder.name) }, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = colors.secondaryContainer)) {
                                Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon(QuantaIcons.Folder, null, Modifier.size(23.dp), tint = colors.primary); Text(folder.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            }
                        }
                    }
                }
            }
            if (visible.isEmpty() && !ui.cloudLoading) item(span = { GridItemSpan(maxLineSpan) }) { EmptyState(if (!ui.authSignedIn) "Sign in to Quanta Cloud" else if (ui.cloud.stats.total_files == 0L) "Your Cloud starts here" else "No matching files", if (!ui.authSignedIn) "Connect your Google account in Profile to save and restore your files." else "Upload photos, videos, music, documents, or any other file.", QuantaIcons.Cloud, action = if (!ui.authSignedIn) { { TextButton(actions.openSettings) { Text("Open profile") } } } else null) }
            items(visible, key = { it.id }) { file ->
                Card({ selected = file }, Modifier.fillMaxWidth().testTag("cloud.file.${file.id}"), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow), border = BorderStroke(1.dp, colors.outlineVariant)) {
                    Column {
                        Box(Modifier.fillMaxWidth().aspectRatio(1.15f).background(colors.surfaceContainer), contentAlignment = Alignment.Center) {
                            if (file.category == "images") MediaPreview(file.name, file.mime, file.size, file.share.token, sourceUri = repository.localSource(file.share.token, file.id), thumbnail = true)
                            else FileBadge(file.name, file.mime, large = true)
                        }
                        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(file.name, style = MaterialTheme.typography.titleSmall, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(FileRules.size(file.size), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    if (folderDialog) AlertDialog(onDismissRequest = { folderDialog = false }, title = { Text("New folder") }, text = { OutlinedTextField(folderName, { folderName = it.take(120) }, label = { Text("Folder name") }, singleLine = true) },
        confirmButton = { TextButton({ actions.createFolder(folderName); folderDialog = false; folderName = "" }, enabled = folderName.isNotBlank()) { Text("Create") } }, dismissButton = { TextButton({ folderDialog = false }) { Text("Cancel") } })
    selected?.let { CloudDetailsSheet(it, { selected = null }, actions, ui.cloud.folders) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun CloudDetailsSheet(file: CloudFile, dismiss: () -> Unit, actions: AppActions, folders: List<CloudFolder>) {
    val repository = (LocalContext.current.applicationContext as QuantaApplication).graph.repository
    var rename by remember { mutableStateOf(false) }
    var name by remember(file.id) { mutableStateOf(file.name) }
    var remove by remember { mutableStateOf(false) }
    var move by remember { mutableStateOf(false) }
    var preview by remember(file.id) { mutableStateOf(false) }
    val url = file.share.short_url ?: file.share.url
    ModalBottomSheet(dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(file.name, style = MaterialTheme.typography.headlineSmall)
            Text("${FileRules.size(file.size)} · Quanta Cloud", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (preview) {
                MediaPreview(file.name, file.mime, file.size, file.share.token, sourceUri = repository.localSource(file.share.token, file.id))
                TextButton({ preview = false }) { Text("Close preview") }
            } else OutlinedButton({ preview = true }, Modifier.fillMaxWidth()) { FileBadge(file.name, file.mime); Text("Preview file", Modifier.padding(start = 12.dp)) }
            Button({ actions.download(file.share.token, SharedFile(file.name, file.size, file.mime, file.created_at, file.share.download_url, preview_url = file.share.preview_url)) }, Modifier.fillMaxWidth()) { Icon(QuantaIcons.Download, null, Modifier.size(18.dp)); Text("Download", Modifier.padding(start = 8.dp)) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton({ actions.share(url) }, Modifier.weight(1f)) { Text("Share link") }
                OutlinedButton({ actions.copy(url) }, Modifier.weight(1f)) { Text("Copy link") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { QrCode(url) }
            TextButton({ actions.saveQr(url) }, Modifier.fillMaxWidth()) { Text("Download QR") }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { TextButton({ rename = true }) { Text("Rename") }; TextButton({ move = true }) { Text("Move") }; TextButton({ remove = true }) { Text("Remove", color = MaterialTheme.colorScheme.error) } }
        }
    }
    if (rename) AlertDialog({ rename = false }, title = { Text("Rename file") }, text = { OutlinedTextField(name, { name = it.take(255) }, label = { Text("File name") }, singleLine = true) },
        confirmButton = { TextButton({ actions.renameCloud(file.id, name); rename = false; dismiss() }, enabled = name.isNotBlank()) { Text("Save") } }, dismissButton = { TextButton({ rename = false }) { Text("Cancel") } })
    if (remove) AlertDialog({ remove = false }, title = { Text("Remove from your Cloud?") }, text = { Text("This removes the file from your personal cloud library. Existing share links remain available.") },
        confirmButton = { TextButton({ actions.removeCloud(file.id); remove = false; dismiss() }) { Text("Remove", color = MaterialTheme.colorScheme.error) } }, dismissButton = { TextButton({ remove = false }) { Text("Keep") } })
    if (move) AlertDialog({ move = false }, title = { Text("Move to folder") }, text = { Column {
        TextButton({ actions.moveCloud(file.id, null); move = false; dismiss() }) { Icon(QuantaIcons.Cloud, null, Modifier.size(18.dp)); Text("My Cloud", Modifier.padding(start = 8.dp)) }
        folders.forEach { folder -> TextButton({ actions.moveCloud(file.id, folder.id); move = false; dismiss() }) { Icon(QuantaIcons.Folder, null, Modifier.size(18.dp)); Text(folder.name, Modifier.padding(start = 8.dp)) } }
    } }, confirmButton = { TextButton({ move = false }) { Text("Cancel") } })
}
