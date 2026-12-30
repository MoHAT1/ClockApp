package com.clockapp.ui.orientation

import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key

enum class DpadDirection {
    UP,
    RIGHT,
    DOWN,
    LEFT
}

/**
 * Remaps a physical TV remote D-pad direction into Compose root-screen coordinates
 * when the root canvas is rotated by [canvasRotationDegrees] (0, 90, 180, 270).
 */
fun remapDpadDirection(direction: DpadDirection, canvasRotationDegrees: Float): DpadDirection {
    val normalized = ((canvasRotationDegrees.toInt() % 360) + 360) % 360
    val quarterTurnsClockwise = (normalized / 90) % 4
    if (quarterTurnsClockwise == 0) return direction
    val ordered = DpadDirection.entries // UP(0), RIGHT(1), DOWN(2), LEFT(3)
    return ordered[(direction.ordinal + quarterTurnsClockwise) % 4]
}

fun Key.toDpadDirection(): DpadDirection? = when (this) {
    Key.DirectionUp -> DpadDirection.UP
    Key.DirectionRight -> DpadDirection.RIGHT
    Key.DirectionDown -> DpadDirection.DOWN
    Key.DirectionLeft -> DpadDirection.LEFT
    else -> null
}

fun DpadDirection.toFocusDirection(): FocusDirection = when (this) {
    DpadDirection.UP -> FocusDirection.Up
    DpadDirection.RIGHT -> FocusDirection.Right
    DpadDirection.DOWN -> FocusDirection.Down
    DpadDirection.LEFT -> FocusDirection.Left
}
