package com.clockapp.ui.orientation

import org.junit.Assert.assertEquals
import org.junit.Test

class DpadKeyRemapperTest {

    @Test
    fun zeroRotationPreservesAllDirections() {
        assertEquals(DpadDirection.UP, remapDpadDirection(DpadDirection.UP, 0f))
        assertEquals(DpadDirection.RIGHT, remapDpadDirection(DpadDirection.RIGHT, 0f))
        assertEquals(DpadDirection.DOWN, remapDpadDirection(DpadDirection.DOWN, 0f))
        assertEquals(DpadDirection.LEFT, remapDpadDirection(DpadDirection.LEFT, 0f))
    }

    @Test
    fun ninetyDegreesClockwiseRemapsDirectionsForRotatedCanvas() {
        assertEquals(DpadDirection.RIGHT, remapDpadDirection(DpadDirection.UP, 90f))
        assertEquals(DpadDirection.DOWN, remapDpadDirection(DpadDirection.RIGHT, 90f))
        assertEquals(DpadDirection.LEFT, remapDpadDirection(DpadDirection.DOWN, 90f))
        assertEquals(DpadDirection.UP, remapDpadDirection(DpadDirection.LEFT, 90f))
    }

    @Test
    fun twoSeventyDegreesRemapsDirectionsCounterClockwise() {
        assertEquals(DpadDirection.LEFT, remapDpadDirection(DpadDirection.UP, 270f))
        assertEquals(DpadDirection.UP, remapDpadDirection(DpadDirection.RIGHT, 270f))
        assertEquals(DpadDirection.RIGHT, remapDpadDirection(DpadDirection.DOWN, 270f))
        assertEquals(DpadDirection.DOWN, remapDpadDirection(DpadDirection.LEFT, 270f))
    }

    @Test
    fun oneEightyDegreesInvertsDirections() {
        assertEquals(DpadDirection.DOWN, remapDpadDirection(DpadDirection.UP, 180f))
        assertEquals(DpadDirection.LEFT, remapDpadDirection(DpadDirection.RIGHT, 180f))
        assertEquals(DpadDirection.UP, remapDpadDirection(DpadDirection.DOWN, 180f))
        assertEquals(DpadDirection.RIGHT, remapDpadDirection(DpadDirection.LEFT, 180f))
    }

    @Test
    fun negativeAnglesNormalizeCleanly() {
        assertEquals(DpadDirection.LEFT, remapDpadDirection(DpadDirection.UP, -90f))
        assertEquals(DpadDirection.UP, remapDpadDirection(DpadDirection.UP, 360f))
    }
}
