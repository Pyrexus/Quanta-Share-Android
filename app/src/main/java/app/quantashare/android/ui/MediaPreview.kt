@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package app.quantashare.android.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.widget.ImageView
import android.widget.VideoView
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.quantashare.android.QuantaApplication
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.util.FileRules
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
private fun Modifier.previewHeight(maxHeight: Dp): Modifier {
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    return height((windowHeight * .45f).coerceIn(120.dp, maxHeight))
}

/** Native, inline previews use only the trusted Quanta origin or a user-selected content URI. */
@Composable
fun MediaPreview(
    name: String,
    mime: String,
    size: Long,
    token: String? = null,
    sourceUri: String? = null,
    thumbnail: Boolean = false,
    cloudFileId: String? = null,
) {
    if (LocalInspectionMode.current) {
        FileBadge(name, mime, large = !thumbnail)
        return
    }
    val context = LocalContext.current
    val graph = (context.applicationContext as QuantaApplication).graph
    val privateAccess by
        produceState<Pair<Boolean, app.quantashare.android.network.CloudAccess?>>(
            false to null,
            cloudFileId,
        ) {
            val access =
                if (cloudFileId != null)
                    withContext(Dispatchers.IO) {
                        runCatching {
                            graph.accounts.ensureCloudIdentity(graph.repository, graph.api)
                        }
                            .getOrNull()
                            ?.let {
                                app.quantashare.android.network.CloudAccess(cloudFileId, it.token)
                            }
                    }
                else null
            value = true to access
        }
    val cloudAccess = privateAccess.second
    var localFailed by remember(token, sourceUri) { mutableStateOf(false) }
    val source by
        produceState<Pair<Boolean, String?>>(false to null, token, sourceUri, localFailed) {
            val candidate =
                if (localFailed) null
                else sourceUri ?: token?.let { graph.repository.localSource(it) }
            value =
                true to
                    withContext(Dispatchers.IO) {
                        candidate?.takeIf { uri ->
                            Uri.parse(uri).scheme == "content" &&
                                runCatching {
                                        context.contentResolver
                                            .openAssetFileDescriptor(Uri.parse(uri), "r")
                                            ?.use { descriptor ->
                                                require(
                                                    descriptor.length < 0 ||
                                                        descriptor.length == size,
                                                )
                                                descriptor.createInputStream().use {
                                                    it.read()
                                                    true
                                                }
                                            } == true
                                    }
                                    .getOrDefault(false)
                        }
                    }
        }
    if (!source.first || source.second == null && cloudFileId != null && cloudAccess == null) {
        Box(
            Modifier.fillMaxWidth()
                .then(if (thumbnail) Modifier.fillMaxSize() else Modifier.height(120.dp))
                .clip(MaterialTheme.shapes.extraLarge),
            contentAlignment = Alignment.Center,
        ) {
            if (!source.first || !privateAccess.first) QuantaLoadingIndicator(Modifier.size(40.dp))
            else FileBadge(name, mime, large = true)
        }
        if (!thumbnail && privateAccess.first && cloudFileId != null && cloudAccess == null)
            Text(
                "Reconnect your account to preview this Cloud file.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
    } else
        MediaPreviewContent(name, mime, size, token, source.second, thumbnail, cloudAccess) {
            if (source.second != null && token != null) localFailed = true
        }
}

@Composable
private fun MediaPreviewContent(
    name: String,
    mime: String,
    size: Long,
    token: String?,
    sourceUri: String?,
    thumbnail: Boolean,
    cloud: app.quantashare.android.network.CloudAccess?,
    localFailure: () -> Unit,
) {
    val context = LocalContext.current
    val api = (context.applicationContext as QuantaApplication).graph.api
    val headers =
        if (sourceUri == null && cloud != null)
            mapOf("Authorization" to "Bearer ${cloud.profileToken}")
        else emptyMap()
    val source =
        sourceUri
            ?: cloud?.let { api.cloudPreviewUrl(it.fileId) }
            ?: token?.let { api.urls.previewUrl(it).toString() }
            ?: run {
                FileBadge(name, mime, large = true)
                return
            }
    val kind = FileRules.kind(name, mime)
    when {
        kind == "Image" &&
            !thumbnail &&
            Build.VERSION.SDK_INT >= 28 &&
            (mime == "image/gif" || name.endsWith(".gif", true)) ->
            AnimatedImagePreview(source, sourceUri, token, cloud)
        kind == "Image" -> {
            var failed by remember(source) { mutableStateOf(false) }
            val bitmap by
                produceState<Bitmap?>(null, source) {
                    value =
                        withContext(Dispatchers.IO) {
                            runCatching {
                                if (sourceUri != null) {
                                    val local = runCatching {
                                        if (thumbnail && Build.VERSION.SDK_INT >= 29)
                                            context.contentResolver.loadThumbnail(
                                                Uri.parse(sourceUri),
                                                android.util.Size(512, 512),
                                                null,
                                            )
                                        else {
                                            val bounds =
                                                BitmapFactory.Options().apply {
                                                    inJustDecodeBounds = true
                                                }
                                            context.contentResolver
                                                .openInputStream(Uri.parse(sourceUri))
                                                ?.use {
                                                    BitmapFactory.decodeStream(it, null, bounds)
                                                }
                                            val options =
                                                BitmapFactory.Options().apply {
                                                    inSampleSize =
                                                        (maxOf(bounds.outWidth, bounds.outHeight) /
                                                                if (thumbnail) 512 else 2048)
                                                            .coerceAtLeast(1)
                                                }
                                            context.contentResolver
                                                .openInputStream(Uri.parse(sourceUri))
                                                ?.use {
                                                    BitmapFactory.decodeStream(it, null, options)
                                                } ?: error("Unavailable")
                                        }
                                    }
                                        .getOrNull()
                                    if (local != null) return@runCatching local
                                    if (token == null) error("Unavailable")
                                }
                                val bytes =
                                    api.previewBytes(
                                        checkNotNull(token),
                                        if (thumbnail) 10 * 1024 * 1024 else 32 * 1024 * 1024,
                                        cloud,
                                    )
                                try {
                                    val bounds =
                                        BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                                    val edge = if (thumbnail) 512 else 2048
                                    val options =
                                        BitmapFactory.Options().apply {
                                            inSampleSize =
                                                (maxOf(bounds.outWidth, bounds.outHeight) / edge)
                                                    .coerceAtLeast(1)
                                        }
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                                        ?: error("Unavailable")
                                } finally {
                                    bytes.fill(0)
                                }
                            }
                                .getOrElse {
                                    failed = true
                                    null
                                }
                        }
                }
            var zoom by remember(source) { mutableFloatStateOf(1f) }
            var pan by remember(source) { mutableStateOf(Offset.Zero) }
            val transform = rememberTransformableState { factor, movement, _ ->
                zoom = (zoom * factor).coerceIn(1f, 5f)
                pan = if (zoom <= 1f) Offset.Zero else pan + movement
            }
            Box(
                Modifier.fillMaxWidth()
                    .then(if (thumbnail) Modifier.fillMaxSize() else Modifier.previewHeight(300.dp))
                    .clip(
                        if (thumbnail) RoundedCornerShape(0.dp)
                        else MaterialTheme.shapes.extraLarge,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                bitmap?.let {
                    Image(
                        it.asImageBitmap(),
                        "Preview of $name",
                        Modifier.fillMaxSize()
                            .then(if (thumbnail) Modifier else Modifier.transformable(transform))
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = pan.x
                                translationY = pan.y
                            },
                        contentScale = if (thumbnail) ContentScale.Crop else ContentScale.Fit,
                    )
                }
                    ?: if (failed) {
                        FileBadge(name, mime, large = true)
                    } else {
                        QuantaLoadingIndicator(Modifier.size(40.dp))
                    }
            }
            if (!thumbnail && bitmap != null)
                Text(
                    "Pinch to zoom",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            if (!thumbnail && failed)
                Text(
                    "Download this image to open the full preview.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
        }
        kind == "Video" && !thumbnail -> {
            val player = remember(source) { VideoView(context) }
            var ready by remember(source) { mutableStateOf(false) }
            var playing by remember(source) { mutableStateOf(false) }
            var seeking by remember(source) { mutableStateOf(false) }
            var position by remember(source) { mutableIntStateOf(0) }
            var duration by remember(source) { mutableIntStateOf(0) }
            var failed by remember(source) { mutableStateOf(false) }
            DisposableEffect(player) {
                player.setOnPreparedListener {
                    duration = it.duration.coerceAtLeast(0)
                    ready = true
                }
                player.setOnCompletionListener {
                    playing = false
                    position = duration
                }
                player.setOnErrorListener { _, _, _ ->
                    failed = true
                    ready = false
                    playing = false
                    localFailure()
                    true
                }
                player.setVideoURI(Uri.parse(source), headers)
                onDispose {
                    player.setOnPreparedListener(null)
                    player.setOnCompletionListener(null)
                    player.setOnErrorListener(null)
                    player.stopPlayback()
                }
            }
            // This effect is cancelled when playback pauses or the preview leaves composition.
            LaunchedEffect(player, playing) {
                while (playing) {
                    if (!seeking) position = runCatching { player.currentPosition }.getOrDefault(0)
                    delay(250)
                }
            }
            Surface(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column {
                    Box(
                        Modifier.fillMaxWidth().previewHeight(280.dp).background(Color.Black).semantics {
                            contentDescription = "Video preview of $name"
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        AndroidView({ player }, Modifier.fillMaxSize())
                        if (!ready && !failed) QuantaLoadingIndicator(Modifier.size(40.dp))
                        if (failed)
                            Text(
                                "Video unavailable",
                                Modifier.padding(20.dp),
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                    }
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Slider(
                            value = position.coerceIn(0, duration.coerceAtLeast(1)).toFloat(),
                            onValueChange = {
                                seeking = true
                                position = it.toInt()
                            },
                            onValueChangeFinished = {
                                if (ready) player.seekTo(position)
                                seeking = false
                            },
                            valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
                            enabled = ready && duration > 0 && !failed,
                            modifier =
                                Modifier.semantics {
                                    contentDescription = "Video playback position"
                                    stateDescription =
                                        "${mediaTime(position)} of ${mediaTime(duration)}"
                                },
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                mediaTime(position),
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            IconButton(
                                onClick = {
                                    if (failed) {
                                        failed = false
                                        ready = false
                                        position = 0
                                        player.setVideoURI(Uri.parse(source), headers)
                                    } else if (playing) {
                                        player.pause()
                                        playing = false
                                    } else {
                                        if (duration > 0 && position >= duration) {
                                            position = 0
                                            player.seekTo(0)
                                        }
                                        player.start()
                                        playing = true
                                    }
                                },
                                modifier = Modifier.size(56.dp),
                                enabled = ready || failed,
                            ) {
                                Icon(
                                    if (failed) QuantaIcons.Refresh
                                    else if (playing) QuantaIcons.Pause else QuantaIcons.Play,
                                    if (failed) "Retry video"
                                    else if (playing) "Pause video" else "Play video",
                                    Modifier.size(28.dp),
                                )
                            }
                            Text(
                                mediaTime(duration),
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.labelMedium,
                                textAlign = TextAlign.End,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        kind == "Audio" && !thumbnail -> {
            val player = remember(source) { MediaPlayer() }
            var ready by remember(source) { mutableStateOf(false) }
            var playing by remember(source) { mutableStateOf(false) }
            var position by remember(source) { mutableIntStateOf(0) }
            var duration by remember(source) { mutableIntStateOf(0) }
            var failed by remember(source) { mutableStateOf(false) }
            DisposableEffect(player) {
                runCatching {
                    player.setDataSource(context, Uri.parse(source), headers)
                    player.setOnPreparedListener {
                        ready = true
                        duration = it.duration.coerceAtLeast(1)
                    }
                    player.setOnCompletionListener {
                        playing = false
                        position = 0
                    }
                    player.setOnErrorListener { _, _, _ ->
                        failed = true
                        localFailure()
                        true
                    }
                    player.prepareAsync()
                }
                    .onFailure {
                        failed = true
                        localFailure()
                    }
                onDispose { player.release() }
            }
            LaunchedEffect(playing) {
                while (playing) {
                    position = runCatching { player.currentPosition }.getOrDefault(0)
                    delay(400)
                }
            }
            Surface(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Column(
                    Modifier.fillMaxWidth()
                        .animateContentSize(tween(LocalMotion.current))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FileBadge(name, mime, large = true)
                    Slider(
                        position.toFloat(),
                        {
                            position = it.toInt()
                            if (ready) player.seekTo(position)
                        },
                        valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
                        enabled = ready,
                        modifier =
                            Modifier.semantics { contentDescription = "Audio playback position" },
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(mediaTime(position), style = MaterialTheme.typography.bodySmall)
                        Text(mediaTime(duration), style = MaterialTheme.typography.bodySmall)
                    }
                    Button(
                        {
                            if (playing) player.pause() else player.start()
                            playing = !playing
                        },
                        modifier = Modifier.heightIn(min = 56.dp),
                        enabled = ready,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        if (!ready && !failed) {
                            QuantaLoadingIndicator(
                                Modifier.size(24.dp),
                                color = LocalContentColor.current,
                            )
                        } else {
                            Icon(
                                if (playing) QuantaIcons.Pause else QuantaIcons.Play,
                                null,
                                Modifier.size(22.dp),
                            )
                        }
                        Text(
                            if (failed) "Audio unavailable"
                            else if (!ready) "Loading audio…"
                            else if (playing) "Pause" else "Play audio",
                            Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }
        (mime == "application/pdf" || name.endsWith(".pdf", true)) && !thumbnail ->
            PdfPreview(source, sourceUri, token, cloud)
        mime.startsWith("text/") && !thumbnail -> TextPreview(source, sourceUri, token, cloud)
        !thumbnail -> {
            Column(
                Modifier.fillMaxWidth()
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FileBadge(name, mime, large = true)
                Text(
                    name, style = MaterialTheme.typography.titleSmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${FileRules.kind(name, mime)} · ${FileRules.size(size)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Download to open in a compatible app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        else -> FileBadge(name, mime, large = true)
    }
}

@RequiresApi(28)
@Composable
private fun AnimatedImagePreview(
    source: String,
    sourceUri: String?,
    token: String?,
    cloud: app.quantashare.android.network.CloudAccess?,
) {
    val context = LocalContext.current
    val api = (context.applicationContext as QuantaApplication).graph.api
    var failed by remember(source) { mutableStateOf(false) }
    val drawable by
        produceState<Drawable?>(null, source) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes =
                            sourcePreviewBytes(context, sourceUri, token, 32 * 1024 * 1024, cloud)
                        ImageDecoder.decodeDrawable(
                            ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes)),
                        ) { decoder, info, _ ->
                            val largest = maxOf(info.size.width, info.size.height)
                            if (largest > 2048)
                                decoder.setTargetSize(
                                    (info.size.width.toLong() * 2048 / largest)
                                        .toInt()
                                        .coerceAtLeast(1),
                                    (info.size.height.toLong() * 2048 / largest)
                                        .toInt()
                                        .coerceAtLeast(1),
                                )
                        }
                    }
                        .getOrElse {
                            failed = true
                            null
                        }
                }
        }
    DisposableEffect(drawable) {
        (drawable as? AnimatedImageDrawable)?.start()
        onDispose { (drawable as? AnimatedImageDrawable)?.stop() }
    }
    Box(
        Modifier.fillMaxWidth()
            .previewHeight(300.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainer),
        contentAlignment = Alignment.Center,
    ) {
        drawable?.let { image ->
            AndroidView(
                { ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
                Modifier.fillMaxSize(),
                update = { it.setImageDrawable(image) },
            )
        }
            ?: if (failed)
                Text(
                    "Download this image to open it.",
                    Modifier.padding(20.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            else QuantaLoadingIndicator(Modifier.size(40.dp))
    }
}

@Composable
private fun TextPreview(
    source: String,
    sourceUri: String?,
    token: String?,
    cloud: app.quantashare.android.network.CloudAccess?,
) {
    val context = LocalContext.current
    val api = (context.applicationContext as QuantaApplication).graph.api
    val text by
        produceState<String?>(null, source) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = sourcePreviewBytes(context, sourceUri, token, 128 * 1024, cloud)
                        try {
                            bytes.toString(Charsets.UTF_8)
                        } finally {
                            bytes.fill(0)
                        }
                    }
                        .getOrElse { "Download this document to open the full preview." }
                }
        }
    Box(
        Modifier.fillMaxWidth()
            .previewHeight(280.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(18.dp),
    ) {
        text?.let {
            Text(
                it,
                Modifier.verticalScroll(rememberScrollState()),
                style = MaterialTheme.typography.bodySmall,
            )
        } ?: QuantaLoadingIndicator(Modifier.align(Alignment.Center).size(40.dp))
    }
}

private fun readPreview(input: java.io.InputStream, maximum: Int): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        require(output.size() + read <= maximum)
        output.write(buffer, 0, read)
    }
    return output.toByteArray()
}

private suspend fun sourcePreviewBytes(
    context: android.content.Context,
    sourceUri: String?,
    token: String?,
    maximum: Int,
    cloud: app.quantashare.android.network.CloudAccess?,
): ByteArray {
    if (sourceUri != null) {
        val local = runCatching {
            context.contentResolver.openInputStream(Uri.parse(sourceUri))?.use {
                readPreview(it, maximum)
            } ?: error("Unavailable")
        }
            .getOrNull()
        if (local != null) return local
    }
    return (context.applicationContext as QuantaApplication)
        .graph
        .api
        .previewBytes(checkNotNull(token), maximum, cloud)
}

@Composable
private fun PdfPreview(
    source: String,
    sourceUri: String?,
    token: String?,
    cloud: app.quantashare.android.network.CloudAccess?,
) {
    val context = LocalContext.current
    val api = (context.applicationContext as QuantaApplication).graph.api
    val temp = remember(source) { File.createTempFile("quanta-preview-", ".pdf", context.cacheDir) }
    var ready by remember(source) { mutableStateOf(false) }
    var error by remember(source) { mutableStateOf<String?>(null) }
    var page by remember(source) { mutableIntStateOf(0) }
    var pages by remember(source) { mutableIntStateOf(0) }
    var bitmap by remember(source) { mutableStateOf<Bitmap?>(null) }
    DisposableEffect(temp) { onDispose { temp.delete() } }
    LaunchedEffect(source) {
        withContext(Dispatchers.IO) {
            runCatching {
                val copiedLocal =
                    sourceUri != null &&
                        runCatching {
                                context.contentResolver
                                    .openInputStream(Uri.parse(sourceUri))
                                    ?.use { input ->
                                        temp.outputStream().use { output ->
                                            val buffer = ByteArray(64 * 1024)
                                            var bytes = 0L
                                            while (true) {
                                                val read = input.read(buffer)
                                                if (read < 0) break
                                                bytes += read
                                                require(bytes <= 512L * 1024 * 1024)
                                                output.write(buffer, 0, read)
                                            }
                                        }
                                    } ?: kotlin.error("Unavailable")
                                true
                            }
                            .getOrDefault(false)
                if (!copiedLocal) api.previewFile(checkNotNull(token), temp, cloud = cloud)
                ready = true
            }
                .onFailure { error = "This PDF could not be previewed. Download it to open." }
        }
    }
    LaunchedEffect(ready, page) {
        if (!ready) return@LaunchedEffect
        bitmap =
            withContext(Dispatchers.IO) {
                runCatching {
                    PdfRenderer(
                            ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY),
                        )
                        .use { renderer ->
                            pages = renderer.pageCount
                            renderer.openPage(page.coerceIn(0, (pages - 1).coerceAtLeast(0))).use {
                                pdf ->
                                val width = 1200
                                val height =
                                    (width.toDouble() * pdf.height / pdf.width.coerceAtLeast(1))
                                        .toInt()
                                        .coerceIn(1, 6000)
                                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                                    image ->
                                    image.eraseColor(android.graphics.Color.WHITE)
                                    pdf.render(
                                        image,
                                        null,
                                        null,
                                        PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                                    )
                                }
                            }
                        }
                }
                    .getOrElse {
                        error = "This PDF could not be previewed. Download it to open."
                        null
                    }
            }
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.fillMaxWidth()
                .previewHeight(380.dp)
                .clip(MaterialTheme.shapes.extraLarge)
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            bitmap?.let {
                Image(
                    it.asImageBitmap(),
                    "PDF page ${page + 1}",
                    Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
                ?: error?.let {
                    Text(it, Modifier.padding(24.dp), style = MaterialTheme.typography.bodySmall)
                }
                ?: QuantaLoadingIndicator(Modifier.size(40.dp))
        }
        if (pages > 0)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FilledTonalButton(
                    { page-- },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    enabled = page > 0,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text("Previous")
                }
                Text("${page + 1} / $pages", style = MaterialTheme.typography.labelMedium)
                FilledTonalButton(
                    { page++ },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    enabled = page + 1 < pages,
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text("Next")
                }
            }
    }
}

private fun mediaTime(millis: Int): String = "%d:%02d".format(millis / 60_000, (millis / 1000) % 60)
