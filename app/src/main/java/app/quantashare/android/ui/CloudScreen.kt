package app.quantashare.android.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.quantashare.android.QuantaApplication
import app.quantashare.android.data.AppState
import app.quantashare.android.network.CloudFile
import app.quantashare.android.network.CloudFolder
import app.quantashare.android.network.SharedFile
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.util.FileRules
import java.text.DateFormat
import java.util.Date

@Composable
fun CloudScreen(
    state: AppState,
    ui: TransientState,
    actions: AppActions,
    localDetails: (String) -> Unit,
    initialQuery: String? = null,
    initialFileId: String? = null,
    onInitialFileConsumed: () -> Unit = {},
) {
    var search by rememberSaveable(initialQuery) { mutableStateOf(initialQuery.orEmpty()) }
    var category by rememberSaveable { mutableStateOf("All files") }
    var device by rememberSaveable(initialQuery) { mutableStateOf(false) }
    var folderDialog by rememberSaveable { mutableStateOf(false) }
    var folderName by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<CloudFile?>(null) }
    androidx.compose.runtime.LaunchedEffect(initialFileId, ui.cloud.files) {
        val id = initialFileId ?: return@LaunchedEffect
        ui.cloud.files.firstOrNull { it.id == id }?.let {
            selected = it
            onInitialFileConsumed()
        }
    }
    val sort = ui.cloudSort.replaceFirstChar { it.uppercase() }
    var sortMenu by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val view = state.preferences.cloudView
    val repository = (LocalContext.current.applicationContext as QuantaApplication).graph.repository
    val labels =
        mapOf(
            "Images" to "images",
            "Videos" to "videos",
            "Audio" to "audio",
            "Documents" to "documents",
            "Other" to "other",
        )
    val matching =
        ui.cloud.files.filter {
            it.name.contains(search.trim(), true) &&
                (category == "All files" || it.category == labels[category])
        }
    val visible =
        when (sort) {
            "Oldest" -> matching.sortedBy { it.created_at }
            "Biggest" -> matching.sortedByDescending { it.size }
            "Smallest" -> matching.sortedBy { it.size }
            else -> matching.sortedByDescending { it.created_at }
        }
    val folders = ui.cloud.folders.filter { it.parent_id == ui.cloudFolderId }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                !device,
                { device = false },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                label = { Text("Quanta Cloud") },
            )
            SegmentedButton(
                device,
                { device = true },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                label = { Text("This device") },
            )
        }
        if (device)
            LibraryScreen(
                state.records,
                localDetails,
                actions.favorite,
                actions.chooseFiles,
                view,
                initialSearch = search,
            ) { mode ->
                actions.preferences { it.copy(cloudView = mode) }
            }
        else
            RefreshableContent(
                ui.cloudLoading,
                actions.refreshCloud,
                Modifier.weight(1f).fillMaxWidth(),
            ) {
                LazyVerticalGrid(
                    fileGridCells(view),
                    Modifier.fillMaxSize().testTag("cloud.files"),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(ui.cloudFolderName, style = MaterialTheme.typography.headlineLarge)
                            Surface(
                                Modifier.fillMaxWidth()
                                    .animateContentSize(tween(LocalMotion.current)),
                                RoundedCornerShape(28.dp),
                                color = colors.primaryContainer,
                            ) {
                                Column(
                                    Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    FlowRow(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Column(Modifier.padding(end = 12.dp)) {
                                            Text(
                                                FileRules.size(ui.cloud.stats.total_bytes),
                                                style = MaterialTheme.typography.headlineMedium,
                                                color = colors.onPrimaryContainer,
                                            )
                                            Text(
                                                "Cloud storage",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onPrimaryContainer,
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                "${ui.cloud.stats.total_files}",
                                                style = MaterialTheme.typography.headlineMedium,
                                                color = colors.onPrimaryContainer,
                                            )
                                            Text(
                                                "files",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.onPrimaryContainer,
                                            )
                                        }
                                    }
                                    if (ui.cloud.stats.categories.isNotEmpty())
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            items(
                                                ui.cloud.stats.categories.filter { it.files > 0 },
                                            ) { stats ->
                                                Surface(
                                                    shape = RoundedCornerShape(16.dp),
                                                    color = colors.surface.copy(alpha = .4f),
                                                    contentColor = colors.onPrimaryContainer,
                                                ) {
                                                    Column(
                                                        Modifier.padding(
                                                            horizontal = 12.dp,
                                                            vertical = 10.dp,
                                                        ),
                                                        verticalArrangement =
                                                            Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        Text(
                                                            stats.category.replaceFirstChar {
                                                                it.uppercase()
                                                            },
                                                            style =
                                                                MaterialTheme.typography
                                                                    .labelMedium,
                                                        )
                                                        Text(
                                                            FileRules.size(stats.bytes),
                                                            style =
                                                                MaterialTheme.typography.bodySmall,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                }
                            }
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                maxItemsInEachRow = if (LocalDensity.current.fontScale >= 1.3f) 1 else 2,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    {
                                        if (ui.authSignedIn) actions.chooseCloudFiles()
                                        else actions.openSettings()
                                    },
                                    Modifier.weight(1f).heightIn(min = 52.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Icon(QuantaIcons.Upload, null, Modifier.size(18.dp))
                                    Text("Upload files", Modifier.padding(start = 8.dp))
                                }
                                FilledTonalButton(
                                    {
                                        if (ui.authSignedIn) folderDialog = true
                                        else actions.openSettings()
                                    },
                                    Modifier.weight(1f).heightIn(min = 52.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Icon(QuantaIcons.Folder, null, Modifier.size(18.dp))
                                    Text("New folder", Modifier.padding(start = 8.dp))
                                }
                            }
                            if (ui.cloudFolderId != null)
                                TextButton({ actions.browseCloud(null, "My Cloud") }) {
                                    Icon(QuantaIcons.Back, null, Modifier.size(20.dp))
                                    Text("My Cloud", Modifier.padding(start = 8.dp))
                                }
                            FileSearchField(
                                search,
                                { search = it },
                                Modifier.testTag("library.search"),
                            )
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            FileFilterRow(listOf("All files") + labels.keys, category) {
                                category = it
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${visible.size} file${if (visible.size == 1) "" else "s"}",
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onSurfaceVariant,
                                )
                                Box {
                                    FilledTonalIconButton(
                                        { sortMenu = true },
                                        Modifier.testTag("cloud.sort"),
                                        shape = RoundedCornerShape(16.dp),
                                    ) {
                                        Icon(
                                            QuantaIcons.Sort,
                                            "Sort files: $sort",
                                            Modifier.size(21.dp),
                                        )
                                    }
                                    DropdownMenu(
                                        sortMenu,
                                        { sortMenu = false },
                                        shape = RoundedCornerShape(24.dp),
                                        containerColor = colors.surfaceContainerHigh,
                                    ) {
                                        listOf("Latest", "Oldest", "Biggest", "Smallest").forEach {
                                            order ->
                                            DropdownMenuItem(
                                                text = { Text(order) },
                                                onClick = {
                                                    sortMenu = false
                                                    actions.sortCloud(order.lowercase())
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        QuantaIcons.Sort,
                                                        null,
                                                        Modifier.size(20.dp),
                                                    )
                                                },
                                                trailingIcon = {
                                                    if (order == sort)
                                                        Icon(
                                                            QuantaIcons.Check,
                                                            "Selected",
                                                            Modifier.size(20.dp),
                                                        )
                                                },
                                                modifier =
                                                    Modifier.padding(horizontal = 8.dp)
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .background(
                                                            if (order == sort)
                                                                colors.secondaryContainer
                                                            else Color.Transparent,
                                                        ),
                                            )
                                        }
                                    }
                                }
                                FileViewMenu(view) { mode ->
                                    actions.preferences { it.copy(cloudView = mode) }
                                }
                            }
                        }
                    }
                    ui.cloudError?.let { error ->
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            NoticeCard(
                                error,
                                error = true,
                                action = { TextButton(actions.refreshCloud) { Text("Retry") } },
                            )
                        }
                    }
                    if (ui.cloudLoading && ui.cloud.files.isEmpty())
                        item(span = { GridItemSpan(maxLineSpan) }) { LoadingState("Loading files") }
                    if (search.isBlank() && category == "All files" && folders.isNotEmpty())
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Folders",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.onSurfaceVariant,
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(folders, key = { "folder-${it.id}" }) { folder ->
                                        Card(
                                            { actions.browseCloud(folder.id, folder.name) },
                                            modifier = Modifier.widthIn(max = 240.dp),
                                            shape = RoundedCornerShape(24.dp),
                                            colors =
                                                CardDefaults.cardColors(
                                                    containerColor = colors.secondaryContainer,
                                                ),
                                        ) {
                                            Row(
                                                Modifier.padding(
                                                    horizontal = 16.dp,
                                                    vertical = 14.dp,
                                                ),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Icon(
                                                    QuantaIcons.Folder,
                                                    null,
                                                    Modifier.size(23.dp),
                                                    tint = colors.onSecondaryContainer,
                                                )
                                                Text(
                                                    folder.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    if (visible.isEmpty() && !ui.cloudLoading)
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            EmptyState(
                                if (!ui.authSignedIn) "Sign in to Quanta Cloud"
                                else if (ui.cloud.stats.total_files == 0L) "No cloud files yet"
                                else "No matching files",
                                if (!ui.authSignedIn)
                                    "Sign in from Profile to save and restore your files."
                                else if (ui.cloud.stats.total_files == 0L)
                                    "Upload files to save them in Quanta Cloud."
                                else "Try another name or filter.",
                                QuantaIcons.Cloud,
                                action =
                                    if (!ui.authSignedIn) {
                                        {
                                            TextButton(actions.openSettings) {
                                                Text("Open profile")
                                            }
                                        }
                                    } else null,
                            )
                        }
                    items(visible, key = { it.id }) { file ->
                        Card(
                            { selected = file },
                            Modifier.fillMaxWidth().animateItem().testTag("cloud.file.${file.id}"),
                            shape = RoundedCornerShape(24.dp),
                            colors =
                                CardDefaults.cardColors(
                                    containerColor = colors.surfaceContainerLow,
                                ),
                        ) {
                            if (view == "grid")
                                Column {
                                    Box(
                                        Modifier.fillMaxWidth()
                                            .aspectRatio(1.75f)
                                            .background(colors.surfaceContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (file.category == "images")
                                            MediaPreview(
                                                file.name,
                                                file.mime,
                                                file.size,
                                                file.share.token,
                                                sourceUri =
                                                    repository.localSource(
                                                        file.share.token,
                                                        file.id,
                                                    ),
                                                cloudFileId =
                                                    if (file.download_url != null) file.id
                                                    else null,
                                                thumbnail = true,
                                            )
                                        else FileBadge(file.name, file.mime)
                                    }
                                    Column(
                                        Modifier.fillMaxWidth().padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            file.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            minLines = 2,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            FileRules.size(file.size),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                }
                            else
                                Row(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        Modifier.size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colors.surfaceContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (file.category == "images")
                                            MediaPreview(
                                                file.name,
                                                file.mime,
                                                file.size,
                                                file.share.token,
                                                sourceUri =
                                                    repository.localSource(
                                                        file.share.token,
                                                        file.id,
                                                    ),
                                                cloudFileId =
                                                    if (file.download_url != null) file.id
                                                    else null,
                                                thumbnail = true,
                                            )
                                        else FileBadge(file.name, file.mime, Modifier.size(44.dp))
                                    }
                                    Column(
                                        Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            file.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = if (view == "details") 2 else 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "${FileRules.size(file.size)} · ${FileRules.kind(file.name, file.mime)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                        if (view == "details")
                                            Text(
                                                "Added ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(file.created_at))}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onSurfaceVariant,
                                            )
                                    }
                                    Icon(
                                        QuantaIcons.Chevron,
                                        null,
                                        Modifier.size(17.dp),
                                        tint = colors.onSurfaceVariant,
                                    )
                                }
                        }
                    }
                }
            }
    }
    if (folderDialog)
        AlertDialog(
            onDismissRequest = { folderDialog = false },
            icon = { Icon(QuantaIcons.Folder, null) },
            title = { Text("New folder") },
            text = {
                OutlinedTextField(
                    folderName,
                    { folderName = it.take(120) },
                    label = { Text("Folder name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    {
                        actions.createFolder(folderName)
                        folderDialog = false
                        folderName = ""
                    },
                    enabled = folderName.isNotBlank(),
                ) {
                    Text("Create")
                }
            },
            dismissButton = { TextButton({ folderDialog = false }) { Text("Cancel") } },
        )
    selected?.let { CloudDetailsSheet(it, { selected = null }, actions, ui.cloud.folders) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CloudDetailsSheet(
    file: CloudFile,
    dismiss: () -> Unit,
    actions: AppActions,
    folders: List<CloudFolder>,
) {
    val repository = (LocalContext.current.applicationContext as QuantaApplication).graph.repository
    var rename by remember { mutableStateOf(false) }
    var name by remember(file.id) { mutableStateOf(file.name) }
    var remove by remember { mutableStateOf(false) }
    var move by remember { mutableStateOf(false) }
    var preview by remember(file.id) { mutableStateOf(false) }
    val url = file.share.short_url ?: file.share.url
    ModalBottomSheet(
        dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .animateContentSize(tween(LocalMotion.current))
                .padding(start = 24.dp, end = 24.dp, bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(file.name, style = MaterialTheme.typography.headlineSmall)
            Text(
                "${FileRules.size(file.size)} · Quanta Cloud",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (preview) {
                MediaPreview(
                    file.name,
                    file.mime,
                    file.size,
                    file.share.token,
                    sourceUri = repository.localSource(file.share.token, file.id),
                    cloudFileId = if (file.download_url != null) file.id else null,
                )
                TextButton({ preview = false }) { Text("Close preview") }
            } else
                FilledTonalButton(
                    { preview = true },
                    Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    shape = RoundedCornerShape(28.dp),
                ) {
                    Icon(QuantaIcons.Play, null, Modifier.size(19.dp))
                    Text("Preview file", Modifier.padding(start = 9.dp))
                }
            Button(
                {
                    actions.download(
                        file.share.token,
                        SharedFile(
                            file.name,
                            file.size,
                            file.mime,
                            file.created_at,
                            file.share.download_url,
                            preview_url = file.share.preview_url,
                            cloud_file_id = if (file.download_url != null) file.id else null,
                        ),
                    )
                },
                Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = RoundedCornerShape(28.dp),
            ) {
                Icon(QuantaIcons.Download, null, Modifier.size(19.dp))
                Text("Download file", Modifier.padding(start = 9.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FileAction(
                    "Share link",
                    QuantaIcons.Share,
                    { actions.share(url) },
                    Modifier.weight(1f),
                )
                FileAction(
                    "Copy link",
                    QuantaIcons.Copy,
                    { actions.copy(url) },
                    Modifier.weight(1f),
                )
            }
            QrShareCard(url) { actions.saveQr(url) }
            Text(
                "Manage file",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FileAction("Rename", QuantaIcons.Edit, { rename = true }, Modifier.weight(1f))
                FileAction("Move", QuantaIcons.Folder, { move = true }, Modifier.weight(1f))
                FileAction(
                    "Remove",
                    QuantaIcons.Delete,
                    { remove = true },
                    Modifier.weight(1f),
                    destructive = true,
                )
            }
        }
    }
    if (rename)
        AlertDialog(
            { rename = false },
            icon = { Icon(QuantaIcons.Edit, null) },
            title = { Text("Rename file") },
            text = {
                OutlinedTextField(
                    name,
                    { name = it.take(255) },
                    label = { Text("File name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    {
                        actions.renameCloud(file.id, name)
                        rename = false
                        dismiss()
                    },
                    enabled = name.isNotBlank(),
                ) {
                    Text("Save")
                }
            },
            dismissButton = { TextButton({ rename = false }) { Text("Cancel") } },
        )
    if (remove)
        AlertDialog(
            { remove = false },
            icon = { Icon(QuantaIcons.Delete, null) },
            title = { Text("Remove from your Cloud?") },
            text = {
                Text(
                    "This removes the file from your personal cloud library. Existing share links remain available.",
                )
            },
            confirmButton = {
                TextButton({
                    actions.removeCloud(file.id)
                    remove = false
                    dismiss()
                }) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton({ remove = false }) { Text("Keep") } },
        )
    if (move)
        AlertDialog(
            { move = false },
            icon = { Icon(QuantaIcons.Folder, null) },
            title = { Text("Move to folder") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    TextButton({
                        actions.moveCloud(file.id, null)
                        move = false
                        dismiss()
                    }) {
                        Icon(QuantaIcons.Cloud, null, Modifier.size(18.dp))
                        Text("My Cloud", Modifier.padding(start = 8.dp))
                    }
                    folders.forEach { folder ->
                        TextButton({
                            actions.moveCloud(file.id, folder.id)
                            move = false
                            dismiss()
                        }) {
                            Icon(QuantaIcons.Folder, null, Modifier.size(18.dp))
                            Text(folder.name, Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton({ move = false }) { Text("Cancel") } },
        )
}
