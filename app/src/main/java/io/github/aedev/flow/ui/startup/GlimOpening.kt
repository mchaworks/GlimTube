package io.github.aedev.flow.ui.startup

import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.R
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_WAIT_MS = 2_500L
private const val LOGO_MS = 420
private const val PAGE_DELAY_MS = 150L

/** Android draws the 108dp splash drawable 288dp wide, so the overlay logo has to as well to take over without a jump. */
private val SplashLogoSize = 288.dp
private val LogoBlur = 26.dp
private const val LOGO_SWELL = 0.25f
private const val PAGE_SHIFT_DP = 18
private const val PAGE_SCALE_FROM = 0.97f

/**
 * Glim opening: once the app is ready the splash logo swells and blurs away, the splash colour dissolves, and the page
 * springs in from slightly below and smaller, like Glimfiles.
 *
 * The system splash is left alone on purpose (see [SplashController]): this overlay sits on top of the app in the same
 * colour with the same logo, so when the system splash leaves, the overlay is already underneath and the hand-over is
 * invisible.
 */
@Stable
internal class GlimOpening(
    initiallyDone: Boolean,
) {
    /** 0 while the splash is still showing, 1 when the page has arrived. Overshoots a little while it settles. */
    val page = Animatable(if (initiallyDone) 1f else 0f)

    /** 0 while the logo is untouched, 1 when it is gone and the splash colour has dissolved. */
    val logo = Animatable(if (initiallyDone) 1f else 0f)

    var done by mutableStateOf(initiallyDone)
}

/**
 * Plays the opening once per launch. It is skipped when [enabled] is false, when the system animations are off, and
 * after a recreate (rotation, theme change), so it never replays over a running app.
 */
@Composable
internal fun rememberGlimOpening(
    splash: SplashController,
    enabled: Boolean,
): GlimOpening {
    val context = LocalContext.current
    var finished by rememberSaveable { mutableStateOf(false) }
    val state =
        remember {
            val motionOn =
                Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
            GlimOpening(initiallyDone = finished || !enabled || !motionOn)
        }

    LaunchedEffect(Unit) {
        if (state.done) return@LaunchedEffect
        try {
            val start = SystemClock.uptimeMillis()
            // The system splash stays until the first screen is ready (or the hold cap), so the overlay waits for the same moment.
            while (!splash.contentReady && SystemClock.uptimeMillis() - start < MAX_WAIT_MS) {
                withFrameNanos { }
            }
            // Two frames for the system splash to leave and the overlay to be what the person sees.
            repeat(2) { withFrameNanos { } }
            coroutineScope {
                launch { state.logo.animateTo(1f, tween(LOGO_MS, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))) }
                launch {
                    delay(PAGE_DELAY_MS)
                    state.page.animateTo(1f, spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow))
                }
            }
        } finally {
            // Whatever happened to the animation, the page must end fully visible and the overlay gone.
            withContext(NonCancellable) {
                state.page.snapTo(1f)
                state.logo.snapTo(1f)
            }
            state.done = true
            finished = true
        }
    }
    return state
}

/** The page arrives: fades in, rises from 18dp below and grows from 97%. Plain pass-through once the opening is over. */
internal fun Modifier.glimOpeningPage(state: GlimOpening): Modifier =
    if (state.done) {
        this
    } else {
        graphicsLayer {
            val p = state.page.value
            alpha = p.coerceIn(0f, 1f)
            val s = PAGE_SCALE_FROM + (1f - PAGE_SCALE_FROM) * p
            scaleX = s
            scaleY = s
            translationY = PAGE_SHIFT_DP.dp.toPx() * (1f - p)
        }
    }

/**
 * The splash look on top of the app: [background] with the logo in the middle (only when the launcher icon is the one
 * whose art the system splash shows, otherwise the colour alone). It swells, blurs and fades, then the colour dissolves.
 */
@Composable
internal fun GlimOpeningOverlay(
    state: GlimOpening,
    background: Color,
    showLogo: Boolean,
) {
    if (state.done) return
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                // The page underneath is invisible for a moment; taps must not reach it.
                .pointerInput(Unit) { detectTapGestures { } }
                .graphicsLayer { alpha = 1f - ((state.logo.value - 0.3f) / 0.7f).coerceIn(0f, 1f) }
                .background(background),
    ) {
        if (showLogo) {
            Image(
                painter = painterResource(R.drawable.ic_splash_logo),
                contentDescription = null,
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .size(SplashLogoSize)
                        .graphicsLayer {
                            val k = state.logo.value
                            alpha = 1f - (k / 0.8f).coerceIn(0f, 1f)
                            val s = 1f + LOGO_SWELL * k
                            scaleX = s
                            scaleY = s
                            val radius = LogoBlur.toPx() * k
                            renderEffect = if (radius > 0.5f) BlurEffect(radius, radius, TileMode.Decal) else null
                        },
            )
        }
    }
}
