package app.quantashare.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.quantashare.android.ui.theme.LocalAurora

/** Text fields in the house style: glass fill, hairline edge, accent focus. */
@Composable fun auroraFieldColors(accent: Color = LocalAurora.current.iris): TextFieldColors {
    val a = LocalAurora.current
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = accent, unfocusedBorderColor = a.hairline.copy(alpha = if (a.dark) .16f else .14f),
        focusedContainerColor = a.glassStrong, unfocusedContainerColor = a.glass, disabledContainerColor = a.glass,
        cursorColor = accent, focusedLabelColor = accent, focusedLeadingIconColor = accent, unfocusedLeadingIconColor = a.inkMuted,
        focusedTrailingIconColor = a.ink, unfocusedTrailingIconColor = a.inkMuted, unfocusedPlaceholderColor = a.inkMuted, focusedPlaceholderColor = a.inkMuted,
        selectionColors = androidx.compose.foundation.text.selection.TextSelectionColors(handleColor = accent, backgroundColor = accent.copy(alpha = .3f)),
    )
}

/** Search input used by Cloud and This device. */
@Composable fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, accent: Color = LocalAurora.current.sky, tag: String = "library.search") {
    OutlinedTextField(value, onChange, modifier.fillMaxWidth().testTag(tag), placeholder = { Text("Find a file…") },
        leadingIcon = { Icon(QuantaIcons.Search, null, Modifier.size(20.dp)) }, singleLine = true, shape = RoundedCornerShape(20.dp), colors = auroraFieldColors(accent),
        trailingIcon = if (value.isNotEmpty()) { { IconButton({ onChange("") }) { Icon(QuantaIcons.Close, "Clear search", Modifier.size(18.dp)) } } } else null)
}

/** Bottom sheet with a gradient grab handle and a soft accent glow at its top edge. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun AuroraSheet(onDismiss: () -> Unit, accent: Color = LocalAurora.current.iris, spacing: Dp = 16.dp, horizontalAlignment: Alignment.Horizontal = Alignment.Start, content: @Composable ColumnScope.() -> Unit) {
    val a = LocalAurora.current
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp, scrimColor = Color.Black.copy(alpha = if (a.dark) .62f else .32f),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 6.dp).width(44.dp).height(5.dp).clip(PillShape).background(Brush.linearGradient(a.signatureColors))) }) {
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(140.dp).background(Brush.verticalGradient(listOf(accent.copy(alpha = if (a.dark) .14f else .08f), Color.Transparent))))
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(spacing), horizontalAlignment = horizontalAlignment, content = content)
        }
    }
}
