package com.clockapp.ui.orientation

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

val LocalResolvedOrientation = staticCompositionLocalOf {
    ResolvedOrientation(
        selected = DisplayOrientation.HORIZONTAL_0,
        useVerticalLayout = false,
        canvasRotationDegrees = 0f,
        isNativePortrait = false
    )
}

@Composable
fun OrientationContainer(
    orientation: DisplayOrientation,
    modifier: Modifier = Modifier,
    content: @Composable (ResolvedOrientation) -> Unit
) {
    val focusManager = LocalFocusManager.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val parentWidth = constraints.maxWidth
        val parentHeight = constraints.maxHeight
        val resolved = resolveOrientation(
            selected = orientation,
            viewportWidthPx = parentWidth,
            viewportHeightPx = parentHeight
        )
        val rotation = resolved.canvasRotationDegrees
        val swapAxes = rotation.roundToInt() % 180 != 0

        CompositionLocalProvider(
            LocalResolvedOrientation provides resolved,
            LocalLayoutDirection provides LayoutDirection.Rtl
        ) {
            Layout(
                modifier = Modifier
                    .fillMaxSize()
                    .onKeyEvent { event ->
                        if (rotation == 0f || event.type != KeyEventType.KeyDown) {
                            return@onKeyEvent false
                        }
                        val physicalDirection = event.key.toDpadDirection() ?: return@onKeyEvent false
                        val remapped = remapDpadDirection(physicalDirection, rotation)
                        focusManager.moveFocus(remapped.toFocusDirection())
                        true
                    },
                content = {
                    Box(modifier = Modifier.fillMaxSize()) {
                        content(resolved)
                    }
                }
            ) { measurables, incomingConstraints ->
                val layoutWidth = incomingConstraints.maxWidth
                val layoutHeight = incomingConstraints.maxHeight
                val childConstraints = if (swapAxes) {
                    Constraints.fixed(width = layoutHeight, height = layoutWidth)
                } else {
                    Constraints.fixed(width = layoutWidth, height = layoutHeight)
                }
                val placeables = measurables.map { it.measure(childConstraints) }
                layout(layoutWidth, layoutHeight) {
                    for (placeable in placeables) {
                        val x = (layoutWidth - placeable.width) / 2
                        val y = (layoutHeight - placeable.height) / 2
                        if (rotation == 0f) {
                            placeable.placeRelative(x, y)
                        } else {
                            placeable.placeWithLayer(x, y) {
                                rotationZ = rotation
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Ensures vertical LazyColumn off-screen items remain reachable under 90°/270° in-app rotation,
 * where remapped FocusDirection.Left/Right does not trigger Compose's vertical BeyondBoundsLayout.
 */
fun Modifier.rotatedLazyListNavigation(listState: LazyListState): Modifier = composed {
    val resolved = LocalResolvedOrientation.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    if (resolved.canvasRotationDegrees == 0f) {
        this
    } else {
        this.onKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
            val physical = event.key.toDpadDirection() ?: return@onKeyEvent false
            if (physical != DpadDirection.DOWN && physical != DpadDirection.UP) return@onKeyEvent false

            val remapped = remapDpadDirection(physical, resolved.canvasRotationDegrees)
            val moved = focusManager.moveFocus(remapped.toFocusDirection())
            if (!moved) {
                val deltaPx = if (physical == DpadDirection.DOWN) 240f else -240f
                scope.launch {
                    listState.animateScrollBy(deltaPx)
                    focusManager.moveFocus(remapped.toFocusDirection())
                }
            }
            true
        }
    }
}
