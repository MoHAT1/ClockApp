package com.clockapp.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.clockapp.domain.hijri.OccasionTone
import com.clockapp.domain.prayer.DailyPrayerSchedule
import com.clockapp.domain.prayer.PrayerMilestone
import java.time.Duration
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.sin

@Immutable
data class SkyColors(
    val top: Color,
    val middle: Color,
    val horizon: Color,
    val ground: Color,
    /** Light around the Sun's place on the horizon; transparent when there is none. */
    val glow: Color,
    val sun: Color,
    /** 0 = no stars, 1 = full night. */
    val stars: Float
)

/**
 * One moment of the dynamic theme: the sky, the Sun's place in it, and the palette readable on top.
 */
@Immutable
data class SkyScene(
    val palette: ClockPalette,
    val sky: SkyColors,
    /** 0 at sunrise, 1 at sunset. */
    val sunProgress: Float,
    /** 0 on the horizon, 1 at its highest; null while the Sun is down. */
    val sunHeight: Float?
)

/**
 * Colors the app like the sky outside, using the day's own Prayer Milestones rather than clock hours,
 * so the theme stays right in every city and season.
 *
 * The Sun is drawn only between Sunrise and Sunset. Dawn and dusk show its glow alone, because a Sun
 * on screen before Sunrise would suggest that the time of Fajr had already ended.
 */
object DynamicSky {

    private class Look(val palette: ClockPalette, val sky: SkyColors)

    private class Keyframe(val at: ZonedDateTime, val look: Look)

    fun sceneAt(now: ZonedDateTime, schedules: List<DailyPrayerSchedule>): SkyScene {
        require(schedules.isNotEmpty()) { "At least one day's schedule is needed" }
        val look = lookAt(now, schedules)

        val day = schedules.minBy { Duration.between(it.timeOf(PrayerMilestone.DHUHR), now).abs() }
        val sunrise = day.timeOf(PrayerMilestone.SUNRISE)
        val sunset = day.timeOf(PrayerMilestone.SUNSET)
        val progress = fraction(sunrise, sunset, now)
        val isUp = !now.isBefore(sunrise) && now.isBefore(sunset)
        return SkyScene(
            palette = look.palette,
            sky = look.sky,
            sunProgress = progress,
            sunHeight = if (isUp) sin(PI * progress).toFloat().coerceAtLeast(0f) else null
        )
    }

    private fun lookAt(now: ZonedDateTime, schedules: List<DailyPrayerSchedule>): Look {
        val frames = schedules.flatMap(::keyframesOf).sortedBy { it.at }
        val previous = frames.lastOrNull { !it.at.isAfter(now) } ?: return frames.first().look
        val next = frames.firstOrNull { it.at.isAfter(now) } ?: return previous.look
        // Dark text on a light sky and light text on a dark sky cannot be blended without passing
        // through an unreadable middle, so the look switches there and the UI fades it quickly.
        if (previous.look.palette.isLight != next.look.palette.isLight) return previous.look

        val t = fraction(previous.at, next.at, now)
        return Look(
            palette = lerp(previous.look.palette, next.look.palette, t),
            sky = lerp(previous.look.sky, next.look.sky, t)
        )
    }

