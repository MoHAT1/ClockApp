package com.clockapp.ui.orientation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayOrientationTest {

    @Test
    fun landscapeTvHorizontalUsesZeroRotationAndHorizontalLayout() {
        val resolved = resolveOrientation(DisplayOrientation.HORIZONTAL_0, 1920, 1080)
        assertFalse(resolved.useVerticalLayout)
        assertEquals(0f, resolved.canvasRotationDegrees, 0.001f)
        assertFalse(resolved.isNativePortrait)
    }

    @Test
    fun landscapeTvVertical90UsesVerticalLayoutAnd90Rotation() {
        val resolved = resolveOrientation(DisplayOrientation.VERTICAL_90_CW, 1920, 1080)
        assertTrue(resolved.useVerticalLayout)
        assertEquals(90f, resolved.canvasRotationDegrees, 0.001f)
        assertFalse(resolved.isNativePortrait)
    }

    @Test
    fun landscapeTvVertical270UsesVerticalLayoutAnd270Rotation() {
        val resolved = resolveOrientation(DisplayOrientation.VERTICAL_270_CCW, 1920, 1080)
        assertTrue(resolved.useVerticalLayout)
        assertEquals(270f, resolved.canvasRotationDegrees, 0.001f)
        assertFalse(resolved.isNativePortrait)
    }

    @Test
    fun nativePortraitDisplayAvoidsDoubleRotationInVerticalModes() {
        val resolved90 = resolveOrientation(DisplayOrientation.VERTICAL_90_CW, 1080, 1920)
        assertTrue(resolved90.useVerticalLayout)
        assertEquals(0f, resolved90.canvasRotationDegrees, 0.001f)
        assertTrue(resolved90.isNativePortrait)

        val resolved270 = resolveOrientation(DisplayOrientation.VERTICAL_270_CCW, 1080, 1920)
        assertTrue(resolved270.useVerticalLayout)
        assertEquals(0f, resolved270.canvasRotationDegrees, 0.001f)
        assertTrue(resolved270.isNativePortrait)
    }

    @Test
    fun nativePortraitDisplayRotatesWhenHorizontalExplicitlySelected() {
        val resolved = resolveOrientation(DisplayOrientation.HORIZONTAL_0, 1080, 1920)
        assertFalse(resolved.useVerticalLayout)
        assertEquals(90f, resolved.canvasRotationDegrees, 0.001f)
        assertTrue(resolved.isNativePortrait)
    }

    @Test
    fun nextCyclesThroughAllOrientations() {
        assertEquals(DisplayOrientation.VERTICAL_90_CW, DisplayOrientation.HORIZONTAL_0.next())
        assertEquals(DisplayOrientation.VERTICAL_270_CCW, DisplayOrientation.VERTICAL_90_CW.next())
        assertEquals(DisplayOrientation.HORIZONTAL_0, DisplayOrientation.VERTICAL_270_CCW.next())
    }
}
