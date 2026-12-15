package app.quantashare.android.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.quantashare.android.ui.theme.LocalAppearance
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.ui.theme.LocalOled
import app.quantashare.android.ui.theme.Palette
import app.quantashare.android.util.FileRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
                ?: ProfileCompanion(Modifier.matchParentSize().padding(2.dp), animated = false)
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
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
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
        IconButton({ expanded = true }, Modifier.testTag("files.view")) {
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
                        modifier = Modifier.padding(horizontal = 8.dp).testTag("files.view.$mode"),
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
    val tint = when (kind) {
        "Image" -> colors.primary
        "Video", "Audio" -> colors.tertiary
        else -> colors.secondary
    }
    Box(modifier.size(if (large) 80.dp else 44.dp), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(if (large) 36.dp else 25.dp), tint = tint)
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
fun SectionTitle(title: String, caption: String? = null, action: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                title,
                Modifier.weight(1f),
                style = if (LocalDensity.current.fontScale > 1.2f) MaterialTheme.typography.titleMedium
                    else MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            action?.invoke()
        }
        if (caption != null)
            Text(
                caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
            Icon(icon, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.tertiary)
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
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
        placeholder = { Text("Search files", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
            QuantaFilterChip(selected == label, { select(label) }, label)
        }
    }
}

@Composable
internal fun QuantaFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = modifier.widthIn(max = 240.dp),
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        leadingIcon = if (selected) {
            { Icon(QuantaIcons.Check, null, Modifier.size(18.dp)) }
        } else null,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.Transparent,
            selectedContainerColor = Color.Transparent,
            disabledSelectedContainerColor = Color.Transparent,
            selectedLabelColor = colors.primary,
            selectedLeadingIconColor = colors.primary,
        ),
        border = BorderStroke(
            1.dp, if (selected) colors.primary else colors.outlineVariant,
        ),
    )
}

@Composable
fun UploadEmblem(modifier: Modifier = Modifier, animate: Boolean = false, pressed: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val gold = LocalAppearance.current.palette == Palette.GOLD
    val dark = LocalOled.current
    val move = animate && LocalMotion.current > 0
    val reveal = remember(move) { Animatable(if (move) 0f else 1f) }
    LaunchedEffect(move) {
        if (move) reveal.animateTo(1f, spring(dampingRatio = .64f, stiffness = 180f))
    }
    val squeeze by animateFloatAsState(
        if (pressed && move) 1f else 0f,
        animationSpec = spring(dampingRatio = .65f, stiffness = 540f),
        label = "File stack press",
    )
    BoxWithConstraints(
        modifier.drawBehind {
            if (gold) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFFFFC441).copy(alpha = if (dark) .32f else .48f), Color.Transparent),
                        center = center, radius = size.height * .84f,
                    ),
                    radius = size.height * .84f,
                )
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        val unit = minOf(maxWidth / 1.8f, maxHeight)
        val tile = RoundedCornerShape(unit * .15f)
        val pocket = RoundedCornerShape(unit * .20f)
        listOf(QuantaIcons.Image, QuantaIcons.File).forEachIndexed { index, icon ->
            val entrance = remember(move) { Animatable(if (move) 0f else 1f) }
            LaunchedEffect(move) {
                if (move) {
                    delay(60L + index * 90L)
                    entrance.animateTo(1f, spring(dampingRatio = .58f, stiffness = 210f))
                }
            }
            val left = index == 0
            val sign = if (left) -1f else 1f
            val paper = when {
                gold && left -> Color(0xFF211C11)
                gold -> Color(0xFFFFD263)
                left -> colors.primary
                else -> colors.tertiary
            }
            val ink = when {
                gold && left -> Color(0xFFFFD263)
                gold -> Color(0xFF211C11)
                left -> colors.onPrimary
                else -> colors.onTertiary
            }
            Box(
                Modifier.size(unit * .57f, unit * .69f)
                    .graphicsLayer {
                        val spread = entrance.value * (1f - .18f * squeeze)
                        translationX = unit.toPx() * .44f * sign * spread
                        translationY = unit.toPx() * (.14f - .19f * spread)
                        rotationZ = sign * (22f * spread - 6f)
                        scaleX = .78f + .22f * spread
                        scaleY = scaleX
                    }
                    .shadow(3.dp, tile)
                    .background(paper, tile)
                    .border(1.dp, ink.copy(alpha = .22f), tile),
                contentAlignment = Alignment.TopCenter,
            ) {
                Icon(icon, null, Modifier.padding(top = unit * .08f).size(unit * .30f), tint = ink)
            }
        }
        val front = if (gold) {
            Brush.linearGradient(listOf(Color(0xFFFFEDB0), Color(0xFFF9C759), Color(0xFFDA9B23)))
        } else {
            Brush.linearGradient(listOf(colors.primaryContainer, androidx.compose.ui.graphics.lerp(colors.primaryContainer, colors.primary, .13f)))
        }
        Box(
            Modifier.offset(y = unit * .14f).size(unit * .90f, unit * .65f)
                .graphicsLayer {
                    scaleX = .9f + .1f * reveal.value + .04f * squeeze
                    scaleY = .9f + .1f * reveal.value - .09f * squeeze
                    translationY = unit.toPx() * .04f * squeeze
                }
                .shadow(4.dp, pocket)
                .background(front, pocket)
                .border(1.dp, if (gold) Color(0xFFFEDE8A) else colors.outlineVariant, pocket),
            contentAlignment = Alignment.Center,
        ) {
            Icon(QuantaIcons.Upload, null, Modifier.size(unit * .43f),
                tint = if (gold) Color(0xFF211C11) else colors.onPrimaryContainer)
        }
    }
}
