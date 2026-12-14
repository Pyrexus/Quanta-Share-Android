package app.quantashare.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.LazyRow
import app.quantashare.android.data.AppState
import app.quantashare.android.data.TransferKind
import app.quantashare.android.data.TransferRecord
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.network.CloudFile
import app.quantashare.android.util.FileRules

private enum class SearchScope(val title: String) {
    ALL("All"), CLOUD("Cloud"), SHARED("Shared"), DEVICE("This device"),
}

private data class SearchItem(
    val id: String,
    val title: String,
    val detail: String,
    val size: Long,
    val remote: Boolean,
    val device: Boolean,
)

@Composable
internal fun SearchScreen(
    state: AppState,
    ui: TransientState,
    initialQuery: String = "",
    initialDevice: Boolean = false,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    openCloud: (String) -> Unit,
    openRecord: (String, Boolean) -> Unit,
) {
    val query = initialQuery
    var scopeName by rememberSaveable { mutableStateOf(if (initialDevice) SearchScope.DEVICE.name else SearchScope.ALL.name) }
    val scope = SearchScope.entries.firstOrNull { it.name == scopeName } ?: SearchScope.ALL
    val cleanQuery = query.trim()
    val matches = if (cleanQuery.isBlank()) emptyList() else {
        val cloud = if (scope == SearchScope.ALL || scope == SearchScope.CLOUD) {
            ui.cloud.files.asSequence()
                .filter { it.name.contains(cleanQuery, ignoreCase = true) }
                .map { it.searchItem() }
        } else emptySequence()
        val records = state.records.asSequence()
            .filter { it.status == TransferStatus.COMPLETE }
            .filter { record ->
                val isShared = record.kind == TransferKind.UPLOAD &&
                    (record.shareUrl != null || record.collectionUrl != null)
                val isDevice = record.destinationUri != null || record.localUri != null
                when (scope) {
                    SearchScope.CLOUD -> false
                    SearchScope.SHARED -> isShared
                    SearchScope.DEVICE -> isDevice
                    SearchScope.ALL -> isShared || isDevice
                }
            }
            .filter { it.name.contains(cleanQuery, ignoreCase = true) }
            .map { record ->
                val isDevice = record.destinationUri != null || record.localUri != null
                record.searchItem(isDevice && (scope == SearchScope.DEVICE || scope == SearchScope.ALL))
            }
        (cloud + records).take(100).toList()
    }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconButton(onBack, Modifier.testTag("search.back")) {
                Icon(QuantaIcons.Back, "Back")
            }
            Text("Search files", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
        }
        TextField(
            value = query,
            onValueChange = { onQueryChange(it.take(220)) },
            modifier = Modifier.fillMaxWidth().testTag("search.input"),
            singleLine = true,
            placeholder = { Text("Search by file name") },
            leadingIcon = { Icon(QuantaIcons.Search, null) },
            trailingIcon = if (query.isNotEmpty()) {
                { IconButton({ onQueryChange("") }) { Icon(QuantaIcons.Close, "Clear search") } }
            } else null,
            shape = MaterialTheme.shapes.large,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {}),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = colors.surfaceContainerHigh,
                unfocusedContainerColor = colors.surfaceContainerLow,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
            items(SearchScope.entries.toList()) { option ->
                FilterChip(
                    selected = scope == option,
                    onClick = { scopeName = option.name },
                    label = { Text(option.title) },
                    modifier = Modifier.testTag("search.scope." + option.name.lowercase()),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = colors.surfaceContainerLow,
                        selectedContainerColor = colors.primaryContainer,
                        selectedLabelColor = colors.onPrimaryContainer,
                    ),
                    border = null,
                    leadingIcon = if (scope == option) {
                        { Icon(QuantaIcons.Check, null, Modifier.size(16.dp)) }
                    } else null,
                )
            }
        }
        if (scope == SearchScope.CLOUD && !ui.authSignedIn) {
            EmptyState(
                "Connect Quanta Cloud",
                "Sign in from Profile to search files saved in your Cloud.",
                QuantaIcons.Cloud,
            )
        } else if (cleanQuery.isBlank()) {
            EmptyState(
                "Find your files",
                "Search cloud uploads, share links and files tracked on this device.",
                QuantaIcons.Search,
            )
        } else if ((scope == SearchScope.ALL || scope == SearchScope.CLOUD) && ui.cloudLoading && ui.cloud.files.isEmpty()) {
            LoadingState("Searching Quanta Cloud")
        } else if (matches.isEmpty()) {
            EmptyState("No files found", "Try another file name or search category.", QuantaIcons.Search)
        } else {
            Text(
                matches.size.toString() + (if (matches.size == 100) "+" else "") +
                    " result" + (if (matches.size == 1) "" else "s") + " · " +
                    FileRules.size(matches.sumOf { it.size.coerceAtLeast(0) }),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            LazyColumn(
                Modifier.weight(1f).testTag("search.results"),
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                items(matches, key = { if (it.remote) "cloud:" + it.id else "record:" + it.id }) { item ->
                    Card(
                        onClick = {
                            if (item.remote) openCloud(item.id)
                            else openRecord(item.id, item.device)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("search.result." + item.id),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(13.dp),
                        ) {
                            FileBadge(item.title, "application/octet-stream", Modifier.size(44.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(item.detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                            Text(FileRules.size(item.size), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (scope == SearchScope.DEVICE || scope == SearchScope.ALL) {
            Text(
                "This device search includes files saved through Quanta Share. Other Android folders remain private until you choose them.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

private fun CloudFile.searchItem() = SearchItem(
    id = id,
    title = name,
    detail = "Quanta Cloud · " + FileRules.kind(name, mime),
    size = size,
    remote = true,
    device = false,
)

private fun TransferRecord.searchItem(device: Boolean) = SearchItem(
    id = id,
    title = name,
    detail = when {
        device -> "On this device"
        kind == TransferKind.UPLOAD -> "Shared link"
        else -> "Saved from a shared link"
    },
    size = size,
    remote = false,
    device = device,
)
