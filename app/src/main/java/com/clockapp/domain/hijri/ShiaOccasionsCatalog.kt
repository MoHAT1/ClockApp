package com.clockapp.domain.hijri

enum class OccasionTone {
    CELEBRATION,
    MOURNING,
    NEUTRAL
}

data class ReligiousOccasion(
    val id: String,
    val month: Int,
    val day: Int,
    val titleAr: String,
    val tone: OccasionTone,
    val nightPreviewTitleAr: String? = null,
    val isLastDayOfMonth: Boolean = false
) {
    val hasNightPreview: Boolean get() = nightPreviewTitleAr != null

    fun matchesDate(hijriMonth: Int, hijriDay: Int, monthLength: Int): Boolean {
        if (month != hijriMonth) return false
        return if (isLastDayOfMonth) hijriDay == monthLength else day == hijriDay
    }
}

/**
 * Full annual Twelver Shia Religious Occasions dataset covering:
 * - Wiladah and Shahadah of all 14 Infallibles
 * - Dual Fatimiyyah narrations (13 Jumada I & 3 Jumada II) and dual Imam al-Hasan narrations
 * - Muharram/Ashura, Arba'een, Eids, Ghadir, Mubahalah, Mid-Sha'ban, Mab'ath, and Layali al-Qadr
 */
object ShiaOccasionsCatalog {

