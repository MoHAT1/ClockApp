package com.clockapp.domain.city

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CityCatalogTest {

    @Test
    fun allCitiesHaveUniqueIdsValidCoordinatesAndValidTimezones() {
        val ids = CityCatalog.allCities.map { it.id }
        assertEqualsUnique(ids)
        assertTrue(CityCatalog.allCities.size >= 40)

        for (city in CityCatalog.allCities) {
            assertNotNull(city.coordinates)
            assertNotNull(city.zoneId)
            assertFalse(city.nameAr.isBlank())
            assertFalse(city.countryAr.isBlank())
        }
    }

    @Test
    fun searchNormalizesArabicHamzaAndTaaMarbuta() {
        assertTrue(CityCatalog.search("نجف").any { it.id == "iq_najaf" })
        assertTrue(CityCatalog.search("احساء").any { it.id == "sa_alahsa" })
        assertTrue(CityCatalog.search("كربلاء").any { it.id == "iq_karbala" })
        assertTrue(CityCatalog.search("القطيف").any { it.id == "sa_qatif" })
        assertTrue(CityCatalog.search("لندن").any { it.id == "gb_london" })
        assertTrue(CityCatalog.search("العراق").size >= 10)
    }

    @Test
    fun saudiArabiaComesFirstThenTheGulf_andIranIsNotListed() {
        assertEquals(
            listOf("السعودية", "البحرين", "الكويت", "قطر", "الإمارات", "عُمان"),
            CityCatalog.countryFilterGroups.take(6)
        )
        assertEquals("sa_alahsa", CityCatalog.defaultCity.id)
        assertEquals(CityCatalog.defaultCity, CityCatalog.citiesForCountryGroup("السعودية").first())
        assertTrue(CityCatalog.countryFilterGroups.all { CityCatalog.citiesForCountryGroup(it).isNotEmpty() })
        assertTrue(CityCatalog.allCities.none { it.id.startsWith("ir_") || it.countryAr == "إيران" })
        assertFalse("إيران" in CityCatalog.countryFilterGroups)
    }

    private fun assertEqualsUnique(ids: List<String>) {
        assertTrue("Duplicate city IDs found", ids.size == ids.toSet().size)
    }
}
