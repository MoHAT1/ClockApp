package com.clockapp.domain.hijri

import com.clockapp.domain.prayer.GeoCoordinates
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime

data class ShiaHijriDate(
    val year: Int,
    val month: Int,
    val day: Int,
    val monthLength: Int,
    val monthNameAr: String,
    val weekdayAr: String
) {
    val isRamadan: Boolean get() = month == 9
    val isMuharramAshuraPeriod: Boolean get() = month == 1 && day in 1..10
}

data class LiturgicalContext(
    val civilHijriDate: ShiaHijriDate,
    val isLiturgicalNight: Boolean,
    val liturgicalWeekday: DayOfWeek,
    val nightPreviewHijriDate: ShiaHijriDate?,
    val upcomingNightIsRamadan: Boolean,
    val daytimeOccasions: List<ReligiousOccasion>,
    val eveningPreviewOccasions: List<ReligiousOccasion>,
    val activeVisualTone: OccasionTone,
    val showRamadanImsak: Boolean
) {
    val eveningPreviewLabelsAr: List<String>
        get() = eveningPreviewOccasions.mapNotNull { occasion ->
            occasion.nightPreviewTitleAr?.let { "الليلة: $it" }
        }
}

/**
 * Offline Hijri calendar and Liturgical Night resolver implementing ADR-0003, with month starts
 * from naked-eye crescent visibility ([CrescentCalendar], ADR-0006):
 * - Displayed Hijri Date and daytime Religious Occasions advance at 12:00 AM local midnight.
 * - Between Maghrib and 11:59:59 PM (Liturgical Night), evening Scheduled Du'as follow the
 *   incoming Islamic weekday and major night occasions surface a "الليلة:" preview label
 *   without advancing the displayed Hijri Date.
 */
object HijriCalendarEngine {

    const val MIN_OFFSET_DAYS = -2
    const val MAX_OFFSET_DAYS = 2

    private val hijriMonthsAr = arrayOf(
        "محرم",
        "صفر",
        "ربيع الأول",
        "ربيع الثاني",
        "جمادى الأولى",
        "جمادى الآخرة",
        "رجب",
        "شعبان",
        "رمضان",
        "شوال",
        "ذو القعدة",
        "ذو الحجة"
    )

    fun weekdayNameAr(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
        DayOfWeek.SATURDAY -> "السبت"
        DayOfWeek.SUNDAY -> "الأحد"
        DayOfWeek.MONDAY -> "الاثنين"
        DayOfWeek.TUESDAY -> "الثلاثاء"
        DayOfWeek.WEDNESDAY -> "الأربعاء"
        DayOfWeek.THURSDAY -> "الخميس"
        DayOfWeek.FRIDAY -> "الجمعة"
    }

    fun gregorianMonthNameAr(month: Int): String = when (month) {
        1 -> "كانون الثاني"
        2 -> "شباط"
        3 -> "آذار"
        4 -> "نيسان"
        5 -> "أيار"
        6 -> "حزيران"
        7 -> "تموز"
        8 -> "آب"
        9 -> "أيلول"
        10 -> "تشرين الأول"
        11 -> "تشرين الثاني"
        12 -> "كانون الأول"
        else -> ""
    }

    fun toShiaHijriDate(
        civilDate: LocalDate,
        hijriOffsetDays: Int = 0,
        coordinates: GeoCoordinates = CrescentCalendar.NAJAF
    ): ShiaHijriDate {
        val clampedOffset = hijriOffsetDays.coerceIn(MIN_OFFSET_DAYS, MAX_OFFSET_DAYS)
        val shiftedDate = civilDate.plusDays(clampedOffset.toLong())
        val lunarDay = CrescentCalendar.lunarDayOf(shiftedDate, coordinates)
        return ShiaHijriDate(
            year = lunarDay.year,
            month = lunarDay.month,
            day = lunarDay.day,
            monthLength = lunarDay.monthLength,
            monthNameAr = hijriMonthsAr[lunarDay.month - 1],
            weekdayAr = weekdayNameAr(civilDate.dayOfWeek)
        )
    }

    fun resolveContext(
        now: ZonedDateTime,
        todayMaghrib: ZonedDateTime,
        hijriOffsetDays: Int = 0,
        coordinates: GeoCoordinates = CrescentCalendar.NAJAF
    ): LiturgicalContext {
        val civilDate = now.toLocalDate()
        val civilHijri = toShiaHijriDate(civilDate, hijriOffsetDays, coordinates)
        val isLiturgicalNight = !now.isBefore(todayMaghrib)
        val liturgicalWeekday = if (isLiturgicalNight) civilDate.dayOfWeek.plus(1) else civilDate.dayOfWeek

        val daytimeOccasions = ShiaOccasionsCatalog.occasionsFor(
            hijriMonth = civilHijri.month,
            hijriDay = civilHijri.day,
            monthLength = civilHijri.monthLength
        )

        val nextCivilHijri = toShiaHijriDate(civilDate.plusDays(1), hijriOffsetDays, coordinates)
        val nightPreviewHijri = if (isLiturgicalNight) nextCivilHijri else null

        val eveningPreviewOccasions = if (nightPreviewHijri != null) {
            ShiaOccasionsCatalog.nightPreviewOccasionsFor(
                hijriMonth = nightPreviewHijri.month,
                hijriDay = nightPreviewHijri.day,
                monthLength = nightPreviewHijri.monthLength
            )
        } else {
            emptyList()
        }

        val activeVisualTone = resolveVisualTone(civilHijri, daytimeOccasions, eveningPreviewOccasions)
        val showRamadanImsak = civilHijri.isRamadan || (nightPreviewHijri?.isRamadan == true)

        return LiturgicalContext(
            civilHijriDate = civilHijri,
            isLiturgicalNight = isLiturgicalNight,
            liturgicalWeekday = liturgicalWeekday,
            nightPreviewHijriDate = nightPreviewHijri,
            upcomingNightIsRamadan = nextCivilHijri.isRamadan,
            daytimeOccasions = daytimeOccasions,
            eveningPreviewOccasions = eveningPreviewOccasions,
            activeVisualTone = activeVisualTone,
            showRamadanImsak = showRamadanImsak
        )
    }

    private fun resolveVisualTone(
        civilHijri: ShiaHijriDate,
        daytimeOccasions: List<ReligiousOccasion>,
        eveningPreviewOccasions: List<ReligiousOccasion>
    ): OccasionTone {
        if (civilHijri.isMuharramAshuraPeriod) return OccasionTone.MOURNING
        if (daytimeOccasions.any { it.tone == OccasionTone.MOURNING }) return OccasionTone.MOURNING
        if (eveningPreviewOccasions.any { it.tone == OccasionTone.MOURNING }) return OccasionTone.MOURNING
        if (daytimeOccasions.any { it.tone == OccasionTone.CELEBRATION }) return OccasionTone.CELEBRATION
        if (eveningPreviewOccasions.any { it.tone == OccasionTone.CELEBRATION }) return OccasionTone.CELEBRATION
        return OccasionTone.NEUTRAL
    }
}
