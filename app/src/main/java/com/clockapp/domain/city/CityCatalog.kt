package com.clockapp.domain.city

import com.clockapp.domain.prayer.GeoCoordinates
import java.time.ZoneId

data class City(
    val id: String,
    val nameAr: String,
    val countryAr: String,
    val latitude: Double,
    val longitude: Double,
    val timezoneId: String
) {
    val coordinates: GeoCoordinates get() = GeoCoordinates(latitude, longitude)
    val zoneId: ZoneId get() = ZoneId.of(timezoneId)
    val displayLabelAr: String get() = "$nameAr، $countryAr"
}

object CityCatalog {

    val defaultCity: City
        get() = allCities.first { it.id == "sa_alahsa" }

    val allCities: List<City> = listOf(
        // السعودية
        City("sa_alahsa", "الأحساء", "السعودية", 25.3833, 49.5833, "Asia/Riyadh"),
        City("sa_qatif", "القطيف", "السعودية", 26.5765, 50.0082, "Asia/Riyadh"),
        City("sa_dammam", "الدمام", "السعودية", 26.4207, 50.0888, "Asia/Riyadh"),
        City("sa_medina", "المدينة المنورة", "السعودية", 24.4672, 39.6111, "Asia/Riyadh"),
        City("sa_makkah", "مكة المكرمة", "السعودية", 21.4225, 39.8262, "Asia/Riyadh"),
        City("sa_riyadh", "الرياض", "السعودية", 24.7136, 46.6753, "Asia/Riyadh"),

        // دول الخليج
        City("bh_manama", "المنامة", "البحرين", 26.2285, 50.5860, "Asia/Bahrain"),
        City("bh_muharraq", "المحرق", "البحرين", 26.2572, 50.6119, "Asia/Bahrain"),
        City("kw_kuwait", "مدينة الكويت", "الكويت", 29.3759, 47.9774, "Asia/Kuwait"),
        City("qa_doha", "الدوحة", "قطر", 25.2854, 51.5310, "Asia/Qatar"),
        City("ae_dubai", "دبي", "الإمارات", 25.2048, 55.2708, "Asia/Dubai"),
        City("ae_abudhabi", "أبوظبي", "الإمارات", 24.4539, 54.3773, "Asia/Dubai"),
        City("om_muscat", "مسقط", "عُمان", 23.5880, 58.3829, "Asia/Muscat"),

        // العراق
        City("iq_najaf", "النجف الأشرف", "العراق", 31.9958, 44.3146, "Asia/Baghdad"),
        City("iq_karbala", "كربلاء المقدسة", "العراق", 32.6160, 44.0249, "Asia/Baghdad"),
        City("iq_baghdad", "بغداد", "العراق", 33.3152, 44.3661, "Asia/Baghdad"),
        City("iq_kadhimiya", "الكاظمية", "العراق", 33.3797, 44.3378, "Asia/Baghdad"),
        City("iq_samarra", "سامراء", "العراق", 34.1959, 43.8850, "Asia/Baghdad"),
        City("iq_basra", "البصرة", "العراق", 30.5085, 47.7804, "Asia/Baghdad"),
        City("iq_hillah", "الحلة", "العراق", 32.4637, 44.4196, "Asia/Baghdad"),
        City("iq_kut", "الكوت", "العراق", 32.5128, 45.8182, "Asia/Baghdad"),
        City("iq_amarah", "العمارة", "العراق", 31.8356, 47.1448, "Asia/Baghdad"),
        City("iq_nasiriyah", "الناصرية", "العراق", 31.0439, 46.2573, "Asia/Baghdad"),
        City("iq_diwaniyah", "الديوانية", "العراق", 31.9929, 44.9255, "Asia/Baghdad"),
        City("iq_kirkuk", "كركوك", "العراق", 35.4681, 44.3922, "Asia/Baghdad"),
        City("iq_mosul", "الموصل", "العراق", 36.3489, 43.1577, "Asia/Baghdad"),

        // لبنان وسوريا
        City("lb_beirut", "بيروت", "لبنان", 33.8938, 35.5018, "Asia/Beirut"),
        City("lb_tyre", "صور", "لبنان", 33.2705, 35.2038, "Asia/Beirut"),
        City("lb_nabatieh", "النبطية", "لبنان", 33.3779, 35.4836, "Asia/Beirut"),
        City("lb_baalbek", "بعلبك", "لبنان", 34.0047, 36.2110, "Asia/Beirut"),
        City("lb_sidon", "صيدا", "لبنان", 33.5571, 35.3729, "Asia/Beirut"),
        City("sy_damascus", "دمشق", "سوريا", 33.5138, 36.2765, "Asia/Damascus"),
        City("sy_aleppo", "حلب", "سوريا", 36.2021, 37.1343, "Asia/Damascus"),

        // مدن المهجر
        City("us_dearborn", "ديربورن", "الولايات المتحدة", 42.3223, -83.1763, "America/Detroit"),
        City("us_newyork", "نيويورك", "الولايات المتحدة", 40.7128, -74.0060, "America/New_York"),
        City("us_losangeles", "لوس أنجلوس", "الولايات المتحدة", 34.0522, -118.2437, "America/Los_Angeles"),
        City("ca_toronto", "تورونتو", "كندا", 43.6532, -79.3832, "America/Toronto"),
        City("gb_london", "لندن", "المملكة المتحدة", 51.5074, -0.1278, "Europe/London"),
        City("de_berlin", "برلين", "ألمانيا", 52.5200, 13.4050, "Europe/Berlin"),
        City("se_stockholm", "ستوكهولم", "السويد", 59.3293, 18.0686, "Europe/Stockholm"),
        City("au_sydney", "سيدني", "أستراليا", -33.8688, 151.2093, "Australia/Sydney"),
        City("au_melbourne", "ملبورن", "أستراليا", -37.8136, 144.9631, "Australia/Melbourne")
    )

    val countryFilterGroups: List<String> = listOf(
        "السعودية", "البحرين", "الكويت", "قطر", "الإمارات", "عُمان",
        "العراق", "لبنان", "سوريا", "المهجر", "الكل"
    )

    private val diasporaCountries: Set<String> = setOf(
        "الولايات المتحدة", "كندا", "المملكة المتحدة", "ألمانيا", "السويد", "أستراليا"
    )

    fun citiesForCountryGroup(group: String): List<City> = when (group) {
        "الكل" -> allCities
        "المهجر" -> allCities.filter { it.countryAr in diasporaCountries }
        else -> allCities.filter { it.countryAr == group }
    }

    fun findById(id: String): City? = allCities.firstOrNull { it.id == id }

    fun search(query: String): List<City> {
        val normalized = normalizeArabic(query)
        if (normalized.isEmpty()) return allCities
        return allCities.filter { city ->
            normalizeArabic(city.nameAr).contains(normalized) ||
                normalizeArabic(city.countryAr).contains(normalized) ||
                city.id.contains(normalized, ignoreCase = true)
        }
    }

    internal fun normalizeArabic(text: String): String =
        text.trim()
            .replace(Regex("[\u064B-\u065F\u0670]"), "") // strip Arabic diacritics
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
}
