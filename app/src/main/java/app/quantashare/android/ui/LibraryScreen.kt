package app.quantashare.android.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.util.BrandedQr
import app.quantashare.android.util.FileRules
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun fileGridCells(view: String): GridCells =
    if (view == "grid") GridCells.Adaptive(132.dp * LocalDensity.current.fontScale.coerceAtLeast(1f))
    else GridCells.Fixed(1)

@Composable
fun LibraryScreen(
    records: List<TransferRecord>,
    details: (String) -> Unit,
    favorite: (String) -> Unit,
    choose: () -> Unit,
    view: String = "grid",
    initialSearch: String? = null,
    changeView: (String) -> Unit = {},
) {
    var search by rememberSaveable(initialSearch) { mutableStateOf(initialSearch.orEmpty()) }
    var filter by rememberSaveable { mutableStateOf("All files") }
    val complete = records.filter { it.status == TransferStatus.COMPLETE }
    val visible = complete.filter { record ->
        record.name.contains(search.trim(), ignoreCase = true) &&
            when (filter) {
                "Favorites" -> record.favorite
                "Images" -> FileRules.kind(record.name, record.mime) == "Image"
                "Videos" -> FileRules.kind(record.name, record.mime) == "Video"
                "Documents" -> FileRules.kind(record.name, record.mime) == "Document"
                else -> true
            }
    }
    val colors = MaterialTheme.colorScheme
    LazyVerticalGrid(
        fileGridCells(view),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "This device", style = MaterialTheme.typography.headlineLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${complete.size} saved file${if (complete.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(5.dp))
                FileSearchField(search, { search = it }, Modifier.testTag("library.search"))
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                FileFilterRow(
                    listOf("All files", "Favorites", "Images", "Videos", "Documents"),
                    filter,
                ) {
                    filter = it
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${visible.size} file${if (visible.size == 1) "" else "s"}",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                    FileViewMenu(view, changeView)
                }
            }
        }
        if (visible.isEmpty())
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    if (complete.isEmpty()) "No saved files" else "No matching files",
                    if (complete.isEmpty()) "Completed transfers will appear here."
                    else "Try another name or choose a different filter.",
                    QuantaIcons.Library,
                    action =
                        if (complete.isEmpty()) {
                            { TextButton(choose) { Text("Choose files") } }
                        } else null,
                )
            }
        items(visible, key = { it.id }) { record ->
            Card(
                onClick = { details(record.id) },
                Modifier.fillMaxWidth().animateItem().testTag("library.file.${record.id}"),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
            ) {
                if (view == "grid")
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            FileBadge(record.name, record.mime)
                            IconToggleButton(
                                record.favorite,
                                { favorite(record.id) },
                                Modifier.size(48.dp),
                            ) {
                                Icon(
                                    QuantaIcons.Star,
                                    if (record.favorite) "Unfavorite ${record.name}"
                                    else "Favorite ${record.name}",
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                        Text(
                            record.name,
                            style = MaterialTheme.typography.titleSmall,
                            minLines = 2,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${FileRules.size(record.size)} · ${FileRules.kind(record.name, record.mime)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                if (record.kind == TransferKind.UPLOAD) QuantaIcons.Link
                                else QuantaIcons.Check,
                                null,
                                Modifier.size(13.dp),
                                tint = colors.primary,
                            )
                            Text(
                                if (record.kind == TransferKind.UPLOAD) "Ready to share"
                                else "Saved to device",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primary,
                            )
                        }
                    }
                else
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FileBadge(record.name, record.mime, Modifier.size(44.dp))
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                record.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = if (view == "details") 2 else 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${FileRules.size(record.size)} · ${FileRules.kind(record.name, record.mime)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                            if (view == "details")
                                Text(
                                    "${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(record.createdAt))} · ${if (record.kind == TransferKind.UPLOAD) "Ready to share" else "Saved to device"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                )
                        }
                        IconToggleButton(record.favorite, { favorite(record.id) }) {
                            Icon(
                                QuantaIcons.Star,
                                if (record.favorite) "Unfavorite ${record.name}"
                                else "Favorite ${record.name}",
                                Modifier.size(19.dp),
                            )
                        }
                    }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileDetailsSheet(
    record: TransferRecord,
    dismiss: () -> Unit,
    actions: AppActions,
    remove: (String) -> Unit,
) {
    var preview by remember(record.id) { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .animateContentSize(tween(LocalMotion.current))
                .padding(start = 24.dp, end = 24.dp, bottom = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                onClick = { preview = !preview },
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
            ) {
                FileBadge(record.name, record.mime, large = true)
            }
            Text(
                record.name,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.testTag("details.name"),
            )
            Text(
                "${FileRules.size(record.size)} · ${FileRules.kind(record.name, record.mime)} · ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(record.createdAt))}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(
                { preview = !preview },
                Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = RoundedCornerShape(28.dp),
            ) {
                Icon(
                    if (preview) QuantaIcons.Close else QuantaIcons.Play,
                    null,
                    Modifier.size(19.dp),
                )
                Text(
                    if (preview) "Close preview" else "Preview file",
                    Modifier.padding(start = 9.dp),
                )
            }
            if (preview)
                MediaPreview(
                    record.name,
                    record.mime,
                    record.size,
                    record.shareToken,
                    if (record.kind == TransferKind.DOWNLOAD) record.destinationUri
                    else record.localUri,
                )
            val shareUrl =
                if (record.batchId != null && record.collectionUrl == null) null
                else if (record.collectionUrl != null)
                    record.collectionShortUrl ?: record.collectionUrl
                else record.shortUrl ?: record.shareUrl
            if (record.batchId != null && record.collectionUrl == null)
                NoticeCard(
                    "Your file is uploaded. The collection link appears when every file is ready.",
                    action = { TextButton(actions.refreshCloud) { Text("Refresh") } },
                )
            shareUrl?.let { url ->
                if (record.collectionUrl != null) Eyebrow("Collection link", QuantaIcons.Grid)
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        Modifier.padding(start = 15.dp, end = 3.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            QuantaIcons.Link,
                            null,
                            Modifier.size(19.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            url,
                            Modifier.weight(1f).padding(horizontal = 10.dp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        IconButton({ actions.copy(url) }) {
                            Icon(QuantaIcons.Copy, "Copy private share link")
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                if (record.collectionUrl != null)
                    TextButton({
                        dismiss()
                        actions.openReceive(url)
                    }) {
                        Text("View collection")
                    }
                Text(
                    "Anyone with this link or QR code can download the file. Keep the link private.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                if (record.kind == TransferKind.UPLOAD)
                    OutlinedButton(
                        {
                            dismiss()
                            actions.openReceive(record.shareUrl ?: url)
                        },
                        Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    ) {
                        Icon(QuantaIcons.Download, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(9.dp))
                        Text("Download a copy")
                    }
            }
            if (record.kind == TransferKind.DOWNLOAD && record.destinationUri != null)
                Button({ actions.openFile(record) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Icon(QuantaIcons.External, null, Modifier.size(18.dp))
                    Spacer(Modifier.size(9.dp))
                    Text("Open saved file")
                }
            record.sha256?.let { sha ->
                Surface(
                    Modifier.fillMaxWidth(),
                    RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(
                        Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Eyebrow("SHA-256 verified", QuantaIcons.Shield)
                        Text(
                            sha,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FileAction(
                    if (record.favorite) "Unfavorite" else "Favorite",
                    QuantaIcons.Star,
                    { actions.favorite(record.id) },
                    Modifier.weight(1f),
                )
                FileAction(
                    "Remove from library",
                    QuantaIcons.Delete,
                    {
                        dismiss()
                        remove(record.id)
                    },
                    Modifier.weight(1f),
                    destructive = true,
                )
            }
        }
    }
}

@Composable
fun QrShareCard(url: String, save: () -> Unit) {
    var open by remember(url) { mutableStateOf(false) }
    OutlinedButton(
        onClick = { open = true },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("qr.toggle"),
    ) {
        Icon(QuantaIcons.QrCode, null, Modifier.size(21.dp))
        Spacer(Modifier.size(9.dp))
        Text("Show QR code")
    }
    if (open) {
        val seed = LocalCompanionSeed.current
        var bitmap by remember(url, seed) { mutableStateOf<Bitmap?>(null) }
        var failed by remember(url, seed) { mutableStateOf(false) }
        LaunchedEffect(url, seed) {
            bitmap = withContext(Dispatchers.Default) {
                runCatching { BrandedQr.create(url, seed = seed) }.getOrNull()
            }
            failed = bitmap == null
        }
        Dialog(onDismissRequest = { open = false }) {
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Scan to open", style = MaterialTheme.typography.titleLarge,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    val image = bitmap
                    when {
                        failed -> NoticeCard("The QR code could not be created. Share the link instead.", error = true)
                        image == null -> LoadingState("Creating QR code")
                        else -> {
                            Image(
                                image.asImageBitmap(),
                                "QR code for this private file link",
                                Modifier.fillMaxWidth().aspectRatio(image.width.toFloat() / image.height)
                                    .clip(RoundedCornerShape(20.dp)).testTag("qr.image"),
                            )
                            FilledTonalButton(
                                save,
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("qr.save"),
                            ) {
                                Icon(QuantaIcons.Download, null, Modifier.size(18.dp))
                                Spacer(Modifier.size(9.dp))
                                Text("Save QR image")
                            }
                        }
                    }
                    TextButton({ open = false }, Modifier.testTag("qr.close")) { Text("Done") }
                }
            }
        }
    }
}
