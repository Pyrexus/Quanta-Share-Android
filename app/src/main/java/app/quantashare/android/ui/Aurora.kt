package app.quantashare.android.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.quantashare.android.ui.theme.LocalAurora
import app.quantashare.android.ui.theme.LocalMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/* ---------------------------------------------------------------------------------------------
 * Aurora Glass: Quanta Share's own component kit. Material 3 stays underneath only for the
 * pieces that carry real platform behaviour (text fields, sheets, dialogs, switches).
 * ------------------------------------------------------------------------------------------- */

/** Exponential ease-out: fast start, long soft landing. The house curve for entrances. */
val EaseOutExpo = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
val PillShape = RoundedCornerShape(percent = 50)

/** A tactile, interruptible squash while a finger is down. Disabled under reduced motion. */
@Composable fun Modifier.pressSpring(source: InteractionSource, enabled: Boolean = true, depth: Float = .965f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val active = pressed && enabled && LocalMotion.current > 0
    val scale by animateFloatAsState(if (active) depth else 1f, spring(dampingRatio = .55f, stiffness = 650f), label = "Press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** One-time staggered arrival for a screen's opening elements. Starts partly visible, never from nothing. */
@Composable fun Modifier.arrive(index: Int = 0): Modifier {
    val motion = LocalMotion.current
    if (motion == 0) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(index * 55L); progress.animateTo(1f, tween(560, easing = EaseOutExpo)) }
    return graphicsLayer {
        val p = progress.value
        alpha = .25f + .75f * p
        translationY = (1f - p) * 22.dp.toPx()
    }
}

/** Slow, living colour field behind the top of every screen. Drawn only; never recomposes per frame. */
@Composable fun AuroraBackdrop(modifier: Modifier = Modifier, intensity: Float = 1f) {
    val a = LocalAurora.current
    val motion = LocalMotion.current
    val drift = if (motion > 0) rememberInfiniteTransition(label = "Aurora").animateFloat(0f, 1f, infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "Aurora drift") else null
    Canvas(modifier) {
        val t = (drift?.value ?: .15f) * 2f * PI.toFloat()
        val w = size.width
        val alpha = (if (a.dark) .40f else .62f) * intensity
        fun glow(color: Color, x: Float, y: Float, radius: Float) {
            val center = Offset(x, y)
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), color.copy(alpha = alpha * .35f), Color.Transparent), center, radius), radius, center)
        }
        glow(a.glowA, w * (.16f + .07f * cos(t)), w * (.10f + .06f * sin(t)), w * .78f)
        glow(a.glowB, w * (.92f + .05f * sin(t)), w * (.02f + .05f * cos(t)), w * .62f)
        glow(a.glowC, w * (.58f + .10f * sin(t + 1.3f)), w * (.52f + .05f * cos(t + .6f)), w * .52f)
    }
}

/** The base container. Translucent over the aurora, lit from above by a hairline. */
@Composable fun GlassCard(
    modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(26.dp), fill: Color = LocalAurora.current.glass, tint: Color? = null,
    elevated: Boolean = true, content: @Composable ColumnScope.() -> Unit,
) {
    val a = LocalAurora.current
    val source = remember { MutableInteractionSource() }
    val surface = if (tint != null) Brush.linearGradient(listOf(tint.copy(alpha = if (a.dark) .22f else .16f), tint.copy(alpha = if (a.dark) .06f else .05f))) else null
    val edge = Brush.verticalGradient(listOf(if (tint != null) tint.copy(alpha = .38f) else a.hairlineBright.copy(alpha = if (a.dark) .16f else 1f), a.hairline))
    Column(modifier
        .then(if (onClick != null) Modifier.pressSpring(source, enabled) else Modifier)
        .then(if (elevated && !a.dark) Modifier.shadow(10.dp, shape, ambientColor = a.shadow.copy(alpha = .06f), spotColor = a.shadow.copy(alpha = .14f)) else Modifier)
        .clip(shape).background(fill).then(if (surface != null) Modifier.background(surface) else Modifier)
        .border(1.dp, edge, shape)
        .then(if (onClick != null) Modifier.clickable(source, ripple(color = tint ?: a.iris), enabled = enabled, role = Role.Button, onClick = onClick) else Modifier),
        content = content)
}

