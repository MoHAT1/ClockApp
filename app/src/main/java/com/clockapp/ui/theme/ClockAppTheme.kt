package com.clockapp.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.darkColorScheme as tvDarkColorScheme
import androidx.tv.material3.lightColorScheme as tvLightColorScheme
import com.clockapp.domain.hijri.OccasionTone
import com.clockapp.domain.model.ThemePaletteId

@Immutable
data class ClockPalette(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val onBackground: Color,
    val onSurfaceMuted: Color,
    val accent: Color,
    val secondaryAccent: Color,
    val occasionBadgeBg: Color,
    val occasionBadgeText: Color,
    /** True when text is dark on a light background. */
    val isLight: Boolean = false
) {
    /** Card fill tinted with [tint]; solid, so the sky behind never weakens the text on it. */
    fun highlightFill(tint: Color): Color = tint.copy(alpha = 0.16f).compositeOver(surface)
}

@Immutable
data class ClockTypography(
    val tabularDigits: TextStyle = TextStyle(fontFeatureSettings = "tnum"),
    val screenTitle: TextStyle = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold),
    val sectionTitle: TextStyle = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.Bold),
    val bodyPrimary: TextStyle = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Normal),
    val bodySecondary: TextStyle = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Normal),
    val readerBody: TextStyle = TextStyle(fontSize = 28.sp, lineHeight = 48.sp)
)

object ClockPalettes {
    val MidnightGold = ClockPalette(
        background = Color(0xFF070B14),
        surface = Color(0xFF101829),
        surfaceElevated = Color(0xFF18243C),
        border = Color(0xFF283654),
        onBackground = Color(0xFFF4F1EA),
        onSurfaceMuted = Color(0xFFA4ADBC),
        accent = Color(0xFFD9B15F),
        secondaryAccent = Color(0xFF1F9D78),
        occasionBadgeBg = Color(0xFF1B253A),
        occasionBadgeText = Color(0xFFE7C983)
    )

    val NajafEmerald = ClockPalette(
        background = Color(0xFF050E0C),
        surface = Color(0xFF0D1D19),
        surfaceElevated = Color(0xFF152C26),
        border = Color(0xFF22423A),
        onBackground = Color(0xFFF2F5F2),
        onSurfaceMuted = Color(0xFF9EB5AE),
        accent = Color(0xFF28B98B),
        secondaryAccent = Color(0xFFDFB864),
        occasionBadgeBg = Color(0xFF132E26),
        occasionBadgeText = Color(0xFF6AE0B9)
    )

    val PureObsidian = ClockPalette(
        background = Color(0xFF000000),
        surface = Color(0xFF0C0F14),
        surfaceElevated = Color(0xFF161B24),
        border = Color(0xFF272F3E),
        onBackground = Color(0xFFF5F3EE),
        onSurfaceMuted = Color(0xFF9CA3AF),
        accent = Color(0xFFD6B87A),
        secondaryAccent = Color(0xFF2A9D8F),
        occasionBadgeBg = Color(0xFF171B22),
        occasionBadgeText = Color(0xFFE5CE9A)
    )

    fun baseFor(id: ThemePaletteId): ClockPalette = when (id) {
        // Shown only until the day's schedule is ready; after that the colors come from DynamicSky.
        ThemePaletteId.DYNAMIC_SKY,
        ThemePaletteId.MIDNIGHT_GOLD -> MidnightGold
        ThemePaletteId.NAJAF_EMERALD -> NajafEmerald
        ThemePaletteId.PURE_OBSIDIAN -> PureObsidian
    }

