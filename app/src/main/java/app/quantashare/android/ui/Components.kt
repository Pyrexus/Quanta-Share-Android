package app.quantashare.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.quantashare.android.ui.theme.LocalAurora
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
    val a = LocalAurora.current
    // A gradient ring frames the avatar so the profile reads as "you" anywhere it appears.
    Box(modifier.clip(CircleShape).background(Brush.linearGradient(a.signatureColors)).padding(2.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            bitmap?.let { androidx.compose.foundation.Image(it.asImageBitmap(), "Profile photo", Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
                ?: name?.trim()?.firstOrNull()?.let { Text(it.uppercaseChar().toString(), style = MaterialTheme.typography.titleSmall, color = a.ink) }
                ?: Icon(QuantaIcons.Profile, "Open profile and settings", Modifier.size(19.dp), tint = a.ink)
        }
    }
}

/** Square action tile used in sheets: icon in its accent wash, label beneath. */
@Composable fun FileAction(label: String, icon: ImageVector, click: () -> Unit, modifier: Modifier = Modifier, destructive: Boolean = false, accent: Color? = null) {
    val a = LocalAurora.current
    val tint = if (destructive) MaterialTheme.colorScheme.error else accent ?: a.iris
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.heightIn(min = 84.dp).pressSpring(source).clip(shape)
        .background(tint.copy(alpha = if (a.dark) .12f else .08f)).border(1.dp, tint.copy(alpha = .20f), shape)
        .clickable(source, ripple(color = tint), role = Role.Button, onClick = click)
        .padding(horizontal = 8.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
        Icon(icon, null, Modifier.size(22.dp), tint = tint)
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (destructive) tint else a.ink, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable fun FileViewMenu(view: String, change: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val icon = when (view) { "list" -> QuantaIcons.List; "details" -> QuantaIcons.Details; else -> QuantaIcons.Grid }
    val a = LocalAurora.current
    Box {
        IconButton({ expanded = true }, Modifier.testTag("files.view")) { Icon(icon, "Change file view: $view", Modifier.size(21.dp), tint = a.inkMuted) }
        DropdownMenu(expanded, { expanded = false }, shape = RoundedCornerShape(18.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
            listOf("grid" to QuantaIcons.Grid, "list" to QuantaIcons.List, "details" to QuantaIcons.Details).forEach { (mode, symbol) ->
                DropdownMenuItem(text = { Text(mode.replaceFirstChar { it.uppercase() }) }, onClick = { expanded = false; change(mode) },
                    leadingIcon = { Icon(symbol, null, Modifier.size(19.dp), tint = if (view == mode) a.iris else a.inkMuted) }, trailingIcon = { if (view == mode) Icon(QuantaIcons.Check, null, Modifier.size(18.dp), tint = a.iris) }, modifier = Modifier.testTag("files.view.$mode"))
            }
        }
    }
}

/** File-kind tile. Each kind owns a hue: images coral, video magenta, audio sky, docs mint, other amber. */
@Composable fun FileBadge(name: String, mime: String, modifier: Modifier = Modifier, large: Boolean = false) {
    val kind = FileRules.kind(name, mime)
    val collection = mime == "application/x-quanta-collection"
    val icon = if (collection) QuantaIcons.Grid else when (kind) { "Image" -> QuantaIcons.Image; "Video" -> QuantaIcons.Video; "Audio" -> QuantaIcons.Audio; else -> QuantaIcons.File }
    val accent = LocalAurora.current.kind(kind, collection)
    GlowIcon(icon, accent, modifier, size = if (large) 76.dp else 48.dp, iconSize = if (large) 32.dp else 22.dp, corner = if (large) 26.dp else 16.dp)
}

/** Section heading with an optional action on the right. */
@Composable fun SectionTitle(title: String, caption: String? = null, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (caption != null) Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        action?.invoke()
    }
}

@Composable fun EmptyState(title: String, description: String, icon: ImageVector, action: (@Composable () -> Unit)? = null) =
    AuroraEmpty(title, description, icon, action = action)

/** Inline notice. Info uses the sky accent, errors use the error hue; both stay readable on glass. */
@Composable fun NoticeCard(text: String, error: Boolean = false, action: (@Composable () -> Unit)? = null) {
    val a = LocalAurora.current
    val accent = if (error) MaterialTheme.colorScheme.error else a.sky
    GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), tint = accent, elevated = false) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlowIcon(if (error) QuantaIcons.Info else QuantaIcons.Shield, accent, size = 36.dp, iconSize = 18.dp, corner = 12.dp)
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = a.ink)
            action?.invoke()
        }
    }
}
