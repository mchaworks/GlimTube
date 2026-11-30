package io.github.aedev.flow.ui.components.layout.topbar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.R
import io.github.aedev.flow.ui.components.glim.BlurReplaceText

/**
 * Which screens show the app-shell actions ([FlowGlobalActions]).
 *
 * [Auto] is the default and resolves from the bar's own shape: a bar with no back affordance is a
 * root destination, and every root destination must be able to reach Notifications and Settings.
 * A new root tab therefore cannot forget them — it would have to opt out with [None].
 */
enum class FlowGlobalActionsMode {
    Auto,
    Always,
    None,
}

/**
 * The single top bar for every non-player screen. Its parts sit in their own pills, like Glimfiles' header: the back
 * button, the title (with the Home logo) and the actions.
 *
 * Pass [onBack] for a detail screen; leave it null for a root tab. See [FlowTopBarDefaults] for why
 * the colours and window insets differ from the Material defaults.
 *
 * @param leading replaces the default back button — used by Home for its logo + wordmark. A bar
 *   with a [leading] slot is still treated as a root destination.
 * @param actions screen-specific actions. Keep this to two on a root destination; put the rest in
 *   [FlowTopBarOverflow] so the title keeps its width.
 * @param crowded set by a root destination with two [actions]: its profile avatar holds Settings by
 *   default, so the bar ends with three global actions rather than four.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlowTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    leading: @Composable (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    globalActions: FlowGlobalActionsMode = FlowGlobalActionsMode.Auto,
    windowInsets: WindowInsets = FlowTopBarDefaults.WindowInsets,
    crowded: Boolean = false,
) {
    FlowTopBar(
        modifier = modifier,
        title = {
            FlowTopBarTitle(title = title, subtitle = subtitle)
        },
        onBack = onBack,
        leading = leading,
        actions = actions,
        globalActions = globalActions,
        windowInsets = windowInsets,
        crowded = crowded,
    )
}

/**
 * Slot-based overload for bars whose title is not plain text — a branded wordmark, a tab row, or an
 * inline field. Prefer the string overload; this exists so such screens still share the container,
 * colours, insets and global-action behaviour instead of hand-rolling a bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlowTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    leading: @Composable (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    globalActions: FlowGlobalActionsMode = FlowGlobalActionsMode.Auto,
    windowInsets: WindowInsets = FlowTopBarDefaults.WindowInsets,
    crowded: Boolean = false,
) {
    val showGlobalActions =
        when (globalActions) {
            FlowGlobalActionsMode.Always -> true
            FlowGlobalActionsMode.None -> false
            FlowGlobalActionsMode.Auto -> onBack == null
        }

    val globalActionsShown = showGlobalActions && LocalFlowGlobalActions.current != null

    TopAppBar(
        modifier = modifier,
        title = {
            TopBarPill {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Home's logo shares the title's pill, as the icon does in Glimfiles' "Glimfiles" pill.
                    if (leading != null) leading()
                    title()
                }
            }
        },
        navigationIcon = {
            if (leading == null && onBack != null) {
                TopBarPill {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.btn_back),
                        )
                    }
                }
            }
        },
        actions = {
            if (globalActionsShown) {
                TopBarPill(Modifier.padding(end = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        actions()
                        FlowGlobalActionsRow(crowded)
                    }
                }
            } else {
                actions()
                if (showGlobalActions) {
                    FlowGlobalActionsRow(crowded)
                }
            }
        },
        colors = FlowTopBarDefaults.colors(),
        windowInsets = windowInsets,
    )
}

@Composable
private fun FlowTopBarTitle(
    title: String,
    subtitle: String?,
) {
    if (subtitle == null) {
        BlurReplaceText(
            text = title,
            style = FlowTopBarDefaults.titleStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    } else {
        Column {
            BlurReplaceText(
                text = title,
                style = FlowTopBarDefaults.titleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BlurReplaceText(
                text = subtitle,
                style = FlowTopBarDefaults.subtitleStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** One floating capsule of the header: a plain surface with a hairline shadow, like Glimfiles' header pills. */
@Composable
internal fun TopBarPill(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        content = content,
    )
}
