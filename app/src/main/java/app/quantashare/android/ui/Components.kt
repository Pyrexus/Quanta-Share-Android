package app.quantashare.android.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.quantashare.android.ui.theme.Glass
import app.quantashare.android.ui.theme.LocalAppearance
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.util.FileRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ProfileAvatar(name: String?, photoUrl: String?, modifier: Modifier = Modifier) {
    val bitmap by
        produceState<android.graphics.Bitmap?>(null, photoUrl) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val uri = java.net.URI(photoUrl ?: return@withContext null)
                        require(
                            uri.scheme == "https" &&
                                uri.host?.endsWith(".googleusercontent.com") == true &&
                                uri.userInfo == null,
                        )
                        val connection =
                            uri.toURL().openConnection() as javax.net.ssl.HttpsURLConnection
                        connection.connectTimeout = 5000
                        connection.readTimeout = 5000
                        connection.instanceFollowRedirects = false
                        try {
                            require(connection.responseCode == 200)
                            connection.inputStream.use { input ->
                                val bytes = java.io.ByteArrayOutputStream()
                                val buffer = ByteArray(8192)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    require(bytes.size() + read <= 1024 * 1024)
                                    bytes.write(buffer, 0, read)
                                }
                                bytes.toByteArray().let { data ->
                                    val bounds =
                                        android.graphics.BitmapFactory.Options().apply {
                                            inJustDecodeBounds = true
                                        }
                                    android.graphics.BitmapFactory.decodeByteArray(
                                        data,
                                        0,
                                        data.size,
                                        bounds,
                                    )
                                    val options =
                                        android.graphics.BitmapFactory.Options().apply {
                                            inSampleSize =
                                                (maxOf(bounds.outWidth, bounds.outHeight) / 256)
                                                    .coerceAtLeast(1)
                                        }
                                    android.graphics.BitmapFactory.decodeByteArray(
                                        data,
                                        0,
                                        data.size,
                                        options,
                                    )
                                }
                            }
                        } finally {
                            connection.disconnect()
                        }
                    }
                        .getOrNull()
                }
        }
    Surface(modifier, shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
        Box(contentAlignment = Alignment.Center) {
            bitmap?.let {
                androidx.compose.foundation.Image(
                    it.asImageBitmap(),
                    "Profile photo",
                    Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                )
            }
                ?: name?.trim()?.firstOrNull()?.let {
                    Text(
                        it.uppercaseChar().toString(),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                ?: Icon(
                    QuantaIcons.Profile,
                    "Open profile and settings",
                    Modifier.size(21.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
        }
    }
}

@Composable
fun FileAction(
    label: String,
    icon: ImageVector,
    click: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = click,
        modifier = modifier.heightIn(min = 84.dp),
        shape = RoundedCornerShape(24.dp),
        color = if (destructive) colors.errorContainer else colors.secondaryContainer,
        contentColor = if (destructive) colors.onErrorContainer else colors.onSecondaryContainer,
    ) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            Icon(icon, null, Modifier.size(24.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun FileViewMenu(view: String, change: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val icon =
        when (view) {
            "list" -> QuantaIcons.List
            "details" -> QuantaIcons.Details
            else -> QuantaIcons.Grid
        }
    Box {
        FilledTonalIconButton(
            { expanded = true },
            Modifier.testTag("files.view"),
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(icon, "Change file view: $view", Modifier.size(22.dp))
        }
        DropdownMenu(
            expanded,
            { expanded = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            listOf(
                    "grid" to QuantaIcons.Grid,
                    "list" to QuantaIcons.List,
                    "details" to QuantaIcons.Details,
                )
                .forEach { (mode, symbol) ->
                    DropdownMenuItem(
                        text = { Text(mode.replaceFirstChar { it.uppercase() }) },
                        onClick = {
                            expanded = false
                            change(mode)
                        },
                        leadingIcon = { Icon(symbol, null, Modifier.size(22.dp)) },
                        trailingIcon = {
                            if (view == mode)
                                Icon(QuantaIcons.Check, "Selected", Modifier.size(20.dp))
                        },
                        modifier =
                            Modifier.padding(horizontal = 8.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (view == mode) MaterialTheme.colorScheme.secondaryContainer
                                    else Color.Transparent,
                                )
                                .testTag("files.view.$mode"),
                    )
                }
        }
    }
}

@Composable
fun FileBadge(name: String, mime: String, modifier: Modifier = Modifier, large: Boolean = false) {
    val kind = FileRules.kind(name, mime)
    val colors = MaterialTheme.colorScheme
    val icon =
        if (mime == "application/x-quanta-collection") QuantaIcons.Grid
        else
            when (kind) {
                "Image" -> QuantaIcons.Image
                "Video" -> QuantaIcons.Video
                "Audio" -> QuantaIcons.Audio
                else -> QuantaIcons.File
            }
    val (background, foreground) =
        when (kind) {
            "Image" -> colors.primaryContainer to colors.onPrimaryContainer
            "Video",
            "Audio" -> colors.tertiaryContainer to colors.onTertiaryContainer
            else -> colors.secondaryContainer to colors.onSecondaryContainer
        }
    Surface(
        modifier.size(if (large) 80.dp else 52.dp),
        shape =
            RoundedCornerShape(
                topStart = if (large) 28.dp else 18.dp,
                topEnd = if (large) 28.dp else 18.dp,
                bottomEnd = if (large) 14.dp else 8.dp,
                bottomStart = if (large) 28.dp else 18.dp,
            ),
        color = background,
        contentColor = foreground,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(if (large) 36.dp else 25.dp))
        }
    }
}

@Composable
fun Eyebrow(text: String, icon: ImageVector? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null)
            Icon(icon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
fun SectionTitle(title: String, caption: String? = null, action: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (caption != null)
                Text(
                    caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
        }
        action?.invoke()
    }
}

@Composable
fun EmptyState(
    title: String,
    description: String,
    icon: ImageVector,
    action: (@Composable () -> Unit)? = null,
) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.padding(vertical = 28.dp, horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp, 16.dp, 28.dp, 28.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
            ) {
                Icon(
                    icon,
                    null,
                    Modifier.padding(22.dp).size(36.dp),
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            action?.invoke()
        }
    }
}

@Composable
fun NoticeCard(text: String, error: Boolean = false, action: (@Composable () -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth().animateContentSize(tween(LocalMotion.current)),
        RoundedCornerShape(24.dp),
        color = if (error) colors.errorContainer else colors.secondaryContainer,
        contentColor = if (error) colors.onErrorContainer else colors.onSecondaryContainer,
    ) {
        Row(
            Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(if (error) QuantaIcons.Info else QuantaIcons.Shield, null, Modifier.size(24.dp))
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            action?.invoke()
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RefreshableContent(
    refreshing: Boolean,
    refresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = refresh,
        modifier = modifier,
        state = state,
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = state,
                isRefreshing = refreshing,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        },
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun QuantaLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    if (LocalMotion.current == 0)
        LoadingIndicator(progress = { .5f }, modifier = modifier, color = color)
    else LoadingIndicator(modifier = modifier, color = color)
}

@Composable
fun LoadingState(label: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        QuantaLoadingIndicator(Modifier.size(48.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun FileSearchField(value: String, change: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    TextField(
        value,
        { change(it.take(220)) },
        modifier.fillMaxWidth(),
        placeholder = { Text("Search files") },
        singleLine = true,
        leadingIcon = { Icon(QuantaIcons.Search, null) },
        trailingIcon =
            if (value.isNotEmpty()) {
                { IconButton({ change("") }) { Icon(QuantaIcons.Close, "Clear search") } }
            } else null,
        shape = RoundedCornerShape(28.dp),
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = colors.surfaceContainerHigh,
                unfocusedContainerColor = colors.surfaceContainerLow,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
    )
}

@Composable
fun FileFilterRow(labels: List<String>, selected: String, select: (String) -> Unit) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
    ) {
        items(labels) { label ->
            FilterChip(
                selected == label,
                { select(label) },
                label = { Text(label) },
                shape = RoundedCornerShape(16.dp),
                leadingIcon =
                    if (selected == label) {
                        { Icon(QuantaIcons.Check, null, Modifier.size(18.dp)) }
                    } else null,
                colors =
                    FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                border = null,
            )
        }
    }
}

@Composable
fun UploadEmblem(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val glass = LocalAppearance.current.glass
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val unit = minOf(maxWidth / 1.8f, maxHeight)
        val tile = RoundedCornerShape(unit * .15f)
        val pocket = RoundedCornerShape(unit * .20f)
        listOf(QuantaIcons.Image, QuantaIcons.File).forEachIndexed { index, icon ->
            val left = index == 0
            val sign = if (left) -1f else 1f
            Box(
                Modifier.offset(unit * .44f * sign, unit * -.03f).rotate(sign * 16f)
                    .size(unit * .57f, unit * .69f)
                    .shadow(3.dp, tile)
                    .background(if (left) colors.primary else colors.tertiary, tile),
                contentAlignment = Alignment.TopCenter,
            ) {
                Icon(
                    icon, null, Modifier.padding(top = unit * .08f).size(unit * .30f),
                    tint = if (left) colors.onPrimary else colors.onTertiary,
                )
            }
        }
        val lens = if (glass == Glass.OFF) Modifier.background(colors.primaryContainer, pocket)
        else Modifier.background(
            Brush.linearGradient(
                listOf(
                    colors.surfaceContainerLowest.copy(alpha = .98f),
                    colors.primaryContainer.copy(alpha = if (glass == Glass.SOFT) .89f else .73f),
                ),
            ), pocket,
        ).border(1.dp, Color.White.copy(alpha = .68f), pocket)
        Box(
            Modifier.offset(y = unit * .14f).size(unit * .90f, unit * .65f).then(lens),
            contentAlignment = Alignment.Center,
        ) {
            Icon(QuantaIcons.Upload, null, Modifier.size(unit * .43f), tint = colors.onPrimaryContainer)
        }
    }
}