    val allOccasions: List<ReligiousOccasion> = listOf(
        // 1 - محرم
        ReligiousOccasion("muh_01", 1, 1, "رأس السنة الهجرية وبداية شهر محرم الحرام", OccasionTone.MOURNING),
        ReligiousOccasion("muh_02", 1, 2, "وصول الإمام الحسين (ع) إلى كربلاء", OccasionTone.MOURNING),
        ReligiousOccasion("muh_07", 1, 7, "منع الماء عن معسكر الإمام الحسين (ع)", OccasionTone.MOURNING),
        ReligiousOccasion("muh_09", 1, 9, "تاسوعاء الإمام الحسين (ع)", OccasionTone.MOURNING),
        ReligiousOccasion(
            id = "muh_10_ashura",
            month = 1,
            day = 10,
            titleAr = "عاشوراء — استشهاد الإمام الحسين (ع)",
            tone = OccasionTone.MOURNING,
            nightPreviewTitleAr = "ليلة العاشر من محرم (ليلة عاشوراء)"
        ),
        ReligiousOccasion("muh_25_sajjad", 1, 25, "استشهاد الإمام علي بن الحسين السجاد (ع)", OccasionTone.MOURNING),

        // 2 - صفر
        ReligiousOccasion("saf_07_hasan_1", 2, 7, "استشهاد الإمام الحسن المجتبى (ع) — الرواية الأولى", OccasionTone.MOURNING),
        ReligiousOccasion("saf_07_kadhim_birth", 2, 7, "ولادة الإمام موسى الكاظم (ع)", OccasionTone.CELEBRATION),
        ReligiousOccasion("saf_20_arbaeen", 2, 20, "أربعين الإمام الحسين (ع)", OccasionTone.MOURNING),
        ReligiousOccasion(
            id = "saf_28_prophet_hasan",
            month = 2,
            day = 28,
            titleAr = "وفاة النبي الأعظم محمد (ص) واستشهاد الإمام الحسن (ع) — الرواية الثانية",
            tone = OccasionTone.MOURNING
        ),
        ReligiousOccasion(
            id = "saf_last_ridha",
            month = 2,
            day = 30,
            titleAr = "استشهاد الإمام علي بن موسى الرضا (ع)",
            tone = OccasionTone.MOURNING,
            isLastDayOfMonth = true
        ),

        // 3 - ربيع الأول
        ReligiousOccasion("rab1_08_askari", 3, 8, "استشهاد الإمام الحسن العسكري (ع)", OccasionTone.MOURNING),
        ReligiousOccasion("rab1_09_mahdi_imamate", 3, 9, "تتويج الإمام المهدي المنتظر (عج)", OccasionTone.CELEBRATION),
        ReligiousOccasion(
            id = "rab1_17_prophet_sadiq",
            month = 3,
            day = 17,
            titleAr = "ولادة النبي الأعظم محمد (ص) والإمام جعفر الصادق (ع)",
            tone = OccasionTone.CELEBRATION,
            nightPreviewTitleAr = "ليلة المولد النبوي الشريف"
        ),

        // 4 - ربيع الثاني
        ReligiousOccasion("rab2_08_askari_birth", 4, 8, "ولادة الإمام الحسن العسكري (ع) — الرواية الأولى", OccasionTone.CELEBRATION),
        ReligiousOccasion("rab2_10_askari_birth_2", 4, 10, "ولادة الإمام الحسن العسكري (ع) — الرواية الثانية", OccasionTone.CELEBRATION),

        // 5 - جمادى الأولى
        ReligiousOccasion("jum1_05_zaynab_birth", 5, 5, "ولادة السيدة زينب الكبرى (ع)", OccasionTone.CELEBRATION),
        ReligiousOccasion(
            id = "jum1_13_fatimiyyah_1",
            month = 5,
            day = 13,
            titleAr = "استشهاد السيدة فاطمة الزهراء (ع) — الرواية الأولى",
            tone = OccasionTone.MOURNING
        ),

        // 6 - جمادى الآخرة
        ReligiousOccasion(
            id = "jum2_03_fatimiyyah_2",
            month = 6,
            day = 3,
            titleAr = "استشهاد السيدة فاطمة الزهراء (ع) — الرواية الثانية",
            tone = OccasionTone.MOURNING
        ),
        ReligiousOccasion("jum2_20_fatima_birth", 6, 20, "ولادة السيدة فاطمة الزهراء (ع)", OccasionTone.CELEBRATION),

        // 7 - رجب
        ReligiousOccasion("raj_01_baqir_birth", 7, 1, "ولادة الإمام محمد الباقر (ع)", OccasionTone.CELEBRATION),
        ReligiousOccasion("raj_03_hadi_martyrdom", 7, 3, "استشهاد الإمام علي الهادي (ع)", OccasionTone.MOURNING),
        ReligiousOccasion("raj_10_jawad_birth", 7, 10, "ولادة الإمام محمد الجواد (ع)", OccasionTone.CELEBRATION),
        ReligiousOccasion("raj_13_ali_birth", 7, 13, "ولادة أمير المؤمنين الإمام علي بن أبي طالب (ع)", OccasionTone.CELEBRATION),
        ReligiousOccasion("raj_15_zaynab_death", 7, 15, "وفاة السيدة زينب الكبرى (ع)", OccasionTone.MOURNING),
        ReligiousOccasion("raj_25_kadhim_martyrdom", 7, 25, "استشهاد الإمام موسى الكاظم (ع)", OccasionTone.MOURNING),
        ReligiousOccasion(
            id = "raj_27_mabath",
            month = 7,
            day = 27,
            titleAr = "عيد المبعث النبوي الشريف",
            tone = OccasionTone.CELEBRATION,
            nightPreviewTitleAr = "ليلة المبعث النبوي الشريف"
        ),

        // 8 - شعبان
        ReligiousOccasion("sha_03_husayn_birth", 8, 3, "ولادة الإمام الحسين (ع)", OccasionTone.CELEBRATION),
        ReligiousOccasion("sha_04_abbas_birth", 8, 4, "ولادة أبي الفضل العباس (ع)", OccasionTone.CELEBRATION),
        ReligiousOccasion("sha_05_sajjad_birth", 8, 5, "ولادة الإمام علي بن الحسين السجاد (ع)", OccasionTone.CELEBRATION),
        ReligiousOccasion(
            id = "sha_15_mahdi_birth",
            month = 8,
            day = 15,
            titleAr = "ولادة الإمام المهدي المنتظر (عج)",
            tone = OccasionTone.CELEBRATION,
            nightPreviewTitleAr = "ليلة النصف من شعبان المباركة"
        ),

        // 9 - رمضان
        ReligiousOccasion(
            id = "ram_01_start",
            month = 9,
            day = 1,
            titleAr = "حلول شهر رمضان المبارك",
            tone = OccasionTone.NEUTRAL,
            nightPreviewTitleAr = "ليلة الأول من شهر رمضان المبارك"
        ),
        ReligiousOccasion("ram_15_hasan_birth", 9, 15, "ولادة الإمام الحسن المجتبى (ع)", OccasionTone.CELEBRATION),
        ReligiousOccasion(
            id = "ram_19_qadr_1",
            month = 9,
            day = 19,
            titleAr = "ضربة أمير المؤمنين الإمام علي (ع) — ليلة القدر الأولى",
            tone = OccasionTone.MOURNING,
            nightPreviewTitleAr = "ليلة القدر ١٩ رمضان"
        ),
        ReligiousOccasion(
            id = "ram_21_ali_martyrdom_qadr_2",
            month = 9,
            day = 21,
            titleAr = "استشهاد أمير المؤمنين الإمام علي (ع) — ليلة القدر الثانية",
            tone = OccasionTone.MOURNING,
            nightPreviewTitleAr = "ليلة القدر ٢١ رمضان"
        ),
        ReligiousOccasion(
            id = "ram_23_qadr_3",
            month = 9,
            day = 23,
            titleAr = "ليلة القدر الثالثة (٢٣ رمضان)",
            tone = OccasionTone.NEUTRAL,
            nightPreviewTitleAr = "ليلة القدر ٢٣ رمضان"
        ),

        // 10 - شوال
        ReligiousOccasion(
            id = "shw_01_eid_fitr",
            month = 10,
            day = 1,
            titleAr = "عيد الفطر المبارك",
            tone = OccasionTone.CELEBRATION,
            nightPreviewTitleAr = "ليلة عيد الفطر المبارك"
        ),
        ReligiousOccasion("shw_25_sadiq_martyrdom", 10, 25, "استشهاد الإمام جعفر الصادق (ع)", OccasionTone.MOURNING),

        // 11 - ذو القعدة
        ReligiousOccasion("dhq_01_masoumah_birth", 11, 1, "ولادة السيدة فاطمة المعصومة (ع)", OccasionTone.CELEBRATION),
        ReligiousOccasion("dhq_11_ridha_birth", 11, 11, "ولادة الإمام علي بن موسى الرضا (ع)", OccasionTone.CELEBRATION),
        ReligiousOccasion(
            id = "dhq_last_jawad_martyrdom",
            month = 11,
            day = 30,
            titleAr = "استشهاد الإمام محمد الجواد (ع)",
            tone = OccasionTone.MOURNING,
            isLastDayOfMonth = true
        ),

        // 12 - ذو الحجة
        ReligiousOccasion("dhh_07_baqir_martyrdom", 12, 7, "استشهاد الإمام محمد الباقر (ع)", OccasionTone.MOURNING),
        ReligiousOccasion(
            id = "dhh_09_arafah",
            month = 12,
            day = 9,
            titleAr = "يوم عرفة المبارك",
            tone = OccasionTone.NEUTRAL,
            nightPreviewTitleAr = "ليلة عرفة المباركة"
        ),
        ReligiousOccasion(
            id = "dhh_10_eid_adha",
            month = 12,
            day = 10,
            titleAr = "عيد الأضحى المبارك",
            tone = OccasionTone.CELEBRATION,
            nightPreviewTitleAr = "ليلة عيد الأضحى المبارك"
        ),
        ReligiousOccasion("dhh_15_hadi_birth", 12, 15, "ولادة الإمام علي الهادي (ع)", OccasionTone.CELEBRATION),
        ReligiousOccasion(
            id = "dhh_18_eid_ghadir",
            month = 12,
            day = 18,
            titleAr = "عيد الغدير الأغر",
            tone = OccasionTone.CELEBRATION,
            nightPreviewTitleAr = "ليلة عيد الغدير الأغر"
        ),
        ReligiousOccasion("dhh_24_mubahalah", 12, 24, "يوم المباهلة", OccasionTone.CELEBRATION)
    )

    fun occasionsFor(hijriMonth: Int, hijriDay: Int, monthLength: Int): List<ReligiousOccasion> =
        allOccasions.filter { it.matchesDate(hijriMonth, hijriDay, monthLength) }

    fun nightPreviewOccasionsFor(hijriMonth: Int, hijriDay: Int, monthLength: Int): List<ReligiousOccasion> =
        allOccasions.filter { it.hasNightPreview && it.matchesDate(hijriMonth, hijriDay, monthLength) }
}