    private fun keyframesOf(day: DailyPrayerSchedule): List<Keyframe> {
        val fajr = day.timeOf(PrayerMilestone.FAJR)
        val sunrise = day.timeOf(PrayerMilestone.SUNRISE)
        val sunset = day.timeOf(PrayerMilestone.SUNSET)
        val maghrib = day.timeOf(PrayerMilestone.MAGHRIB)
        val dawn = Duration.between(fajr, sunrise)
        val daylight = Duration.between(sunrise, sunset)

        fun Duration.portion(share: Double): Duration = Duration.ofSeconds((seconds * share).toLong())

        return listOf(
            Keyframe(fajr.minusMinutes(NIGHT_ENDS_BEFORE_FAJR_MINUTES), Night),
            Keyframe(fajr, FirstLight),
            Keyframe(fajr.plus(dawn.portion(0.6)), Dawn),
            Keyframe(sunrise, Sunrise),
            Keyframe(sunrise.plus(daylight.portion(0.04)), EarlyMorning),
            Keyframe(sunrise.plus(daylight.portion(0.16)), Morning),
            Keyframe(day.timeOf(PrayerMilestone.DHUHR), Noon),
            Keyframe(sunset.minus(daylight.portion(0.25)), Afternoon),
            Keyframe(sunset.minus(daylight.portion(0.09)), GoldenHour),
            Keyframe(sunset.minus(daylight.portion(0.03)), LowSun),
            Keyframe(sunset, Sunset),
            Keyframe(maghrib, Dusk),
            Keyframe(maghrib.plusMinutes(NIGHT_AFTER_MAGHRIB_MINUTES), Night)
        )
    }

    private fun fraction(from: ZonedDateTime, to: ZonedDateTime, now: ZonedDateTime): Float {
        val total = Duration.between(from, to).toMillis()
        if (total <= 0L) return 1f
        return (Duration.between(from, now).toMillis().toFloat() / total).coerceIn(0f, 1f)
    }

    private const val NIGHT_ENDS_BEFORE_FAJR_MINUTES = 10L
    private const val NIGHT_AFTER_MAGHRIB_MINUTES = 50L

    // --- Dark looks: light text ---

    private val Night = Look(
        palette = ClockPalettes.MidnightGold,
        sky = SkyColors(
            top = Color(0xFF04070F),
            middle = Color(0xFF070B14),
            horizon = Color(0xFF0E1730),
            ground = Color(0xFF03050B),
            glow = Color(0x00324A7A),
            sun = Color(0xFFFFB45E),
            stars = 1f
        )
    )

    private val FirstLight = Look(
        palette = ClockPalettes.MidnightGold.copy(
            background = Color(0xFF111A38),
            surface = Color(0xFF18234A),
            surfaceElevated = Color(0xFF212E5C),
            border = Color(0xFF3A4A80),
            onSurfaceMuted = Color(0xFFB4BEDA),
            accent = Color(0xFFF0C27A),
            secondaryAccent = Color(0xFF8FC7E8),
            occasionBadgeBg = Color(0xFF222E5A),
            occasionBadgeText = Color(0xFFF3D49A)
        ),
        sky = SkyColors(
            top = Color(0xFF0A1027),
            middle = Color(0xFF162149),
            horizon = Color(0xFF3B477F),
            ground = Color(0xFF070B1A),
            glow = Color(0x8C7F9BE0),
            sun = Color(0xFFFFB45E),
            stars = 0.65f
        )
    )

    private val Dawn = Look(
        palette = ClockPalettes.MidnightGold.copy(
            background = Color(0xFF241F4A),
            surface = Color(0xFF2A2350),
            surfaceElevated = Color(0xFF382D62),
            border = Color(0xFF5E4E8C),
            onBackground = Color(0xFFFFF4EC),
            onSurfaceMuted = Color(0xFFD5C8E2),
            accent = Color(0xFFFFC78A),
            secondaryAccent = Color(0xFFFFA9A0),
            occasionBadgeBg = Color(0xFF3B2E62),
            occasionBadgeText = Color(0xFFFFD9AE)
        ),
        sky = SkyColors(
            top = Color(0xFF1A1C48),
            middle = Color(0xFF3F2F68),
            horizon = Color(0xFF93466A),
            ground = Color(0xFF140F2A),
            glow = Color(0xB3FF9A6B),
            sun = Color(0xFFFFB45E),
            stars = 0.2f
        )
    )

