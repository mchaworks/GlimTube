package io.github.aedev.flow.ui.components.glim

import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val SheetBlurRadius = 18.dp
private const val SHEET_BLUR_MS = 300

/**
 * Drop-in for Material's `ModalBottomSheet` that also blurs whatever is behind the sheet, as Glimfiles does (its `sheetBlur`).
 * Only the parameters this app passes are exposed; everything else keeps Material's defaults.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.windowInsets },
    dragHandle: @Composable (() -> Unit)? = { BottomSheetDefaults.DragHandle() },
    properties: ModalBottomSheetProperties = ModalBottomSheetProperties(),
    content: @Composable ColumnScope.() -> Unit,
) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        containerColor = containerColor,
        contentWindowInsets = contentWindowInsets,
        dragHandle = dragHandle,
        properties = properties,
    ) {
        BlurBehindWindow()
        content()
    }
}

/**
 * Blurs the windows behind the one this is composed in, growing the radius as the sheet opens. Needs Android 12 and a
 * device that allows cross-window blur; anywhere else it does nothing and the sheet keeps its plain scrim.
 */
@Composable
internal fun BlurBehindWindow(radius: Dp = SheetBlurRadius) {
    val view = LocalView.current
    val radiusPx = with(LocalDensity.current) { radius.roundToPx() }
    LaunchedEffect(view, radiusPx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) blurBehind(view, radiusPx)
    }
}

@RequiresApi(Build.VERSION_CODES.S)
private suspend fun blurBehind(
    view: View,
    radiusPx: Int,
) {
    val root = view.rootView
    val params = root.layoutParams as? WindowManager.LayoutParams ?: return
    val windowManager = view.context.getSystemService(WindowManager::class.java) ?: return
    if (!windowManager.isCrossWindowBlurEnabled) return
    animate(0f, radiusPx.toFloat(), animationSpec = tween(SHEET_BLUR_MS)) { value, _ ->
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
        params.blurBehindRadius = value.roundToInt()
        runCatching { windowManager.updateViewLayout(root, params) }
    }
}