    /**
     * Applies optional occasion-aware accent tinting (celebration emerald/gold vs.
     * dignified mourning crimson/silver) while keeping the OLED-friendly dark base intact.
     */
    fun resolve(
        paletteId: ThemePaletteId,
        occasionTone: OccasionTone,
        occasionTintEnabled: Boolean
    ): ClockPalette {
        val base = baseFor(paletteId)
        if (!occasionTintEnabled) return base
        return when (occasionTone) {
            OccasionTone.CELEBRATION -> withOccasionTone(base, occasionTone)
            OccasionTone.MOURNING -> withOccasionTone(base, occasionTone).copy(
                background = Color(0xFF080507),
                surface = Color(0xFF140C10),
                surfaceElevated = Color(0xFF1E1217)
            )
            OccasionTone.NEUTRAL -> base
        }
    }

    /** Occasion accents only, leaving the background and text colors of [base] alone. */
    fun withOccasionTone(base: ClockPalette, tone: OccasionTone): ClockPalette = when (tone) {
        OccasionTone.CELEBRATION -> if (base.isLight) {
            base.copy(
                accent = Color(0xFF0A6148),
                secondaryAccent = Color(0xFF7A4A00),
                border = Color(0xFF8CC4AE),
                occasionBadgeBg = Color(0xFFDDF3E8),
                occasionBadgeText = Color(0xFF0A5A43)
            )
        } else {
            base.copy(
                accent = Color(0xFFE2BD68),
                secondaryAccent = Color(0xFF1FA37B),
                border = Color(0xFF2B5648),
                occasionBadgeBg = Color(0xFF133329),
                occasionBadgeText = Color(0xFFE8CA7F)
            )
        }
        OccasionTone.MOURNING -> if (base.isLight) {
            base.copy(
                accent = Color(0xFF8C1C2C),
                secondaryAccent = Color(0xFF4A4F57),
                border = Color(0xFFC79AA1),
                occasionBadgeBg = Color(0xFFF3DDE0),
                occasionBadgeText = Color(0xFF7A1524)
            )
        } else {
            base.copy(
                border = Color(0xFF4A1E28),
                accent = Color(0xFFC2414E),
                secondaryAccent = Color(0xFFB5BDC8),
                occasionBadgeBg = Color(0xFF2B1016),
                occasionBadgeText = Color(0xFFF0B4BC)
            )
        }
        OccasionTone.NEUTRAL -> base
    }
}

val LocalClockPalette = staticCompositionLocalOf { ClockPalettes.MidnightGold }
val LocalClockTypography = staticCompositionLocalOf { ClockTypography() }

@Composable
fun ClockAppTheme(
    palette: ClockPalette = ClockPalettes.MidnightGold,
    typography: ClockTypography = ClockTypography(),
    content: @Composable () -> Unit
) {
    val m3Defaults = if (palette.isLight) lightColorScheme() else darkColorScheme()
    val m3ColorScheme = m3Defaults.copy(
        primary = palette.accent,
        secondary = palette.secondaryAccent,
        background = palette.background,
        surface = palette.surface,
        surfaceVariant = palette.surfaceElevated,
        onBackground = palette.onBackground,
        onSurface = palette.onBackground,
        onSurfaceVariant = palette.onSurfaceMuted,
        onPrimary = palette.background
    )

    val tvDefaults = if (palette.isLight) tvLightColorScheme() else tvDarkColorScheme()
    val tvColorScheme = tvDefaults.copy(
        primary = palette.accent,
        onPrimary = palette.background,
        primaryContainer = palette.surfaceElevated,
        onPrimaryContainer = palette.onBackground,
        secondary = palette.secondaryAccent,
        onSecondary = palette.background,
        background = palette.background,
        onBackground = palette.onBackground,
        surface = palette.surface,
        onSurface = palette.onBackground,
        surfaceVariant = palette.surfaceElevated,
        onSurfaceVariant = palette.onSurfaceMuted,
        border = palette.border
    )

    CompositionLocalProvider(
        LocalClockPalette provides palette,
        LocalClockTypography provides typography,
        LocalLayoutDirection provides LayoutDirection.Rtl
    ) {
        TvMaterialTheme(colorScheme = tvColorScheme) {
            MaterialTheme(
                colorScheme = m3ColorScheme,
                content = content
            )
        }
    }
}
