package io.github.aedev.flow.ui.components.layout.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBarDefaults
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import io.github.aedev.flow.R
import io.github.aedev.flow.data.local.NavBarLabels
import io.github.aedev.flow.data.local.NavBarLook
import io.github.aedev.flow.ui.components.shared.MediaMiniBarDefaults
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val SCRUB_SCALE = 1.035f

/** How much the active-tab bubble swells while a finger drags it, like Glimfiles' liquid drop. */
private const val BUBBLE_GROW = 1.12f
private val BelowIndicatorTop = 4.dp

/** One slot of the floating bar: a tab, or the "More" slot when [tab] is null. */
private data class FloatingNavSlot(
    val tab: FlowTab?,
    val name: String,
)

/**
 * The bottom bar in its floating style: Material's floating toolbar holding one row of tabs with a single
 * indicator that travels between them. Its front edge leads on the fast spring and its back edge follows on
 * the default one, so it stretches on the way, and every slot's width springs with it. Dragging along the
 * bar scrubs the indicator across the tabs and opens the one under the finger on release.
 *
 * Material's navigation items each draw their own indicator, so none can travel between them; the row is
 * built from foundation primitives inside Material's toolbar container instead.
 *
 * With a [backdrop] the toolbar container is replaced by liquid glass that refracts the page under the bar (see [GlimGlassBar]).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FlowFloatingNavigationBar(
    tabs: List<FlowTab>,
    selectedTab: FlowTab?,
    onTabSelected: (FlowTab) -> Unit,
    look: NavBarLook,
    collapsed: Boolean,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
) {
    val (barTabs, overflowTabs) = splitTabsForOverflow(tabs, MAX_BAR_TABS)
    val moreName = stringResource(R.string.nav_more)
    val slots =
        barTabs.map { FloatingNavSlot(it, stringResource(it.labelRes)) } +
            listOfNotNull(FloatingNavSlot(null, moreName).takeIf { overflowTabs.isNotEmpty() })
    val open =
        when (selectedTab) {
            null -> -1
            in barTabs -> barTabs.indexOf(selectedTab)
            in overflowTabs -> slots.lastIndex
            else -> -1
        }
    val labels = if (open < 0 && look.labels == NavBarLabels.SELECTED) NavBarLabels.NEVER else look.labels

    val metrics = rememberFloatingNavMetrics()
    val density = LocalDensity.current
    val sidePadding = FloatingToolbarDefaults.ContentPadding.calculateLeftPadding(LayoutDirection.Ltr)
    val windowWidth = LocalWindowInfo.current.containerSize.width
    val maxRowWidth = with(density) { windowWidth - 2 * (MediaMiniBarDefaults.CompactMargin + sidePadding).toPx() }
    val measurer = rememberTextMeasurer()
    val besideStyle = MaterialTheme.typography.labelLarge
    val belowStyle = MaterialTheme.typography.labelMedium
    val nameWidths =
        remember(slots, labels, besideStyle, belowStyle, density) {
            val style = if (labels == NavBarLabels.ALWAYS) belowStyle else besideStyle
            slots.map {
                measurer
                    .measure(it.name, style, maxLines = 1, softWrap = false)
                    .size.width
                    .toFloat()
            }
        }
    val geometry =
        remember(nameWidths, open, labels, maxRowWidth, metrics, collapsed) {
            floatingNavGeometry(
                nameWidths,
                open.coerceAtLeast(0),
                labels,
                maxRowWidth,
                collapsed = collapsed && open >= 0,
                metrics = metrics,
            )
        }
    val folded = collapsed && open >= 0
    val fold =
        animateFloatAsState(
            targetValue = if (folded) 1f else 0f,
            animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
            label = "navFold",
        )

    var scrubbing by remember { mutableStateOf(false) }
    val scrubScale by animateFloatAsState(
        targetValue = if (scrubbing) SCRUB_SCALE else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "navScrubScale",
    )
    var menuOpen by remember { mutableStateOf(false) }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(ShortNavigationBarDefaults.windowInsets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = MediaMiniBarDefaults.CompactMargin)
                .padding(bottom = FloatingToolbarDefaults.ScreenOffset),
        contentAlignment = Alignment.BottomStart,
    ) {
        val toolbarModifier =
            Modifier
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints.copy(minWidth = 0))
                    layout(constraints.maxWidth, placeable.height) {
                        // Centred while open, sliding to the start edge as it folds to the open tab.
                        val centred = (constraints.maxWidth - placeable.width) / 2f
                        placeable.placeRelative((centred * (1f - fold.value)).roundToInt(), 0)
                    }
                }.graphicsLayer {
                    scaleX = scrubScale
                    scaleY = scrubScale
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
        val tabRow: @Composable () -> Unit = {
            FloatingNavRow(
                slots = slots,
                open = open,
                geometry = geometry,
                metrics = metrics,
                scrub = look.scrub && !folded,
                folded = folded,
                pop = look.iconPop,
                onScrubbing = { scrubbing = it },
                onSelect = { index ->
                    val tab = slots.getOrNull(index)?.tab
                    when {
                        folded -> onExpand()
                        tab != null -> onTabSelected(tab)
                        overflowTabs.isNotEmpty() -> menuOpen = true
                    }
                },
            )
            if (overflowTabs.isNotEmpty()) {
                // The menu anchors to the end of the bar, where "More" sits.
                Box {
                    FlowTabOverflowMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        tabs = overflowTabs,
                        selectedTab = selectedTab,
                        onTabSelected = onTabSelected,
                    )
                }
            }
        }
        if (backdrop == null) {
            HorizontalFloatingToolbar(
                expanded = true,
                colors = FloatingToolbarDefaults.standardFloatingToolbarColors(),
                // Items bring their own height; the toolbar's vertical padding would make the bar taller than 64 dp.
                contentPadding = PaddingValues(horizontal = sidePadding),
                modifier = toolbarModifier,
            ) {
                tabRow()
            }
        } else {
            GlimGlassBar(backdrop = backdrop, sidePadding = sidePadding, modifier = toolbarModifier) {
                tabRow()
            }
        }
    }
}

/**
 * The bar's container as liquid glass: it samples [backdrop] (the page under it), blurs and lenses it, and lays a themed
 * surface on top so the tabs stay readable. Dark mode is flatter, a frosted pane with a light bend, like Glimfiles.
 */
