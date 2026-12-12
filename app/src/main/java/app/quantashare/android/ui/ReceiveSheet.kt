@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package app.quantashare.android.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.quantashare.android.BuildConfig
import app.quantashare.android.data.Preferences
import app.quantashare.android.data.SelectedFile
import app.quantashare.android.network.SharedCollection
import app.quantashare.android.network.SharedFile
import app.quantashare.android.network.UrlPolicy
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.util.FileRules
import app.quantashare.android.util.QrImageReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiveSheet(state: ReceiveState, actions: AppActions) {
    var preview by remember(state.token) { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val urls = remember { UrlPolicy(BuildConfig.WEB_ORIGIN) }
    val pickQr =
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null)
                scope.launch {
                    scanning = true
                    scanError = null
                    try {
                        val link = QrImageReader.read(context.contentResolver, uri, urls)
                        actions.editReceive(link)
                        actions.inspectLink()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        scanError =
                            if (error is java.io.IOException) error.message
                            else "This image could not be read. Choose another QR image."
                    } finally {
                        scanning = false
                    }
                }
        }
    ModalBottomSheet(
        actions.dismissReceive,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .animateContentSize(tween(LocalMotion.current))
                .padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(17.dp),
        ) {
            ShareSheetHeader("Receive files", QuantaIcons.Download, actions.dismissReceive)
            Text(
                "Paste a link or choose a QR image to open a shared file.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextField(
                state.input,
                actions.editReceive,
                Modifier.fillMaxWidth().testTag("receive.input"),
                label = { Text("Quanta Share link") },
                keyboardOptions =
                    KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                leadingIcon = { Icon(QuantaIcons.Link, null) },
                trailingIcon = { IconButtonPaste(actions.pasteLink) },
                isError = state.error != null,
            )
            FilledTonalButton(
                {
                    scanError = null
                    try {
                        pickQr.launch("image/*")
                    } catch (_: Exception) {
                        scanError = "The gallery could not be opened. Try pasting the link instead."
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("receive.scanQr"),
                enabled = !scanning && !state.loading,
                shapes = ButtonDefaults.shapes(),
            ) {
                if (scanning)
                    QuantaLoadingIndicator(Modifier.size(24.dp), color = LocalContentColor.current)
                else Icon(QuantaIcons.Image, null, Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(if (scanning) "Reading QR image…" else "Choose QR from gallery")
            }
            scanError?.let { NoticeCard(it, error = true) }
            state.error?.let { NoticeCard(it, error = true) }
            if (state.file == null && state.collection == null)
                Button(
                    actions.inspectLink,
                    modifier =
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("receive.inspect"),
                    enabled = state.input.isNotBlank() && !state.loading && !scanning,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    if (state.loading) {
                        QuantaLoadingIndicator(
                            Modifier.size(24.dp),
                            color = LocalContentColor.current,
                        )
                        Spacer(Modifier.size(10.dp))
                    }
                    Text(if (state.loading) "Checking link…" else "Open link")
                }
            state.file?.let { file ->
                file.sender_name?.let {
                    Text(
                        "Shared by $it",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Surface(
                    Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        FileBadge(file.name, file.mime)
                        Column(Modifier.weight(1f)) {
                            Text(file.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${FileRules.size(file.size)} · ${FileRules.kind(file.name, file.mime)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (!file.one_time)
                    FilledTonalButton({ preview = !preview }, shapes = ButtonDefaults.shapes()) {
                        Icon(
                            if (preview) QuantaIcons.Close else QuantaIcons.Play,
                            null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            if (preview) "Close preview" else "Preview file",
                            Modifier.padding(start = 8.dp),
                        )
                    }
                AnimatedVisibility(
                    preview && !file.one_time,
                    enter =
                        fadeIn(tween(LocalMotion.current)) +
                            expandVertically(tween(LocalMotion.current)),
                    exit =
                        fadeOut(tween(LocalMotion.current)) +
                            shrinkVertically(tween(LocalMotion.current)),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        MediaPreview(file.name, file.mime, file.size, state.token)
                    }
                }
                if (file.one_time)
                    Text(
                        "One-time download. Preview is disabled; save the file to claim it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                file.expires_at?.let {
                    Text(
                        "Expires ${java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(it))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    { state.token?.let { actions.download(it, file) } },
                    modifier =
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("receive.download"),
                    enabled = !state.loading,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(QuantaIcons.Download, null, Modifier.size(19.dp))
                    Spacer(Modifier.size(10.dp))
                    Text("Save file")
                }
                Text(
                    "You choose the folder. We check the full file before saving it. Only open files from people you trust.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton({ actions.report(state.token) }, shapes = ButtonDefaults.shapes()) {
                    Text("Report this file")
                }
            }
            state.collection?.let { CollectionViewer(it, actions) }
        }
    }
}

@Composable
private fun IconButtonPaste(paste: () -> Unit) {
    FilledTonalIconButton(paste, shapes = IconButtonDefaults.shapes()) {
        Icon(QuantaIcons.Copy, "Paste a link from clipboard")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IncomingFilesSheet(
    files: List<SelectedFile>,
    confirm: () -> Unit,
    dismiss: () -> Unit,
    preferences: Preferences = Preferences(),
    actions: AppActions = AppActions(),
    submitting: Boolean = false,
) {
    var previewUri by remember(files) { mutableStateOf<String?>(null) }
    ModalBottomSheet(
        dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .animateContentSize(tween(LocalMotion.current))
                .padding(start = 24.dp, end = 24.dp, bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(17.dp),
        ) {
            ShareSheetHeader("Share files", QuantaIcons.Upload, dismiss)
            Text(
                "${files.size} file${if (files.size == 1) "" else "s"} selected. ${if (files.size > 1 && preferences.batchUpload) "One collection link." else "One share link per file."}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                files.forEachIndexed { index, file ->
                    Surface(
                        onClick = { previewUri = if (previewUri == file.uri) null else file.uri },
                        Modifier.fillMaxWidth(),
                        shape =
                            RoundedCornerShape(
                                topStart = if (index == 0) 24.dp else 4.dp,
                                topEnd = if (index == 0) 24.dp else 4.dp,
                                bottomStart = if (index == files.lastIndex) 24.dp else 4.dp,
                                bottomEnd = if (index == files.lastIndex) 24.dp else 4.dp,
                            ),
                        color =
                            if (previewUri == file.uri) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Row(
                            Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            FileBadge(file.name, file.mime)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    file.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                )
                                Text(
                                    "${FileRules.size(file.size)} · Tap to preview",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                if (previewUri == file.uri) QuantaIcons.Close else QuantaIcons.Play,
                                null,
                                Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    AnimatedVisibility(
                        previewUri == file.uri,
                        enter =
                            fadeIn(tween(LocalMotion.current)) +
                                expandVertically(tween(LocalMotion.current)),
                        exit =
                            fadeOut(tween(LocalMotion.current)) +
                                shrinkVertically(tween(LocalMotion.current)),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            MediaPreview(file.name, file.mime, file.size, sourceUri = file.uri)
                        }
                    }
                }
            }
            if (files.size > 1)
                UploadOption(
                    "Batch upload",
                    "One link with a swipeable gallery",
                    preferences.batchUpload,
                ) { value ->
                    actions.preferences { it.copy(batchUpload = value) }
                }
            UploadOption(
                "Save to Quanta Cloud",
                "Keep these files in your personal cloud",
                preferences.saveToCloud,
            ) { value ->
                actions.preferences { it.copy(saveToCloud = value) }
            }
            UploadOption(
                if (preferences.displayName.isNotBlank()) "Share as ${preferences.displayName}"
                else "Share with your name",
                if (preferences.displayName.isBlank()) "Set your name in Profile first"
                else "Turn off to share anonymously",
                preferences.shareWithName,
                preferences.displayName.isNotBlank(),
            ) { value ->
                actions.preferences { it.copy(shareWithName = value) }
            }
            Surface(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Link expiry", style = MaterialTheme.typography.titleSmall)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(
                                null to "Never",
                                3600L to "1 hour",
                                86400L to "1 day",
                                604800L to "7 days",
                                2592000L to "30 days",
                            )
                            .forEach { (seconds, label) ->
                                val selected = preferences.shareExpiresIn == seconds
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        actions.preferences { it.copy(shareExpiresIn = seconds) }
                                    },
                                    label = { Text(label) },
                                    enabled = !submitting,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    shape = MaterialTheme.shapes.large,
                                    border = null,
                                    colors =
                                        FilterChipDefaults.filterChipColors(
                                            containerColor =
                                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                            selectedContainerColor =
                                                MaterialTheme.colorScheme.primaryContainer,
                                        ),
                                    leadingIcon =
                                        if (selected) {
                                            { Icon(QuantaIcons.Check, null, Modifier.size(18.dp)) }
                                        } else null,
                                )
                            }
                    }
                    Text(
                        "Starts when the upload completes. Your Cloud copy is kept.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            UploadOption(
                "One-time download",
                "One recipient per file. Interrupted downloads can resume.",
                preferences.oneTimeShare,
                !submitting,
                tag = "incoming.oneTime",
            ) { value ->
                actions.preferences { it.copy(oneTimeShare = value) }
            }
            Button(
                confirm,
                modifier =
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("incoming.confirm"),
                enabled = !submitting,
                shapes = ButtonDefaults.shapes(),
            ) {
                if (submitting) {
                    QuantaLoadingIndicator(Modifier.size(24.dp), color = LocalContentColor.current)
                    Spacer(Modifier.size(10.dp))
                }
                Text(
                    if (submitting) "Starting upload…"
                    else "Share ${if (files.size == 1) "file" else "files"}",
                )
            }
            TextButton(
                dismiss,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text("Not now")
            }
        }
    }
}

@Composable
private fun UploadOption(
    title: String,
    detail: String,
    checked: Boolean,
    enabled: Boolean = true,
    tag: String = "",
    change: (Boolean) -> Unit,
) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            Modifier.fillMaxWidth()
                .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = change)
                .then(if (tag.isEmpty()) Modifier else Modifier.testTag(tag))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked,
                onCheckedChange = null,
                enabled = enabled,
                thumbContent =
                    if (checked) {
                        { Icon(QuantaIcons.Check, null, Modifier.size(16.dp)) }
                    } else null,
            )
        }
    }
}

@Composable
fun CollectionViewer(collection: SharedCollection, actions: AppActions) {
    val motion = LocalMotion.current
    val pager = rememberPagerState(pageCount = { collection.files.size })
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(collection.name, style = MaterialTheme.typography.headlineSmall)
        collection.sender_name?.let {
            Text(
                "Shared by $it",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        HorizontalPager(pager, Modifier.fillMaxWidth().height(530.dp), pageSpacing = 16.dp) { index
            ->
            val file = collection.files[index]
            Surface(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                    if (!file.share.one_time)
                        MediaPreview(file.name, file.mime, file.size, file.share.token)
                    else
                        Text(
                            "One-time download · preview unavailable",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    Text(
                        FileRules.size(file.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
                                    collection.sender_name,
                                    file.share.preview_url,
                                    file.share.expires_at,
                                    file.share.one_time,
                                ),
                            )
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Icon(QuantaIcons.Download, null, Modifier.padding(end = 8.dp).size(20.dp))
                        Text("Download this file")
                    }
                }
            }
        }
        if (collection.files.isNotEmpty())
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    {
                        scope.launch {
                            pager.animateScrollToPage(
                                pager.currentPage - 1,
                                animationSpec = tween(motion),
                            )
                        }
                    },
                    enabled = pager.currentPage > 0,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text("Previous")
                }
                Text(
                    "${pager.currentPage + 1} / ${collection.files.size}",
                    style = MaterialTheme.typography.labelLarge,
                )
                FilledTonalButton(
                    {
                        scope.launch {
                            pager.animateScrollToPage(
                                pager.currentPage + 1,
                                animationSpec = tween(motion),
                            )
                        }
                    },
                    enabled = pager.currentPage + 1 < collection.files.size,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text("Next")
                }
            }
    }
}

@Composable
private fun ShareSheetHeader(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    dismiss: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Icon(
                icon,
                null,
                Modifier.padding(14.dp).size(28.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
        FilledTonalIconButton(dismiss, shapes = IconButtonDefaults.shapes()) {
            Icon(QuantaIcons.Close, "Close", Modifier.size(22.dp))
        }
    }
}
