package com.clockapp.ui.settings

import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager

/**
 * Lets the remote's Up/Down keys leave a single-line text field.
 *
 * Text fields otherwise keep the D-pad for cursor movement, which traps focus inside them on a TV.
 * Next/Previous order is used so side-by-side fields are all reachable.
 */
internal fun Modifier.dpadLeavesTextField(): Modifier = composed {
    val focusManager = LocalFocusManager.current
    onPreviewKeyEvent { event ->
        val direction = when (event.key) {
            Key.DirectionDown -> FocusDirection.Next
            Key.DirectionUp -> FocusDirection.Previous
            else -> return@onPreviewKeyEvent false
        }
        if (event.type == KeyEventType.KeyDown) focusManager.moveFocus(direction)
        true
    }
}