@Composable
private fun GlimGlassBar(
    backdrop: Backdrop,
    sidePadding: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val surface = MaterialTheme.colorScheme.surface
    Row(
        modifier =
            modifier
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { CircleShape },
                    effects = {
                        vibrancy()
                        blur(if (dark) 20.dp.toPx() else 10.dp.toPx())
                        lens(if (dark) 6.dp.toPx() else 16.dp.toPx(), if (dark) 12.dp.toPx() else 32.dp.toPx())
                    },
                    onDrawSurface = { drawRect(surface.copy(alpha = if (dark) 0.78f else 0.72f)) },
                ).padding(horizontal = sidePadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

@Composable
private fun FloatingNavRow(
    slots: List<FloatingNavSlot>,
    open: Int,
    geometry: FloatingNavGeometry,
    metrics: FloatingNavMetrics,
    scrub: Boolean,
    folded: Boolean,
    pop: Boolean,
    onScrubbing: (Boolean) -> Unit,
    onSelect: (Int) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val colors = ShortNavigationBarItemDefaults.colors()
    val haptics = LocalHapticFeedback.current
    var hover by remember { mutableIntStateOf(-1) }
    var fingerX by remember { mutableFloatStateOf(0f) }
    val bubble by animateFloatAsState(
        targetValue = if (hover >= 0) BUBBLE_GROW else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "navBubble",
    )
    val target =
        if (hover >= 0) {
            // The bubble follows the finger, as wide as the tab under it, and stays between the first and last tab.
            val span = geometry.indicatorSpan(hover, metrics)
            val first = geometry.indicatorSpan(0, metrics)
            val last = geometry.indicatorSpan(slots.lastIndex, metrics)
            val half = (span.endInclusive - span.start) / 2f
            val mid = fingerX.coerceIn((first.start + first.endInclusive) / 2f, (last.start + last.endInclusive) / 2f)
            (mid - half)..(mid + half)
        } else {
            geometry.indicatorStart..geometry.indicatorEnd
        }
    val indicatorStart = remember { Animatable(target.start) }
    val indicatorEnd = remember { Animatable(target.endInclusive) }
    LaunchedEffect(target.start, target.endInclusive) {
        val forward = target.start > indicatorStart.value
        launch { indicatorStart.animateTo(target.start, if (forward) motion.defaultSpatialSpec() else motion.fastSpatialSpec()) }
        launch { indicatorEnd.animateTo(target.endInclusive, if (forward) motion.fastSpatialSpec() else motion.defaultSpatialSpec()) }
    }
    val currentGeometry by rememberUpdatedState(geometry)
    val ltr by rememberUpdatedState(LocalLayoutDirection.current == LayoutDirection.Ltr)
    val currentSelect by rememberUpdatedState(onSelect)
    val indicatorColor = colors.selectedIndicatorColor
    val belowNames = geometry.names == FloatingNavNames.BELOW

    Layout(
        content = {
            slots.forEachIndexed { index, slot ->
                key(slot.tab, slot.name) {
                    val selected = index == open
                    val target = geometry.widths.getOrElse(index) { 0f }
                    val width = animateFloatAsState(target, motion.defaultSpatialSpec(), label = "navItemWidth")
                    FloatingNavItem(
                        icon = slot.tab?.icon(selected) ?: Icons.Filled.MoreHoriz,
                        name = slot.name,
                        selected = selected,
                        names = geometry.names,
                        width = width,
                        namedWidth = target,
                        contentColor =
                            when {
                                !selected -> colors.unselectedIconColor
                                belowNames -> colors.selectedIconColor
                                else -> colors.selectedTextColorStartIconPosition
                            },
                        pop = pop,
                        hidden = folded && !selected,
                        onClick = { currentSelect(index) },
                    )
                }
            }
        },
        modifier =
            Modifier
                .drawBehind {
                    if (open < 0) return@drawBehind
                    val height = if (belowNames) FloatingNavBelowIndicatorHeight.toPx() else size.height
                    val top = if (belowNames) BelowIndicatorTop.toPx() else 0f
                    var start = indicatorStart.value
                    var end = maxOf(indicatorEnd.value, start + height)
                    // Swell around the bubble's own centre while it is dragged.
                    val midX = (start + end) / 2f
                    val halfWidth = (end - start) / 2f * bubble
                    val halfHeight = height / 2f * bubble
                    start = midX - halfWidth
                    end = midX + halfWidth
                    if (layoutDirection == LayoutDirection.Rtl) {
                        val mirroredStart = size.width - end
                        end = size.width - start
                        start = mirroredStart
                    }
                    drawRoundRect(
                        color = indicatorColor,
                        topLeft = Offset(start, top + height / 2f - halfHeight),
                        size = Size(end - start, halfHeight * 2f),
                        cornerRadius = CornerRadius(halfHeight),
                    )
                }.pointerInput(scrub) {
                    if (!scrub) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val drag =
                            awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                                ?: return@awaitEachGesture

                        fun hoverAt(x: Float) {
                            val ltrX = if (ltr) x else size.width - x
                            fingerX = ltrX
                            val index = currentGeometry.itemAt(ltrX)
                            if (index != hover) {
                                hover = index
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                        }
                        onScrubbing(true)
                        hoverAt(drag.position.x)
                        val finished =
                            horizontalDrag(drag.id) { change ->
                                change.consume()
                                hoverAt(change.position.x)
                            }
                        val chosen = hover
                        hover = -1
                        onScrubbing(false)
                        if (finished && chosen >= 0) {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            currentSelect(chosen)
                        }
                    }
                },
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity)) }
        val starts = IntArray(placeables.size)
        var x = 0f
        placeables.forEachIndexed { index, placeable ->
            starts[index] = x.roundToInt()
            x += placeable.width
            val next = placeables.getOrNull(index + 1)
            if (next != null) x += metrics.gap * minOf(1f, placeable.width / metrics.iconItem, next.width / metrics.iconItem)
        }
        val height = placeables.maxOfOrNull { it.height } ?: 0
        layout(x.roundToInt(), height) {
            placeables.forEachIndexed { index, placeable -> placeable.placeRelative(starts[index], (height - placeable.height) / 2) }
        }
    }
}