    private val Sunrise = Look(
        palette = ClockPalettes.MidnightGold.copy(
            background = Color(0xFF33264F),
            surface = Color(0xFF3A2A55),
            surfaceElevated = Color(0xFF4A3464),
            border = Color(0xFF80588A),
            onBackground = Color(0xFFFFF6EE),
            onSurfaceMuted = Color(0xFFE6D6E4),
            accent = Color(0xFFFFCF8F),
            secondaryAccent = Color(0xFFFFB9A6),
            occasionBadgeBg = Color(0xFF4C3465),
            occasionBadgeText = Color(0xFFFFDFB6)
        ),
        sky = SkyColors(
            top = Color(0xFF2C3269),
            middle = Color(0xFF64416F),
            horizon = Color(0xFFAC5055),
            ground = Color(0xFF22163A),
            glow = Color(0xE6FFB066),
            sun = Color(0xFFFFC46B),
            stars = 0f
        )
    )

    private val LowSun = Look(
        palette = ClockPalettes.MidnightGold.copy(
            background = Color(0xFF3A2440),
            surface = Color(0xFF402843),
            surfaceElevated = Color(0xFF54324C),
            border = Color(0xFF8E5560),
            onBackground = Color(0xFFFFF5EA),
            onSurfaceMuted = Color(0xFFEAD6D6),
            accent = Color(0xFFFFCB84),
            secondaryAccent = Color(0xFFFFC6B0),
            occasionBadgeBg = Color(0xFF55324C),
            occasionBadgeText = Color(0xFFFFDDB0)
        ),
        sky = SkyColors(
            top = Color(0xFF3A3A6C),
            middle = Color(0xFF75456A),
            horizon = Color(0xFFB2523F),
            ground = Color(0xFF26142A),
            glow = Color(0xE6FFA24F),
            sun = Color(0xFFFFB24A),
            stars = 0f
        )
    )

    private val Sunset = Look(
        palette = ClockPalettes.MidnightGold.copy(
            background = Color(0xFF2E1C38),
            surface = Color(0xFF351F3D),
            surfaceElevated = Color(0xFF472846),
            border = Color(0xFF7C4557),
            onBackground = Color(0xFFFFF3E8),
            onSurfaceMuted = Color(0xFFE2CBD0),
            accent = Color(0xFFFFBE78),
            secondaryAccent = Color(0xFFFFB3A0),
            occasionBadgeBg = Color(0xFF482846),
            occasionBadgeText = Color(0xFFFFD3A2)
        ),
        sky = SkyColors(
            top = Color(0xFF26264F),
            middle = Color(0xFF5B3159),
            horizon = Color(0xFFA83F38),
            ground = Color(0xFF1C0E20),
            glow = Color(0xD9FF7A3D),
            sun = Color(0xFFFF9A40),
            stars = 0f
        )
    )

    private val Dusk = Look(
        palette = ClockPalettes.MidnightGold.copy(
            background = Color(0xFF171530),
            surface = Color(0xFF1E1A3A),
            surfaceElevated = Color(0xFF2A234C),
            border = Color(0xFF4A3D70),
            onBackground = Color(0xFFF8F0EA),
            onSurfaceMuted = Color(0xFFC3B9D2),
            accent = Color(0xFFF2B878),
            secondaryAccent = Color(0xFFC9A2DC),
            occasionBadgeBg = Color(0xFF2C254E),
            occasionBadgeText = Color(0xFFF5CF9C)
        ),
        sky = SkyColors(
            top = Color(0xFF0F1230),
            middle = Color(0xFF2A2150),
            horizon = Color(0xFF633058),
            ground = Color(0xFF0B0818),
            glow = Color(0x80C8506A),
            sun = Color(0xFFFF9A40),
            stars = 0.3f
        )
    )

    // --- Light looks: dark text ---

