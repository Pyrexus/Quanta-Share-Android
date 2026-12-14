package app.quantashare.android.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.quantashare.android.data.AppState
import app.quantashare.android.data.TransferStatus
import app.quantashare.android.network.CloudFile
import app.quantashare.android.util.FileRules
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SearchScreen(
    state: AppState,
    ui: TransientState,
    initialQuery: String,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    actions: AppActions,
    openRecord: (String) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val inspecting = LocalInspectionMode.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var source by rememberSaveable { mutableStateOf(SearchScope.ALL) }
    var filters by remember { mutableStateOf(SearchFilters()) }
    var filtering by remember { mutableStateOf(false) }
    var managing by remember { mutableStateOf(false) }
    var activeFolder by remember { mutableStateOf<SearchFolder?>(null) }
    var grantError by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var grantsChanged by remember { mutableIntStateOf(0) }
    var documents by remember(grantsChanged) { mutableStateOf(DocumentSearchResult()) }
    var reading by remember { mutableStateOf(false) }
    var selected by remember(ui.authSignedIn, state.cloudIdentity?.id) { mutableStateOf<CloudFile?>(null) }
    var remote by remember(ui.authSignedIn, state.cloudIdentity?.id) { mutableStateOf<CloudSearchResult?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var cloudFailed by remember { mutableStateOf(false) }
    val includeCloud = source == SearchScope.CLOUD || source == SearchScope.ALL
    val includeDevice = source == SearchScope.DEVICE || source == SearchScope.ALL
    val hasQuery = initialQuery.isNotBlank() || filters.count > 0 || source != SearchScope.ALL

    fun changeFolder(uri: Uri, add: Boolean) {
        scope.launch {
            try {
                context.contentResolver.searchFolderGrant(uri, add)
                grantError = null
                activeFolder = null
                if (add) source = SearchScope.ALL
                grantsChanged++
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                grantError = if (add) "Could not keep access to that folder. Choose a different location."
                    else "Could not remove access. Refresh and try again."
            }
        }
    }
    val picker = if (inspecting) null else {
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) changeFolder(uri, true)
        }
    }
    LaunchedEffect(grantsChanged, reload) {
        if (inspecting) return@LaunchedEffect
        reading = true
        try {
            documents = context.searchDocuments()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            documents = DocumentSearchResult(partial = true)
        } finally {
            reading = false
        }
    }
    // Fetch once, independently of the typed query, and after Cloud edits or an explicit retry.
    LaunchedEffect(ui.authSignedIn, state.cloudIdentity?.id, ui.cloudLoading, reload) {
        if (inspecting) return@LaunchedEffect
        val fetch = actions.searchCloud
        cloudFailed = false
        if (!ui.authSignedIn || fetch == null || ui.cloudLoading) return@LaunchedEffect
        syncing = true
        try {
            remote = fetch()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            cloudFailed = true
        } finally {
            syncing = false
        }
    }
    val cloud = remember(remote, ui.cloud, ui.authSignedIn) {
        when {
            !ui.authSignedIn -> CloudSearchResult(emptyList(), emptyList())
            else -> remote ?: CloudSearchResult(ui.cloud.files, ui.cloud.folders)
        }
    }
    // Ignore in-flight progress updates when the set of searchable transfers is unchanged.
    val completed = remember(state.records) { state.records.filter { it.status == TransferStatus.COMPLETE } }
    val records = remember(completed) { completed.mapNotNull { it.searchItem() } }
    val tracked = remember(completed) {
        completed.flatMap { listOfNotNull(it.localUri, it.destinationUri) }.toHashSet()
    }
    val profile = state.cloudIdentity?.name
    var matches by remember(ui.authSignedIn, state.cloudIdentity?.id, grantsChanged) {
        mutableStateOf(emptyList<SearchItem>())
    }
    var matching by remember { mutableStateOf(false) }
    LaunchedEffect(
        ui.authSignedIn, state.cloudIdentity?.id, grantsChanged, cloud, records, tracked, documents,
        profile, initialQuery, source, filters, activeFolder,
    ) {
        val current = source
        val options = filters
        val folder = activeFolder?.uri
        val files = documents.files
        fun findMatches(): List<SearchItem> {
            val rows = buildList<SearchItem> {
                if (includeCloud) addAll(cloud.items(profile))
                if (current != SearchScope.CLOUD) addAll(records)
                if (includeDevice) files.filterTo(this) {
                    folder != null || it.document !in tracked && it.id !in tracked
                }
            }
            return rows.matching(initialQuery, current, options, folder)
        }
        matching = true
        try {
            matches = when {
                !hasQuery -> emptyList()
                cloud.files.size + records.size + files.size < 200 -> findMatches()
                else -> withContext(Dispatchers.Default) { findMatches() }
            }
        } finally {
            matching = false
        }
    }
    val loading = matching || includeCloud && (syncing || ui.cloudLoading) || includeDevice && reading
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack, Modifier.testTag("search.back")) { Icon(QuantaIcons.Back, "Back") }
            Text(
                "Search files", Modifier.weight(1f),
                style =
                    if (LocalDensity.current.fontScale > 1.2f) MaterialTheme.typography.titleMedium
                    else MaterialTheme.typography.titleLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            IconButton({ focus.clearFocus(); managing = true }, Modifier.testTag("search.folders")) {
                Icon(QuantaIcons.Folder, "Search folders")
            }
            IconButton({ reload++; grantError = null }, Modifier.testTag("search.refresh")) {
                Icon(QuantaIcons.Refresh, "Refresh search")
            }
        }
        OutlinedTextField(
            value = initialQuery,
            onValueChange = { onQueryChange(it.take(220)) },
            modifier = Modifier.fillMaxWidth().testTag("search.input"),
            singleLine = true,
            placeholder = { Text("Search by file name", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(QuantaIcons.Search, null, tint = colors.primary) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (initialQuery.isNotEmpty()) IconButton({ onQueryChange("") }) {
                        Icon(QuantaIcons.Close, "Clear search")
                    }
                    IconButton({ focus.clearFocus(); filtering = true }, Modifier.testTag("search.filters")) {
                        Icon(QuantaIcons.Settings, "Filters", tint = colors.primary)
                    }
                }
            },
            shape = MaterialTheme.shapes.extraLarge,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(SearchScope.entries) { option ->
                QuantaFilterChip(
                    selected = source == option && activeFolder == null,
                    onClick = { source = option; activeFolder = null },
                    label = option.title,
                    modifier = Modifier.testTag("search.scope." + option.name.lowercase()),
                )
            }
            items(documents.folders, key = { it.uri }) { folder ->
                QuantaFilterChip(
                    selected = activeFolder == folder,
                    onClick = { source = SearchScope.DEVICE; activeFolder = folder },
                    label = folder.name,
                )
            }
        }
        if (filters.count != 0 || activeFolder != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOfNotNull(activeFolder?.name, filters.type.kind,
                        filters.date.takeIf { it != SearchDate.ANY }?.title,
                        filters.size.takeIf { it != SearchSize.ANY }?.title,
                        filters.owner.takeIf { it != SearchOwner.ANY }?.title,
                        filters.person.takeIf { it.isNotBlank() }).joinToString(" · "),
                    Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = colors.primary,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                TextButton({ filters = SearchFilters(); activeFolder = null; source = SearchScope.ALL }) { Text("Clear filters") }
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(
            Modifier.weight(1f).testTag("search.results"),
            contentPadding = PaddingValues(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val issue = when {
                grantError != null -> grantError
                includeCloud && (cloudFailed || cloud.partial) -> "Some Cloud folders could not be searched. Check your connection and refresh."
                includeDevice && documents.partial -> "Some files are unavailable. Refresh or reconnect the folder."
                else -> null
            }
            if (issue != null) item { Text(issue, color = colors.error, style = MaterialTheme.typography.bodySmall) }
            when {
                source == SearchScope.CLOUD && !ui.authSignedIn -> item {
                    EmptyState("Connect Quanta Cloud", "Sign in from Profile to search your Cloud.", QuantaIcons.Cloud)
                }
                !hasQuery -> item {
                    EmptyState(
                        "Find your files",
                        "Search Cloud folders, sent and received shares, and files you’ve allowed on this device. You can also filter without typing.",
                        QuantaIcons.Search,
                    ) {
                        FilledTonalButton({ managing = true }) { Text("Manage search folders") }
                    }
                }
                matches.isEmpty() && !loading -> item {
                    EmptyState("No files found", "Try another file name or adjust your filters.", QuantaIcons.Search)
                }
                else -> {
                    item {
                        Text(
                            if (loading && matches.isEmpty()) "Searching…" else matches.size.toString() + if (matches.size == 1) " result" else " results",
                            style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant,
                        )
                    }
                    items(matches, key = { it.key }) { item ->
                        SearchRow(item) {
                            focus.clearFocus()
                            when {
                                item.cloud != null -> selected = item.cloud
                                item.document != null -> actions.openSearchDocument(Uri.parse(item.document), item.mime)
                                else -> openRecord(item.id)
                            }
                        }
                    }
                }
            }
        }
    }
    if (filtering) SearchFilterSheet(filters, { filters = it; filtering = false }, { filtering = false })
    if (managing) SearchFolderSheet(
        documents.folders,
        choose = {
            managing = false
            try { picker?.launch(null) } catch (_: android.content.ActivityNotFoundException) {
                grantError = "Your device does not have a folder picker."
            }
        },
        select = { source = SearchScope.DEVICE; activeFolder = it; managing = false },
        forget = { changeFolder(Uri.parse(it.uri), false); managing = false },
        dismiss = { managing = false },
    )
    selected?.let { CloudDetailsSheet(it, { selected = null }, actions, cloud.folders) }
}

@Composable
private fun SearchRow(item: SearchItem, open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val date = remember(item.time) {
        if (item.time > 0) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(item.time)) else null
    }
    Card(
        onClick = open,
        modifier = Modifier.fillMaxWidth().testTag("search.result." + if (item.document != null) "document" else item.id),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FileBadge(item.name, item.mime, Modifier.size(42.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(item.source, item.person?.takeIf { it.isNotBlank() }, date).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            if (item.size >= 0) Text(FileRules.size(item.size), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
    }
}