/** Primary action: the signature sweep, a coloured lift, and a spring under the finger. */
@Composable fun AuroraButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, trailing: ImageVector? = null,
    enabled: Boolean = true, loading: Boolean = false, height: Dp = 56.dp, colors: List<Color>? = null,
) {
    val a = LocalAurora.current
    val source = remember { MutableInteractionSource() }
    val sweep = colors ?: a.signatureColors
    val shape = RoundedCornerShape(20.dp)
    val fade by animateFloatAsState(if (enabled) 1f else .42f, tween(220), label = "Button enabled")
    Box(modifier.heightIn(min = height).pressSpring(source, enabled)
        .graphicsLayer { alpha = fade }
        .then(if (enabled) Modifier.shadow(if (a.dark) 18.dp else 12.dp, shape, ambientColor = sweep.first().copy(alpha = .35f), spotColor = sweep[sweep.size / 2].copy(alpha = .55f)) else Modifier)
        .clip(shape).background(Brush.linearGradient(sweep))
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = .18f), Color.Transparent)))
        .clickable(source, ripple(color = Color.White), enabled = enabled && !loading, role = Role.Button, onClick = onClick)
        .padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (trailing != null) Arrangement.Start else Arrangement.Center) {
            if (loading) { CircularProgressIndicator(Modifier.size(19.dp), color = Color.White, strokeWidth = 2.dp, trackColor = Color.White.copy(alpha = .25f)); Spacer(Modifier.width(11.dp)) }
            else if (icon != null) { Icon(icon, null, Modifier.size(20.dp), tint = Color.White); Spacer(Modifier.width(11.dp)) }
            Text(text, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = if (trailing != null) Modifier.weight(1f) else Modifier)
            if (trailing != null) Icon(trailing, null, Modifier.size(19.dp), tint = Color.White)
        }
    }
}

