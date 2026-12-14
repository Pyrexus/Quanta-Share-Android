package app.quantashare.android.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.quantashare.android.data.CloudIdentity
import app.quantashare.android.ui.theme.LocalMotion
import app.quantashare.android.util.CompanionArt
import app.quantashare.android.util.Expression
import app.quantashare.android.util.companionSeed
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

internal val LocalCompanionSeed = staticCompositionLocalOf { 0L }

@Composable
internal fun rememberCompanionSeed(identity: CloudIdentity?): Long {
    val context = LocalContext.current
    return remember(context, identity?.firebaseUid, identity?.id) { companionSeed(context, identity) }
}

@Composable
fun ProfileCompanion(modifier: Modifier = Modifier, animated: Boolean = true) {
    val seed = LocalCompanionSeed.current
    var show by rememberSaveable(seed) { mutableStateOf(false) }
    // The small header portrait belongs to the surrounding profile navigation button.
    val portrait = if (!animated) modifier else modifier
        .testTag("profile.companion")
        .clip(CircleShape)
        .semantics { contentDescription = "Meet your Quanta companion" }
        .clickable(role = Role.Button) { show = true }
    CompanionPortrait(seed, portrait, animated)
    if (show) CompanionDialog(seed, onClose = { show = false })
}

@Composable
private fun CompanionDialog(seed: Long, onClose: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    var taps by remember { mutableIntStateOf(0) }
    var expression by remember { mutableStateOf(Expression.SMILE) }
    LaunchedEffect(taps) {
        if (taps > 0) {
            expression = when (taps % 3) {
                1 -> Expression.LAUGH
                2 -> Expression.WINK
                else -> Expression.WOW
            }
            delay(1550)
            expression = Expression.SMILE
        }
    }
    Dialog(onDismissRequest = onClose) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Your Quanta companion", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                CompanionPortrait(
                    seed,
                    Modifier.widthIn(max = 280.dp).fillMaxWidth().aspectRatio(1f)
                        .testTag("companion.play")
                        .semantics {
                            contentDescription = "Play with your companion"
                            stateDescription = expression.description
                        }
                        .clickable(interactionSource = interactions, indication = null, role = Role.Button) { taps++ },
                    animated = true,
                    interactions = interactions,
                    expression = expression,
                )
                Text(
                    "Tap me to say hello!", style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(onClose, Modifier.fillMaxWidth().testTag("companion.close")) { Text("Done") }
            }
        }
    }
}

@Composable
private fun CompanionPortrait(
    seed: Long,
    modifier: Modifier,
    animated: Boolean,
    interactions: MutableInteractionSource? = null,
    expression: Expression = Expression.SMILE,
) {
    val art = remember(seed) { CompanionArt(seed) }
    val play = animated && LocalMotion.current > 0
    val enlarged = interactions != null
    val colors = MaterialTheme.colorScheme
    val blink = if (play) {
        val cycle = 3500 + (seed and 1023L).toInt()
        rememberInfiniteTransition(label = "Companion blink").animateFloat(
            initialValue = 1f, targetValue = 1f,
            animationSpec = infiniteRepeatable(keyframes {
                durationMillis = cycle
                1f at 0
                1f at cycle - 240
                .09f at cycle - 150
                .09f at cycle - 110
                1f at cycle
            }), label = "Eyes",
        )
    } else null
    val lift = if (play) {
        rememberInfiniteTransition(label = "Companion breathing").animateFloat(
            initialValue = 0f, targetValue = 2.8f,
            animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "Lift",
        )
    } else null
    val squash = remember { Animatable(0f) }
    val enter = remember { Animatable(if (enlarged && play) .48f else 1f) }
    var direction by remember { mutableIntStateOf(1) }
    if (play && interactions != null) {
        LaunchedEffect(seed) { enter.animateTo(1f, spring(dampingRatio = .54f, stiffness = 280f)) }
        LaunchedEffect(interactions) {
            interactions.interactions.collectLatest { event ->
                when (event) {
                    is PressInteraction.Press -> {
                        direction *= -1
                        squash.animateTo(1f, tween(85))
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        // A very quick tap can release before the first frame of the squeeze.
                        if (squash.value < .6f) squash.animateTo(.6f, tween(45))
                        squash.animateTo(0f, spring(dampingRatio = .28f, stiffness = 335f))
                    }
                    else -> Unit
                }
            }
        }
    }
    val glow = remember(colors.primary) {
        Brush.radialGradient(listOf(colors.primary.copy(alpha = .32f), Color.Transparent))
    }
    Canvas(modifier) {
        val bounce = if (enlarged && play) squash.value else 0f
        val breathing = lift?.value ?: 0f
        val scale = if (enlarged && play) enter.value else 1f
        val side = size.minDimension * (if (enlarged) .85f else 1f) * scale
        val top = (size.height - side) / 2f
        if (enlarged) {
            drawCircle(glow)
            val shadow = side * (.56f + bounce * .05f - breathing * .012f)
            drawOval(
                colors.onSurface.copy(alpha = .12f),
                topLeft = Offset(center.x - shadow / 2f, top + side * .89f),
                size = Size(shadow, side * .075f),
            )
        }
        val canvas = drawContext.canvas.nativeCanvas
        canvas.save()
        canvas.translate((size.width - side) / 2f, top)
        art.draw(canvas, side, blink?.value ?: 1f, expression, bounce, direction * bounce, breathing)
        canvas.restore()
    }
}
