package com.clockapp.ui.format

import org.junit.Assert.assertEquals
import org.junit.Test

class NumeralFormatterTest {

    @Test
    fun formatsWesternDigitsToEasternArabicPreservingArabicText() {
        val result = NumeralFormatter.format("المتبقي لأذان المغرب 01:24:09", NumeralScript.EASTERN_ARABIC)
        assertEquals("المتبقي لأذان المغرب ٠١:٢٤:٠٩", result)
    }

    @Test
    fun formatsEasternAndPersianDigitsToWestern() {
        val result = NumeralFormatter.format("١٩ رمضان ١٤٤٨ - ۱۲:۳۰", NumeralScript.WESTERN)
        assertEquals("19 رمضان 1448 - 12:30", result)
    }

    @Test
    fun formatsIntegersWithZeroPaddingAndNegativeSign() {
        assertEquals("٠٥", NumeralFormatter.formatInt(5, NumeralScript.EASTERN_ARABIC, minDigits = 2))
        assertEquals("05", NumeralFormatter.formatInt(5, NumeralScript.WESTERN, minDigits = 2))
        assertEquals("-٢", NumeralFormatter.formatInt(-2, NumeralScript.EASTERN_ARABIC))
        assertEquals("-2", NumeralFormatter.formatInt(-2, NumeralScript.WESTERN))
    }

    @Test
    fun handlesEmptyStringAndAllTenDigits() {
        assertEquals("", NumeralFormatter.format("", NumeralScript.EASTERN_ARABIC))
        assertEquals("٠١٢٣٤٥٦٧٨٩", NumeralFormatter.format("0123456789", NumeralScript.EASTERN_ARABIC))
        assertEquals("0123456789", NumeralFormatter.format("٠١٢٣٤٥٦٧٨٩", NumeralScript.WESTERN))
    }

    @Test
    fun formatHourMinuteAvoidsMixedScriptDigits() {
        assertEquals("23:00", NumeralFormatter.formatHourMinute(23, 0, NumeralScript.WESTERN))
        assertEquals("٢٣:٠٠", NumeralFormatter.formatHourMinute(23, 0, NumeralScript.EASTERN_ARABIC))
        assertEquals("05:09", NumeralFormatter.formatHourMinute(5, 9, NumeralScript.WESTERN))
        assertEquals("٠٥:٠٩", NumeralFormatter.formatHourMinute(5, 9, NumeralScript.EASTERN_ARABIC))
    }
}
