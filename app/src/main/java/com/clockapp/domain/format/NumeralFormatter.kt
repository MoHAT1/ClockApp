package com.clockapp.domain.format

import com.clockapp.domain.hijri.ShiaHijriDate
import com.clockapp.domain.model.NumeralScript
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

data class FormattedClockParts(
    val hour: String,
    val minute: String,
    val second: String,
    val periodAr: String?
)

object NumeralFormatter {
    private val easternDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    fun format(input: String, script: NumeralScript): String {
        if (input.isEmpty()) return input
        val out = StringBuilder(input.length)
        for (ch in input) {
            val digitValue = toDigitValue(ch)
            if (digitValue != null) {
                out.append(
                    when (script) {
                        NumeralScript.EASTERN_ARABIC -> easternDigits[digitValue]
                        NumeralScript.WESTERN -> ('0'.code + digitValue).toChar()
                    }
                )
            } else {
                out.append(ch)
            }
        }
        return out.toString()
    }

    fun formatInt(value: Int, script: NumeralScript, minDigits: Int = 1): String {
        val isNegative = value < 0
        val absStr = kotlin.math.abs(value.toLong()).toString().padStart(minDigits.coerceAtLeast(1), '0')
        val formatted = format(absStr, script)
        return if (isNegative) "-$formatted" else formatted
    }

    fun formatClockParts(
        time: LocalTime,
        use24Hour: Boolean,
        script: NumeralScript
    ): FormattedClockParts {
        val displayHour = if (use24Hour) {
            time.hour
        } else {
            val mod = time.hour % 12
            if (mod == 0) 12 else mod
        }
        return FormattedClockParts(
            hour = formatInt(displayHour, script, minDigits = 2),
            minute = formatInt(time.minute, script, minDigits = 2),
            second = formatInt(time.second, script, minDigits = 2),
            periodAr = if (use24Hour) null else if (time.hour < 12) "ص" else "م"
        )
    }

    fun formatHourMinute(hour: Int, minute: Int, script: NumeralScript): String {
        val hh = formatInt(hour.coerceIn(0, 23), script, minDigits = 2)
        val mm = formatInt(minute.coerceIn(0, 59), script, minDigits = 2)
        return "$hh:$mm"
    }

    fun formatCountdown(duration: Duration, script: NumeralScript): String {
        val totalSeconds = duration.seconds.coerceAtLeast(0L)
        val hours = (totalSeconds / 3600L).toInt()
        val minutes = ((totalSeconds % 3600L) / 60L).toInt()
        val seconds = (totalSeconds % 60L).toInt()
        val hh = formatInt(hours, script, minDigits = 2)
        val mm = formatInt(minutes, script, minDigits = 2)
        val ss = formatInt(seconds, script, minDigits = 2)
        return "$hh:$mm:$ss"
    }

    fun formatMilestoneTime(
        time: ZonedDateTime,
        use24Hour: Boolean,
        script: NumeralScript
    ): String {
        val parts = formatClockParts(time.toLocalTime(), use24Hour, script)
        return if (parts.periodAr != null) {
            "${parts.hour}:${parts.minute} ${parts.periodAr}"
        } else {
            "${parts.hour}:${parts.minute}"
        }
    }

    fun formatHijriDate(hijri: ShiaHijriDate, script: NumeralScript): String =
        format("${hijri.weekdayAr} ${hijri.day} ${hijri.monthNameAr} ${hijri.year} هـ", script)

    private fun toDigitValue(ch: Char): Int? = when (ch) {
        in '0'..'9' -> ch - '0'
        in '\u0660'..'\u0669' -> ch - '\u0660'
        in '\u06F0'..'\u06F9' -> ch - '\u06F0'
        else -> null
    }
}