/** Secondary action: a tinted wash of one accent. */
@Composable fun SoftButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, accent: Color = LocalAurora.current.iris,
    enabled: Boolean = true, loading: Boolean = false, height: Dp = 52.dp,
) {
    val a = LocalAurora.current
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(18.dp)
    val content = if (enabled) accent else a.inkFaint
    Box(modifier.heightIn(min = height).pressSpring(source, enabled).clip(shape)
        .background(accent.copy(alpha = if (!enabled) .06f else if (a.dark) .16f else .10f))
        .border(1.dp, accent.copy(alpha = if (enabled) .28f else .12f), shape)
        .clickable(source, ripple(color = accent), enabled = enabled && !loading, role = Role.Button, onClick = onClick)
        .padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (loading) { CircularProgressIndicator(Modifier.size(17.dp), color = content, strokeWidth = 2.dp); Spacer(Modifier.width(9.dp)) }
            else if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = content); Spacer(Modifier.width(9.dp)) }
            Text(text, style = MaterialTheme.typography.titleSmall, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Tertiary action: text only, still a full 48dp target. */
@Composable fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = LocalAurora.current.iris, enabled: Boolean = true, icon: ImageVector? = null) {
    val source = remember { MutableInteractionSource() }
    val tint = if (enabled) color else LocalAurora.current.inkFaint
    Row(modifier.heightIn(min = 48.dp).pressSpring(source, enabled).clip(PillShape)
        .clickable(source, ripple(color = color), enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (icon != null) { Icon(icon, null, Modifier.size(17.dp), tint = tint); Spacer(Modifier.width(7.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
    }
}

/** Selectable pill. Selection fills with the chip's accent and lifts its label. */
@Composable fun AuroraChip(selected: Boolean, onClick: () -> Unit, label: String, modifier: Modifier = Modifier, accent: Color = LocalAurora.current.iris, icon: ImageVector? = null, enabled: Boolean = true) {
    val a = LocalAurora.current
    val motion = LocalMotion.current
    val source = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (selected) accent.copy(alpha = if (a.dark) .24f else .14f) else a.glass, tween(if (motion == 0) 0 else 240), label = "Chip fill")
    val edge by animateColorAsState(if (selected) accent.copy(alpha = .55f) else a.hairline, tween(if (motion == 0) 0 else 240), label = "Chip edge")
    val ink by animateColorAsState(if (!enabled) a.inkFaint else if (selected) (if (a.dark) Color.White else accent) else a.inkMuted, tween(if (motion == 0) 0 else 240), label = "Chip ink")
    Row(modifier.heightIn(min = 40.dp).pressSpring(source, enabled).clip(PillShape).background(fill).border(1.dp, edge, PillShape)
        .selectable(selected, interactionSource = source, indication = ripple(color = accent), enabled = enabled, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, Modifier.size(16.dp), tint = ink); Spacer(Modifier.width(7.dp)) }
        Text(label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1)
    }
}

/** Icon set in a soft wash of its accent. The app's recurring "object" mark. */
@Composable fun GlowIcon(icon: ImageVector, accent: Color, modifier: Modifier = Modifier, size: Dp = 46.dp, iconSize: Dp = 22.dp, corner: Dp = 15.dp) {
    val a = LocalAurora.current
    val shape = RoundedCornerShape(corner)
    Box(modifier.size(size).clip(shape)
        .background(Brush.linearGradient(listOf(accent.copy(alpha = if (a.dark) .32f else .20f), accent.copy(alpha = if (a.dark) .10f else .07f))))
        .border(1.dp, accent.copy(alpha = if (a.dark) .30f else .22f), shape), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(iconSize), tint = accent)
    }
}

/**
 * Liquid progress: the signature sweep fills the track and a soft sheen travels through it.
 * Pass null for indeterminate work; a bright segment then glides across the track.
 */
@Composable fun LiquidProgress(progress: Float?, modifier: Modifier = Modifier, height: Dp = 8.dp, colors: List<Color>? = null) {
    val a = LocalAurora.current
    val motion = LocalMotion.current
    val sweep = colors ?: a.signatureColors
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val travel = if (motion > 0) rememberInfiniteTransition(label = "Liquid").animateFloat(0f, 1f, infiniteRepeatable(tween(if (progress == null) 1300 else 1900, easing = LinearEasing)), label = "Sheen") else null
    Canvas(modifier.fillMaxWidth().height(height).semantics {
        progressBarRangeInfo = if (progress == null) ProgressBarRangeInfo.Indeterminate else ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f)
    }) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = radius)
        val t = travel?.value ?: .5f
        if (progress == null) {
            val segment = size.width * .38f
            val start = (t * (size.width + segment)) - segment
            drawRoundRect(Brush.horizontalGradient(listOf(sweep.first().copy(alpha = 0f)) + sweep + listOf(sweep.last().copy(alpha = 0f)), startX = start, endX = start + segment),
                topLeft = Offset(start.coerceAtLeast(0f), 0f), size = Size((start + segment).coerceAtMost(size.width) - start.coerceAtLeast(0f), size.height), cornerRadius = radius)
        } else {
            val fill = (size.width * progress.coerceIn(0f, 1f)).coerceAtLeast(if (progress > 0f) size.height else 0f)
            if (fill > 0f) {
                drawRoundRect(Brush.horizontalGradient(sweep, endX = size.width), size = Size(fill, size.height), cornerRadius = radius)
                val x = t * (fill + 120f) - 60f
                drawRoundRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .38f), Color.Transparent), startX = x - 60f, endX = x + 60f), size = Size(fill, size.height), cornerRadius = radius)
            }
        }
    }
}

