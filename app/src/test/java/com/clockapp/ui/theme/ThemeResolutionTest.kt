package com.clockapp.ui.theme

import com.clockapp.domain.hijri.OccasionTone
import com.clockapp.domain.model.ThemePaletteId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ThemeResolutionTest {

    @Test
    fun occasionTintDisabledAlwaysReturnsExactBasePalette() {
        for (id in ThemePaletteId.entries) {
            val base = ClockPalettes.baseFor(id)
            assertEquals(base, ClockPalettes.resolve(id, OccasionTone.CELEBRATION, occasionTintEnabled = false))
            assertEquals(base, ClockPalettes.resolve(id, OccasionTone.MOURNING, occasionTintEnabled = false))
            assertEquals(base, ClockPalettes.resolve(id, OccasionTone.NEUTRAL, occasionTintEnabled = false))
        }
    }

    @Test
    fun occasionTintEnabledDifferentiatesMourningAndCelebrationFromNeutral() {
        val neutral = ClockPalettes.resolve(ThemePaletteId.MIDNIGHT_GOLD, OccasionTone.NEUTRAL, true)
        val celebration = ClockPalettes.resolve(ThemePaletteId.MIDNIGHT_GOLD, OccasionTone.CELEBRATION, true)
        val mourning = ClockPalettes.resolve(ThemePaletteId.MIDNIGHT_GOLD, OccasionTone.MOURNING, true)

        assertNotEquals(neutral.accent, mourning.accent)
        assertNotEquals(celebration.accent, mourning.accent)
        assertNotEquals(celebration.occasionBadgeBg, mourning.occasionBadgeBg)
    }
}
