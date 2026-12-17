package app.zanime.ui.intro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.zanime.ui.components.BrandShapes
import app.zanime.ui.components.brandPath
import app.zanime.ui.theme.ZColors
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.delay

/*
 * The opening: the Z flies in from the left like a boomerang, its three panels trailing apart,
 * swings out to the right, curves back and snaps together in the centre. "anime" then rises
 * underneath. It never holds the app back: tapping skips it, and startup runs behind it.
 */

private data class Timing(val total: Float, val flight: Float, val letterStagger: Float, val letterRise: Float)

private val FIRST = Timing(total = 2300f, flight = 1350f, letterStagger = 55f, letterRise = 380f)
private val AGAIN = Timing(total = 1300f, flight = 800f, letterStagger = 35f, letterRise = 250f)
private val flightEasing = CubicBezierEasing(0.3f, 0.15f, 0.18f, 1f)

@Composable
fun IntroScreen(firstLaunch: Boolean, still: Boolean, onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val timing = if (firstLaunch) FIRST else AGAIN
    val clock = remember { Animatable(if (still) timing.total else 0f) }
    val finish by rememberUpdatedState(onFinished)
    val shapes = remember { BrandShapes() }

    LaunchedEffect(Unit) {
        if (still) {
            delay(600)
        } else {
            clock.animateTo(timing.total, tween(timing.total.toInt(), easing = LinearEasing))
        }
        finish()
    }

    Canvas(
        modifier
            .fillMaxSize()
            .graphicsLayer {
                val exit = if (still) 0f else progress(clock.value, timing.total - 240f, 240f)
                alpha = 1f - exit
                scaleX = 1f + exit * 0.06f
                scaleY = 1f + exit * 0.06f
            }
            .background(ZColors.Ink)
            .pointerInput(Unit) { detectTapGestures { finish() } }
            .semantics { contentDescription = "Zanime" },
    ) {
        val now = clock.value
        val width = size.width
        val height = size.height
        val unit = min(width * 0.46f / 96f, height * 0.26f / 75f)
        val home = Offset(width / 2f, height / 2f - 16f * unit)

        val t = if (still) 1f else progress(now, 0f, timing.flight)
        val eased = flightEasing.transform(t)
        val px = 1.dp.toPx()

        fun position(p: Float): Offset {
            val split = 0.58f
            return if (p < split) {
                cubic(
                    p / split,
                    Offset(-0.25f * width, home.y + 40 * px),
                    Offset(0.35f * width, home.y - 10 * px),
                    Offset(0.95f * width, home.y - 130 * px),
                    Offset(0.80f * width, home.y - 10 * px),
                )
            } else {
                cubic(
                    (p - split) / (1f - split),
                    Offset(0.80f * width, home.y - 10 * px),
                    Offset(0.68f * width, home.y + 95 * px),
                    Offset(0.46f * width, home.y + 30 * px),
                    home,
                )
            }
        }

        fun bank(p: Float): Float = (22f * sin(2f * PI.toFloat() * p) * (1f - p))

        // The panels lag each other in flight and close up as the mark lands.
        val closing = 1f - smooth(0.68f, 1f, eased)
        val topAt = (eased - 0.05f * closing).coerceAtLeast(0f)
        val bottomAt = (eased - 0.1f * closing).coerceAtLeast(0f)

        if (t < 0.96f) {
            for (i in 1..3) {
                val earlier = (eased - 0.035f * i).coerceAtLeast(0f)
                brandPath(shapes.diagonal, BrandShapes.Violet, position(earlier), unit, bank(earlier), alpha = 0.16f / i)
            }
        }
        brandPath(shapes.bottom, BrandShapes.Ink, position(bottomAt), unit, bank(bottomAt))
        brandPath(shapes.diagonal, BrandShapes.Violet, position(eased), unit, bank(eased))
        brandPath(shapes.top, BrandShapes.Ink, position(topAt), unit, bank(topAt))

        // "anime" rises letter by letter once the Z is nearly home.
        val lettersAt = timing.flight * 0.8f
        val tittleBrush = SolidColor(ZColors.Tittle)
        shapes.letters.forEachIndexed { index, letter ->
            val p = if (still) 1f else progress(now, lettersAt + index * timing.letterStagger, timing.letterRise)
            val rise = FastOutSlowInEasing.transform(p)
            if (rise > 0f) {
                brandPath(letter, BrandShapes.Ink, home + Offset(0f, (1f - rise) * 10f * unit), unit, alpha = rise)
            }
        }
        val tittleAt = lettersAt + shapes.letters.size * timing.letterStagger
        val dot = FastOutSlowInEasing.transform(if (still) 1f else progress(now, tittleAt, timing.letterRise))
        if (dot > 0f) {
            val slide = Offset(-4f, 7f) * ((1f - dot) * unit)
            brandPath(shapes.tittle, tittleBrush, home + slide, unit, alpha = dot)
        }
    }
}

private fun progress(now: Float, start: Float, length: Float): Float = ((now - start) / length).coerceIn(0f, 1f)

private fun smooth(from: Float, to: Float, value: Float): Float {
    val x = ((value - from) / (to - from)).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private fun cubic(t: Float, a: Offset, b: Offset, c: Offset, d: Offset): Offset {
    val u = 1f - t
    return a * (u * u * u) + b * (3f * u * u * t) + c * (3f * u * t * t) + d * (t * t * t)
}