data class AuroraTab(val label: String, val icon: ImageVector, val tag: String, val accent: Color)

/** Floating glass pill. A gradient indicator springs to the chosen tab. */
@Composable fun AuroraNavBar(tabs: List<AuroraTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val a = LocalAurora.current
    val motion = LocalMotion.current
    val shape = RoundedCornerShape(28.dp)
    BoxWithConstraints(modifier.fillMaxWidth().height(68.dp)
        .shadow(if (a.dark) 0.dp else 18.dp, shape, ambientColor = a.shadow.copy(alpha = .10f), spotColor = a.shadow.copy(alpha = .22f))
        .clip(shape).background(a.glassStrong).border(1.dp, Brush.verticalGradient(listOf(a.hairlineBright.copy(alpha = if (a.dark) .18f else 1f), a.hairline)), shape)
        .padding(6.dp)) {
        val width = maxWidth / tabs.size
        // Off-dock destinations (Profile) leave no tab selected: the indicator fades in place.
        var last by remember { mutableIntStateOf(selected.coerceAtLeast(0)) }
        if (selected in tabs.indices) last = selected
        val shown by animateFloatAsState(if (selected in tabs.indices) 1f else 0f, tween(if (motion == 0) 0 else 220), label = "Nav indicator visible")
        val offset by animateDpAsState(width * last, if (motion == 0) tween(0) else spring(dampingRatio = .74f, stiffness = 420f), label = "Nav indicator")
        Box(Modifier.offset(x = offset).width(width).fillMaxHeight().graphicsLayer { alpha = shown; scaleX = .85f + .15f * shown; scaleY = .85f + .15f * shown }
            .clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(a.signatureColors)))
        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { index, tab ->
                val active = index == selected
                val source = remember { MutableInteractionSource() }
                val ink by animateColorAsState(if (active) Color.White else a.inkMuted, tween(if (motion == 0) 0 else 220), label = "Nav ink")
                Column(Modifier.weight(1f).fillMaxHeight().pressSpring(source, depth = .92f).clip(RoundedCornerShape(22.dp))
                    .selectable(active, interactionSource = source, indication = ripple(color = tab.accent), role = Role.Tab, onClick = { onSelect(index) })
                    .testTag(tab.tag), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
                    Icon(tab.icon, null, Modifier.size(21.dp), tint = ink)
                    Text(tab.label, style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1)
                }
            }
        }
    }
}

/** Vertical rail for wide windows: same language, gradient pill fades in under the active item. */
@Composable fun AuroraNavRail(tabs: List<AuroraTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val a = LocalAurora.current
    val motion = LocalMotion.current
    Column(modifier.width(96.dp).fillMaxHeight().padding(vertical = 22.dp, horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        tabs.forEachIndexed { index, tab ->
            val active = index == selected
            val source = remember { MutableInteractionSource() }
            val glow by animateFloatAsState(if (active) 1f else 0f, tween(if (motion == 0) 0 else 260), label = "Rail glow")
            val ink by animateColorAsState(if (active) Color.White else a.inkMuted, tween(if (motion == 0) 0 else 220), label = "Rail ink")
            Column(Modifier.fillMaxWidth().heightIn(min = 64.dp).pressSpring(source, depth = .92f).clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(a.signatureColors.map { it.copy(alpha = glow) }))
                .selectable(active, interactionSource = source, indication = ripple(color = tab.accent), role = Role.Tab, onClick = { onSelect(index) })
                .testTag(tab.tag).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(tab.icon, null, Modifier.size(22.dp), tint = ink)
                Text(tab.label, style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1)
            }
        }
    }
}

/** Screen title block. The heading carries the screen; no label sits above it. */
@Composable fun ScreenHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing?.invoke()
    }
}

