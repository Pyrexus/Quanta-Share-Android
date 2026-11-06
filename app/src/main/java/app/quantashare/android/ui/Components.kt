package app.quantashare.android.ui

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.util.FileRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable fun ProfileAvatar(name: String?, photoUrl: String?, modifier: Modifier = Modifier) {
    val bitmap by produceState<android.graphics.Bitmap?>(null, photoUrl) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val uri = java.net.URI(photoUrl ?: return@withContext null)
                require(uri.scheme == "https" && uri.host?.endsWith(".googleusercontent.com") == true && uri.userInfo == null)
                val connection = uri.toURL().openConnection() as javax.net.ssl.HttpsURLConnection
                connection.connectTimeout = 5000; connection.readTimeout = 5000; connection.instanceFollowRedirects = false
                try {
                    require(connection.responseCode == 200)
                    connection.inputStream.use { input ->
                        val bytes = java.io.ByteArrayOutputStream(); val buffer = ByteArray(8192)
                        while (true) { val read = input.read(buffer); if (read < 0) break; require(bytes.size() + read <= 1024 * 1024); bytes.write(buffer, 0, read) }
                        bytes.toByteArray().let { data ->
                            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            android.graphics.BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
                            val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = (maxOf(bounds.outWidth, bounds.outHeight) / 256).coerceAtLeast(1) }
                            android.graphics.BitmapFactory.decodeByteArray(data, 0, data.size, options)
                        }
                    }
                } finally { connection.disconnect() }
            }.getOrNull()
        }
    }
    Surface(modifier, shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
        Box(contentAlignment = Alignment.Center) {
            bitmap?.let { androidx.compose.foundation.Image(it.asImageBitmap(), "Profile photo", Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
                ?: name?.trim()?.firstOrNull()?.let { Text(it.uppercaseChar().toString(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer) }
                ?: Icon(QuantaIcons.Profile, "Open profile and settings", Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable fun FileAction(label: String, icon: ImageVector, click: () -> Unit, modifier: Modifier = Modifier, destructive: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = click, modifier = modifier.heightIn(min = 76.dp), shape = RoundedCornerShape(16.dp),
        color = if (destructive) colors.errorContainer else colors.surfaceContainer,
        contentColor = if (destructive) colors.onErrorContainer else colors.onSurface) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 13.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)) {
            Icon(icon, null, Modifier.size(21.dp), tint = if (destructive) colors.onErrorContainer else colors.primary)
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable fun FileViewMenu(view: String, change: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val icon = when (view) { "list" -> QuantaIcons.List; "details" -> QuantaIcons.Details; else -> QuantaIcons.Grid }
    Box {
        IconButton({ expanded = true }, Modifier.testTag("files.view")) { Icon(icon, "Change file view: $view", Modifier.size(21.dp)) }
        DropdownMenu(expanded, { expanded = false }) {
            listOf("grid" to QuantaIcons.Grid, "list" to QuantaIcons.List, "details" to QuantaIcons.Details).forEach { (mode, symbol) ->
                DropdownMenuItem(text = { Text(mode.replaceFirstChar { it.uppercase() }) }, onClick = { expanded = false; change(mode) },
                    leadingIcon = { Icon(symbol, null, Modifier.size(19.dp)) }, trailingIcon = { if (view == mode) Icon(QuantaIcons.Check, null, Modifier.size(18.dp)) }, modifier = Modifier.testTag("files.view.$mode"))
            }
        }
    }
}

@Composable fun FileBadge(name: String, mime: String, modifier: Modifier = Modifier, large: Boolean = false) {
    val kind = FileRules.kind(name, mime)
    val colors = MaterialTheme.colorScheme
    val icon = if (mime == "application/x-quanta-collection") QuantaIcons.Grid else when (kind) { "Image" -> QuantaIcons.Image; "Video" -> QuantaIcons.Video; "Audio" -> QuantaIcons.Audio; else -> QuantaIcons.File }
    val dark = app.quantashare.android.ui.theme.LocalOled.current
    val background = when (kind) { "Image" -> colors.primaryContainer; "Video" -> colors.tertiaryContainer; "Audio" -> if (dark) Color(0xFF36283C) else Color(0xFFF6E8F8); "Document" -> if (dark) Color(0xFF23363C) else Color(0xFFE0F3F6); else -> if (dark) Color(0xFF362F22) else Color(0xFFF9EED9) }
    val foreground = when (kind) { "Image" -> colors.onPrimaryContainer; "Video" -> colors.onTertiaryContainer; "Audio" -> if (dark) Color(0xFFE9B5EF) else Color(0xFF873D98); "Document" -> if (dark) Color(0xFF94DCE5) else Color(0xFF186F7C); else -> if (dark) Color(0xFFEAC991) else Color(0xFF8B6524) }
    Box(modifier.size(if (large) 72.dp else 48.dp).clip(RoundedCornerShape(if (large) 22.dp else 16.dp)).background(background), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(if (large) 32.dp else 23.dp), tint = foreground)
    }
}
@Composable fun Eyebrow(text: String, icon: ImageVector? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        if (icon != null) Icon(icon, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
}
@Composable fun SectionTitle(title: String, caption: String? = null, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (caption != null) Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        action?.invoke()
    }
}
@Composable fun EmptyState(title: String, description: String, icon: ImageVector, action: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) { Icon(icon, null, Modifier.padding(23.dp).size(34.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer) }
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        action?.invoke()
    }
}
@Composable fun NoticeCard(text: String, error: Boolean = false, action: (@Composable () -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(18.dp), color = if (error) colors.errorContainer else colors.secondaryContainer) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(if (error) QuantaIcons.Info else QuantaIcons.Shield, null, Modifier.size(22.dp), tint = if (error) colors.onErrorContainer else colors.onSecondaryContainer)
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = if (error) colors.onErrorContainer else colors.onSecondaryContainer)
            action?.invoke()
        }
    }
}
@Composable fun PaperArt(modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val container = MaterialTheme.colorScheme.primaryContainer
    val surface = MaterialTheme.colorScheme.surfaceContainerLowest
    val outline = MaterialTheme.colorScheme.outlineVariant
    val motion = LocalMotion.current
    val drift = if (motion > 0) {
        val animation = rememberInfiniteTransition(label = "Floating file")
        val value by animation.animateFloat(-5f, 5f, infiniteRepeatable(tween(3800, easing = LinearOutSlowInEasing), RepeatMode.Reverse), label = "File drift")
        value
    } else 0f
    Box(modifier.height(112.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(146.dp, 112.dp).graphicsLayer { translationY = drift; rotationZ = drift / 3 }) {
            drawCircle(container.copy(alpha = 0.8f), radius = size.height * .48f, center = Offset(size.width / 2, size.height / 2))
            drawRoundRect(primary.copy(alpha = .15f), Offset(size.width * .17f, size.height * .21f), Size(size.width * .47f, size.height * .67f), CornerRadius(14.dp.toPx()), style = Stroke(1.2.dp.toPx()))
            drawRoundRect(surface, Offset(size.width * .34f, size.height * .10f), Size(size.width * .43f, size.height * .72f), CornerRadius(13.dp.toPx()))
            drawRoundRect(outline, Offset(size.width * .34f, size.height * .10f), Size(size.width * .43f, size.height * .72f), CornerRadius(13.dp.toPx()), style = Stroke(1.dp.toPx()))
            drawLine(primary, Offset(size.width * .44f, size.height * .38f), Offset(size.width * .64f, size.height * .38f), 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(primary.copy(alpha = .3f), Offset(size.width * .44f, size.height * .50f), Offset(size.width * .67f, size.height * .50f), 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(primary.copy(alpha = .3f), Offset(size.width * .44f, size.height * .62f), Offset(size.width * .60f, size.height * .62f), 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawCircle(primary, 17.dp.toPx(), Offset(size.width * .76f, size.height * .75f))
            drawLine(container, Offset(size.width * .76f, size.height * .81f), Offset(size.width * .76f, size.height * .68f), 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(container, Offset(size.width * .71f, size.height * .74f), Offset(size.width * .76f, size.height * .68f), 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(container, Offset(size.width * .81f, size.height * .74f), Offset(size.width * .76f, size.height * .68f), 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}
