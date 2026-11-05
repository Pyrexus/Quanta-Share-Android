package app.quantashare.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import app.quantashare.android.data.SelectedFile
import app.quantashare.android.util.FileRules

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun ReceiveSheet(state: ReceiveState, actions: AppActions) {
    ModalBottomSheet(actions.dismissReceive, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(17.dp)) {
            Eyebrow("SOMEONE SENT YOU SOMETHING GOOD", QuantaIcons.Download)
            Text("Bring it here.", style = MaterialTheme.typography.headlineMedium)
            Text("Paste a Quanta Share link to check the file and save a verified copy.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(state.input, actions.editReceive, Modifier.fillMaxWidth().testTag("receive.input"), label = { Text("Quanta Share link") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false), singleLine = true, shape = RoundedCornerShape(18.dp),
                trailingIcon = { IconButtonPaste(actions.pasteLink) }, isError = state.error != null)
            state.error?.let { NoticeCard(it, error = true) }
            if (state.file == null) Button(actions.inspectLink, Modifier.fillMaxWidth().height(54.dp).testTag("receive.inspect"), enabled = state.input.isNotBlank() && !state.loading) {
                if (state.loading) { CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp); Spacer(Modifier.size(10.dp)) }
                Text(if (state.loading) "Checking link…" else "Open link")
            }
            state.file?.let { file ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    FileBadge(file.name, file.mime)
                    Column(Modifier.weight(1f)) {
                        Text(file.name, style = MaterialTheme.typography.titleMedium)
                        Text("${FileRules.size(file.size)} · ${FileRules.kind(file.name, file.mime)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Button({ state.token?.let { actions.download(it, file) } }, Modifier.fillMaxWidth().height(54.dp).testTag("receive.download"), enabled = !state.loading) {
                    Icon(QuantaIcons.Download, null, Modifier.size(19.dp)); Spacer(Modifier.size(10.dp)); Text("Save file")
                }
                Text("You choose the folder. We check the full file before saving it. Only open files from people you trust.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton({ actions.report(state.token) }) { Text("Report this file") }
            }
        }
    }
}
@Composable private fun IconButtonPaste(paste: () -> Unit) {
    androidx.compose.material3.IconButton(paste) { Icon(QuantaIcons.Copy, "Paste a link from clipboard") }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun IncomingFilesSheet(files: List<SelectedFile>, confirm: () -> Unit, dismiss: () -> Unit) {
    ModalBottomSheet(dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(17.dp)) {
            Eyebrow("FROM ANOTHER APP, WITH YOUR SAY-SO", QuantaIcons.Upload)
            Text("Ready to share?", style = MaterialTheme.typography.headlineMedium)
            Text("${files.size} file${if (files.size == 1) "" else "s"} selected. Each gets a private share link.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            files.take(8).forEach { file ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FileBadge(file.name, file.mime)
                    Column(Modifier.weight(1f)) { Text(file.name, style = MaterialTheme.typography.titleSmall, maxLines = 2); Text(FileRules.size(file.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            if (files.size > 8) Text("And ${files.size - 8} more", style = MaterialTheme.typography.bodySmall)
            Button(confirm, Modifier.fillMaxWidth().height(54.dp).testTag("incoming.confirm")) { Text("Share ${if (files.size == 1) "file" else "files"}") }
            TextButton(dismiss, Modifier.fillMaxWidth()) { Text("Not now") }
        }
    }
}
