package app.quantashare.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchFilterSheet(value: SearchFilters, apply: (SearchFilters) -> Unit, dismiss: () -> Unit) {
    var draft by remember(value) { mutableStateOf(value) }
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Filters", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                TextButton({ draft = SearchFilters() }, Modifier.testTag("search.reset")) { Text("Reset") }
            }
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Options("File type", SearchType.entries, draft.type, { it.title }) { draft = draft.copy(type = it) }
                Options("Date", SearchDate.entries, draft.date, { it.title }) { draft = draft.copy(date = it) }
                Text(
                    "Uses the date added to Cloud, transferred, or last modified on this device.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Options("Size", SearchSize.entries, draft.size, { it.title }) { draft = draft.copy(size = it) }
                Options("Owner", SearchOwner.entries, draft.owner, { it.title }) { draft = draft.copy(owner = it) }
                OutlinedTextField(
                    draft.person, { draft = draft.copy(person = it.take(80)) },
                    Modifier.fillMaxWidth().testTag("search.person"), singleLine = true,
                    label = { Text("Owner or sender name") },
                    supportingText = { Text("Matches names when a profile or sender provides one.") },
                    shape = MaterialTheme.shapes.large,
                )
            }
            Button(
                { apply(draft) }, Modifier.fillMaxWidth().padding(vertical = 16.dp).testTag("search.apply"),
            ) { Text("Show results") }
        }
    }
}

@Composable
private fun <T> Options(title: String, values: List<T>, value: T, label: (T) -> String, choose: (T) -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            values.forEach { option ->
                QuantaFilterChip(
                    option == value, { choose(option) }, label(option),
                    modifier = Modifier.testTag("search.filter.$title.$option"),
                )
            }
        }
    }
}
