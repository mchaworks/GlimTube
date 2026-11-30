package io.github.aedev.flow.ui.components.glim

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.min
import kotlin.math.roundToInt

private val MenuWidth = 236.dp
private val RowHeight = 48.dp
private val MenuPadding = 6.dp
private val MenuRadius = 28.dp
private val ScreenMargin = 12.dp
private val MaxRowBlur = 6.dp
private const val ROWS_FROM = 0.55f
private const val ICON_FADE = 3f

/** The popup covers the whole window, so the blob can grow from a button anywhere in it. */
private object WindowOrigin : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset.Zero
}

/**
 * Glimfiles' MorphMenu: the menu is the button itself growing. One spring drives all four edges of a rounded surface from
 * the [anchor] button's rectangle to the menu's rectangle, the corner radius goes from a circle to a card, the button's [icon]
 * stays put and fades, and the rows blur in once the surface is big enough to hold them. Closing runs the spring back
 * until the surface is the button again.
 *
 * @param anchor the button's bounds in the window, in pixels; the menu stays hidden until it is known.
 * @param rowCount how many [MorphMenuRow]s [content] holds, so the menu's size is known before it opens.
 */
@Composable
fun MorphMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchor: Rect?,
    rowCount: Int,
    icon: @Composable BoxScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val progress = remember { Animatable(0f) }
    var composed by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (expanded) {
            composed = true
            progress.animateTo(1f, spring(dampingRatio = 0.88f, stiffness = 225f))
        } else if (composed) {
            progress.animateTo(0f, spring(dampingRatio = 1f, stiffness = 300f))
            composed = false
        }
    }
    if (!composed || anchor == null) return

    val density = LocalDensity.current
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    val ink = MaterialTheme.colorScheme.onSurface
    val menuWidthPx = with(density) { MenuWidth.toPx() }
    val menuHeight = RowHeight * rowCount + MenuPadding * 2
    val menuHeightPx = with(density) { menuHeight.toPx() }
    val marginPx = with(density) { ScreenMargin.toPx() }
    val menuRadiusPx = with(density) { MenuRadius.toPx() }
    val maxBlurPx = with(density) { MaxRowBlur.toPx() }
    val anchorWidth = with(density) { anchor.width.toDp() }
    val anchorHeight = with(density) { anchor.height.toDp() }

    Popup(
        popupPositionProvider = WindowOrigin,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true, clippingEnabled = false),
    ) {
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismissRequest),
        ) {
            val windowWidth = constraints.maxWidth.toFloat()
            val windowHeight = constraints.maxHeight.toFloat()
            val targetLeft = (anchor.right - menuWidthPx).coerceIn(marginPx, (windowWidth - menuWidthPx - marginPx).coerceAtLeast(marginPx))
            val targetTop = anchor.top.coerceIn(marginPx, (windowHeight - menuHeightPx - marginPx).coerceAtLeast(marginPx))

            // The four edges at a point of the spring; the spring may overshoot a little when opening.
            fun edge(
                from: Float,
                to: Float,
            ): Float = lerp(from, to, progress.value.coerceAtLeast(0f))

            Box(
                modifier =
                    Modifier
                        .layout { measurable, incoming ->
                            val left = edge(anchor.left, targetLeft)
                            val top = edge(anchor.top, targetTop)
                            val width = (edge(anchor.right, targetLeft + menuWidthPx) - left).roundToInt().coerceAtLeast(1)
                            val height = (edge(anchor.bottom, targetTop + menuHeightPx) - top).roundToInt().coerceAtLeast(1)
                            val placeable = measurable.measure(Constraints.fixed(width, height))
                            layout(incoming.maxWidth, incoming.maxHeight) {
                                placeable.place(left.roundToInt(), top.roundToInt())
                            }
                        }.graphicsLayer {
                            val t = progress.value.coerceIn(0f, 1f)
                            val radius = lerp(min(anchor.width, anchor.height) / 2f, menuRadiusPx, t)
                            shape = RoundedCornerShape(CornerSize(radius))
                            clip = true
                            shadowElevation = with(density) { 12.dp.toPx() } * t
                        }.background(surface),
            ) {
                CompositionLocalProvider(LocalContentColor provides ink) {
                    // The button's own icon rides where the button was and fades as the surface grows.
                    Box(
                        modifier =
                            Modifier
                                .offset {
                                    val left = edge(anchor.left, targetLeft)
                                    val top = edge(anchor.top, targetTop)
                                    IntOffset((anchor.left - left).roundToInt(), (anchor.top - top).roundToInt())
                                }.size(anchorWidth, anchorHeight)
                                .graphicsLayer { alpha = (1f - progress.value * ICON_FADE).coerceIn(0f, 1f) },
                        contentAlignment = Alignment.Center,
                        content = icon,
                    )
                    Column(
                        modifier =
                            Modifier
                                .requiredSize(MenuWidth, menuHeight)
                                .padding(MenuPadding)
                                .graphicsLayer {
                                    val rows = ((progress.value - ROWS_FROM) / (1f - ROWS_FROM)).coerceIn(0f, 1f)
                                    alpha = rows
                                    val radius = maxBlurPx * (1f - rows)
                                    renderEffect =
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && radius > 0.5f) {
                                            BlurEffect(radius, radius, TileMode.Decal)
                                        } else {
                                            null
                                        }
                                },
                        content = content,
                    )
                }
            }
        }
    }
}

/** One row of a [MorphMenu]: an optional icon and a label, with the ripple clipped to a pill. */
@Composable
fun MorphMenuRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val ink = if (enabled) LocalContentColor.current else LocalContentColor.current.copy(alpha = 0.38f)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(RowHeight)
                .clip(RoundedCornerShape(20.dp))
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
