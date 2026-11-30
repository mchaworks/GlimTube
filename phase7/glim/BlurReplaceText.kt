package io.github.aedev.flow.ui.components.glim

import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private const val OUT_MS = 190
private const val IN_MS = 300
private const val RAPID_MS = 160L
private const val SCALE_MIN = 0.90f
private val OutEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val InEase = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val Shift = 7.5.dp
private val MaxBlur = 6.dp

/**
 * Glimfiles' Blur Replace for a label: when [text] changes the old text blurs, shrinks and floats up and away, then the
 * new text blurs in from below. A change that follows another within a moment swaps at once, so a counter that ticks
 * does not stutter. The blur itself is Android 12+; older phones get the fade, shrink and float.
 */
@Composable
fun BlurReplaceText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = LocalTextStyle.current,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    var shown by remember { mutableStateOf(text) }
    var last by remember { mutableLongStateOf(0L) }

    // -1 arriving from below, 0 in place, +1 gone upwards.
    val gone = remember { Animatable(0f) }
    LaunchedEffect(text) {
        if (text == shown) return@LaunchedEffect
        val now = SystemClock.uptimeMillis()
        val rapid = now - last < RAPID_MS
        last = now
        if (rapid) {
            shown = text
            gone.snapTo(0f)
            return@LaunchedEffect
        }
        gone.animateTo(1f, tween(OUT_MS, easing = OutEase))
        shown = text
        gone.snapTo(-1f)
        gone.animateTo(0f, tween(IN_MS, easing = InEase))
    }

    Text(
        text = shown,
        modifier =
            modifier.graphicsLayer {
                val o = gone.value
                val c = abs(o).coerceIn(0f, 1f)
                alpha = (1f - c) * (1f - c)
                val s = 1f - (1f - SCALE_MIN) * c
                scaleX = s
                scaleY = s
                translationY = -Shift.toPx() * o
                val radius = MaxBlur.toPx() * c
                renderEffect =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && radius > 0.5f) {
                        BlurEffect(radius, radius, TileMode.Decal)
                    } else {
                        null
                    }
            },
        color = color,
        style = style,
        maxLines = maxLines,
        overflow = overflow,
    )
}