/** Switch tuned to the palette: iris track when on, glass when off. Keeps Material's accessibility. */
@Composable fun auroraSwitchColors(accent: Color = LocalAurora.current.iris): SwitchColors {
    val a = LocalAurora.current
    return SwitchDefaults.colors(
        checkedThumbColor = Color.White, checkedTrackColor = accent, checkedBorderColor = accent,
        uncheckedThumbColor = a.inkMuted, uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh, uncheckedBorderColor = a.hairline,
        disabledCheckedTrackColor = accent.copy(alpha = .3f), disabledUncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainer,
    )
}

/**
 * The hero's one authored moment: a file "quantum" held in orbit. Rings turn, three particles
 * circle at their own speed, and the core breathes. Static under reduced motion.
 */
@Composable fun TransferOrb(modifier: Modifier = Modifier, icon: ImageVector = QuantaIcons.Upload) {
    val a = LocalAurora.current
    val motion = LocalMotion.current
    val transition = if (motion > 0) rememberInfiniteTransition(label = "Orb") else null
    val spin = transition?.animateFloat(0f, 360f, infiniteRepeatable(tween(18000, easing = LinearEasing)), label = "Orb spin")
    val breathe = transition?.animateFloat(.94f, 1.04f, infiniteRepeatable(tween(2600, easing = EaseOutExpo), RepeatMode.Reverse), label = "Orb breathe")
    Box(modifier.size(168.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = size.minDimension / 2
            val angle = spin?.value ?: 30f
            drawCircle(Brush.radialGradient(listOf(a.iris.copy(alpha = if (a.dark) .45f else .30f), a.magenta.copy(alpha = .10f), Color.Transparent), c, r), r, c)
            rotate(angle, c) { drawCircle(Brush.sweepGradient(listOf(a.iris, a.magenta, a.coral, a.iris.copy(alpha = 0f), a.iris), c), r * .86f, c, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round)) }
            rotate(-angle * 1.6f, c) { drawCircle(Brush.sweepGradient(listOf(a.coral.copy(alpha = 0f), a.coral, a.magenta, a.coral.copy(alpha = 0f)), c), r * .66f, c, style = Stroke(1.2.dp.toPx())) }
            listOf(Triple(.86f, 1f, a.coral), Triple(.66f, -1.6f, a.mint), Triple(.86f, 1f, a.sky)).forEachIndexed { i, (ring, speed, color) ->
                val theta = Math.toRadians((angle * speed + i * 130.0)).toFloat()
                val p = Offset(c.x + cos(theta) * r * ring, c.y + sin(theta) * r * ring)
                drawCircle(color.copy(alpha = .35f), 7.dp.toPx(), p)
                drawCircle(color, 3.4.dp.toPx(), p)
            }
        }
        val scale = breathe?.value ?: 1f
        Box(Modifier.size(78.dp).graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(22.dp, CircleShape, ambientColor = a.magenta.copy(alpha = .5f), spotColor = a.iris.copy(alpha = .7f))
            .clip(CircleShape).background(Brush.linearGradient(a.signatureColors))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = .28f), Color.Transparent))), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(32.dp), tint = Color.White)
        }
    }
}

/** A small round status mark for a state, coloured by meaning. */
@Composable fun StatusDot(color: Color, modifier: Modifier = Modifier, pulse: Boolean = false) {
    val motion = LocalMotion.current
    val halo = if (pulse && motion > 0) rememberInfiniteTransition(label = "Dot").animateFloat(.2f, .6f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "Dot halo") else null
    Canvas(modifier.size(10.dp)) {
        drawCircle(color.copy(alpha = halo?.value ?: .25f), size.minDimension / 2)
        drawCircle(color, size.minDimension / 4)
    }
}

/** Centered message for "nothing here yet" moments, with the kind's accent. */
@Composable fun AuroraEmpty(title: String, description: String, icon: ImageVector, accent: Color = LocalAurora.current.iris, action: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 30.dp, horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlowIcon(icon, accent, size = 68.dp, iconSize = 30.dp, corner = 24.dp)
        Spacer(Modifier.height(2.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        action?.invoke()
    }
}