    private val EarlyMorning = Look(
        palette = ClockPalette(
            background = Color(0xFFF3E9E4),
            surface = Color(0xFFFFFAF5),
            surfaceElevated = Color(0xFFFFF1E2),
            border = Color(0xFFE3C6AE),
            onBackground = Color(0xFF2A2140),
            onSurfaceMuted = Color(0xFF504561),
            accent = Color(0xFF9A4310),
            secondaryAccent = Color(0xFF8A3E63),
            occasionBadgeBg = Color(0xFFFFE6CC),
            occasionBadgeText = Color(0xFF7A3408),
            isLight = true
        ),
        sky = SkyColors(
            top = Color(0xFFB9CDEB),
            middle = Color(0xFFEBD9DE),
            horizon = Color(0xFFFFDDB8),
            ground = Color(0xFFDDBE9E),
            glow = Color(0xE6FFE3A8),
            sun = Color(0xFFFFF0BE),
            stars = 0f
        )
    )

    private val Morning = Look(
        palette = ClockPalette(
            background = Color(0xFFE2EFF9),
            surface = Color(0xFFF9FCFF),
            surfaceElevated = Color(0xFFEAF4FC),
            border = Color(0xFFB3D0E6),
            onBackground = Color(0xFF14263C),
            onSurfaceMuted = Color(0xFF41566D),
            accent = Color(0xFF8A4B00),
            secondaryAccent = Color(0xFF0B6150),
            occasionBadgeBg = Color(0xFFFFF0D2),
            occasionBadgeText = Color(0xFF6F3D00),
            isLight = true
        ),
        sky = SkyColors(
            top = Color(0xFFA5D0F3),
            middle = Color(0xFFCDE6F8),
            horizon = Color(0xFFF3F1E2),
            ground = Color(0xFFDCCBA6),
            glow = Color(0xB3FFF6D6),
            sun = Color(0xFFFFFAE0),
            stars = 0f
        )
    )

    private val Noon = Look(
        palette = ClockPalette(
            background = Color(0xFFE6F4FF),
            surface = Color(0xFFFFFFFF),
            surfaceElevated = Color(0xFFF1F9FF),
            border = Color(0xFFA9D2F0),
            onBackground = Color(0xFF0C2238),
            onSurfaceMuted = Color(0xFF38516A),
            accent = Color(0xFF804A00),
            secondaryAccent = Color(0xFF005F50),
            occasionBadgeBg = Color(0xFFFFF4D6),
            occasionBadgeText = Color(0xFF6A3E00),
            isLight = true
        ),
        sky = SkyColors(
            top = Color(0xFF8ECBFA),
            middle = Color(0xFFC0E4FD),
            horizon = Color(0xFFEFF9FF),
            ground = Color(0xFFE6D6AC),
            glow = Color(0x99FFFFFF),
            sun = Color(0xFFFFFDEB),
            stars = 0f
        )
    )

    private val Afternoon = Look(
        palette = ClockPalette(
            background = Color(0xFFF1F0E6),
            surface = Color(0xFFFFFDF7),
            surfaceElevated = Color(0xFFFFF6E3),
            border = Color(0xFFDCCBA0),
            onBackground = Color(0xFF26261F),
            onSurfaceMuted = Color(0xFF55503F),
            accent = Color(0xFF8A4600),
            secondaryAccent = Color(0xFF1E5D5A),
            occasionBadgeBg = Color(0xFFFFECC4),
            occasionBadgeText = Color(0xFF6E3900),
            isLight = true
        ),
        sky = SkyColors(
            top = Color(0xFFA6CEEA),
            middle = Color(0xFFDDE5DC),
            horizon = Color(0xFFFCE9BE),
            ground = Color(0xFFDDC190),
            glow = Color(0xCCFFF0B8),
            sun = Color(0xFFFFF6CC),
            stars = 0f
        )
    )

    private val GoldenHour = Look(
        palette = ClockPalette(
            background = Color(0xFFFBE8CC),
            surface = Color(0xFFFFF8EC),
            surfaceElevated = Color(0xFFFFEDD0),
            border = Color(0xFFE6BD85),
            onBackground = Color(0xFF33200F),
            onSurfaceMuted = Color(0xFF543C28),
            accent = Color(0xFF8F3A05),
            secondaryAccent = Color(0xFF7D2F4A),
            occasionBadgeBg = Color(0xFFFFDFB2),
            occasionBadgeText = Color(0xFF743004),
            isLight = true
        ),
        sky = SkyColors(
            top = Color(0xFFC3CBDD),
            middle = Color(0xFFF6D9B0),
            horizon = Color(0xFFFFC77A),
            ground = Color(0xFFE2B982),
            glow = Color(0xE6FFE08A),
            sun = Color(0xFFFFEFA6),
            stars = 0f
        )
    )
}

/** Applies occasion tinting to a scene; a mourning day also drains the color out of the sky. */
fun SkyScene.withOccasionTone(tone: OccasionTone, occasionTintEnabled: Boolean): SkyScene {
    if (!occasionTintEnabled || tone == OccasionTone.NEUTRAL) return this
    // The fixed dark palettes' occasion accents are too deep to read on a twilight sky.
    fun ClockPalette.readableOnSky(accent: Color, secondaryAccent: Color): ClockPalette =
        if (isLight) this else copy(accent = accent, secondaryAccent = secondaryAccent)

    if (tone != OccasionTone.MOURNING) {
        return copy(
            palette = ClockPalettes.withOccasionTone(palette, tone)
                .readableOnSky(accent = Color(0xFFF2D184), secondaryAccent = Color(0xFF8FE3C2))
        )
    }
    return copy(
        palette = ClockPalettes.withOccasionTone(
            palette.copy(
                background = palette.background.drained(),
                surface = palette.surface.drained(),
                surfaceElevated = palette.surfaceElevated.drained(),
                onBackground = palette.onBackground.drained(),
                onSurfaceMuted = palette.onSurfaceMuted.drained()
            ),
            tone
        ).readableOnSky(accent = Color(0xFFFFBCC3), secondaryAccent = Color(0xFFD5DAE2)),
        sky = sky.copy(
            top = sky.top.drained(),
            middle = sky.middle.drained(),
            horizon = sky.horizon.drained(),
            ground = sky.ground.drained(),
            glow = sky.glow.drained(),
            sun = sky.sun.drained()
        )
    )
}

/** Same brightness, little color left, so text contrast does not change. */
private fun Color.drained(): Color {
    val gray = Color(luminance(), luminance(), luminance(), 1f, ColorSpaces.LinearSrgb).convert(colorSpace)
    return lerp(this, gray.copy(alpha = alpha), 0.75f)
}

internal fun lerp(a: SkyColors, b: SkyColors, t: Float): SkyColors = SkyColors(
    top = lerp(a.top, b.top, t),
    middle = lerp(a.middle, b.middle, t),
    horizon = lerp(a.horizon, b.horizon, t),
    ground = lerp(a.ground, b.ground, t),
    glow = lerp(a.glow, b.glow, t),
    sun = lerp(a.sun, b.sun, t),
    stars = a.stars + (b.stars - a.stars) * t
)

internal fun lerp(a: ClockPalette, b: ClockPalette, t: Float): ClockPalette = ClockPalette(
    background = lerp(a.background, b.background, t),
    surface = lerp(a.surface, b.surface, t),
    surfaceElevated = lerp(a.surfaceElevated, b.surfaceElevated, t),
    border = lerp(a.border, b.border, t),
    onBackground = lerp(a.onBackground, b.onBackground, t),
    onSurfaceMuted = lerp(a.onSurfaceMuted, b.onSurfaceMuted, t),
    accent = lerp(a.accent, b.accent, t),
    secondaryAccent = lerp(a.secondaryAccent, b.secondaryAccent, t),
    occasionBadgeBg = lerp(a.occasionBadgeBg, b.occasionBadgeBg, t),
    occasionBadgeText = lerp(a.occasionBadgeText, b.occasionBadgeText, t),
    isLight = if (t < 0.5f) a.isLight else b.isLight
)
