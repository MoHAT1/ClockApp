package com.clockapp.domain.dua

import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime

enum class DuaId(
    val id: String,
    val titleAr: String,
    val bundledRawName: String? = null,
    val scheduleKey: String? = null,
    /** Reciter of the recording in [bundledRawName]. */
    val bundledReciterId: String? = null
) {
    // Bundled offline core Du'as (4 slots per ADR-0004)
    DUA_SABAH("dua_sabah", "دعاء الصباح", bundledRawName = "dua_sabah", scheduleKey = "MORNING_SABAH", bundledReciterId = "abazar"),
    DUA_AHD("dua_ahd", "دعاء العهد", bundledRawName = "dua_ahd", scheduleKey = "MORNING_AHD", bundledReciterId = "abazar"),
    DUA_FARAJ("dua_faraj", "دعاء الفرج وتعقيبات الصلاة", bundledRawName = "dua_faraj", scheduleKey = "POST_ADHAN", bundledReciterId = "abazar"),
    ZIYARAT_ASHURA("ziyarat_ashura", "زيارة عاشوراء", bundledRawName = "dua_fallback_core", bundledReciterId = "ali_hamadi"),

    // Imam al-Sajjad's 7 daily Du'as (Streamed + offline Arabic text)
    DUA_DAY_SATURDAY("dua_day_saturday", "دعاء يوم السبت", scheduleKey = "DAILY_SATURDAY"),
    DUA_DAY_SUNDAY("dua_day_sunday", "دعاء يوم الأحد", scheduleKey = "DAILY_SUNDAY"),
    DUA_DAY_MONDAY("dua_day_monday", "دعاء يوم الاثنين", scheduleKey = "DAILY_MONDAY"),
    DUA_DAY_TUESDAY("dua_day_tuesday", "دعاء يوم الثلاثاء", scheduleKey = "DAILY_TUESDAY"),
    DUA_DAY_WEDNESDAY("dua_day_wednesday", "دعاء يوم الأربعاء", scheduleKey = "DAILY_WEDNESDAY"),
    DUA_DAY_THURSDAY("dua_day_thursday", "دعاء يوم الخميس", scheduleKey = "DAILY_THURSDAY"),
    DUA_DAY_FRIDAY("dua_day_friday", "دعاء يوم الجمعة", scheduleKey = "DAILY_FRIDAY"),

    // Weekly Shia highlights
    DUA_TAWASSUL("dua_tawassul", "دعاء التوسل", scheduleKey = "TUESDAY_NIGHT"),
    DUA_KUMAYL("dua_kumayl", "دعاء كميل", scheduleKey = "THURSDAY_NIGHT"),
    DUA_NUDBAH("dua_nudbah", "دعاء الندبة", scheduleKey = "FRIDAY_MORNING"),
    DUA_SIMAT("dua_simat", "دعاء السمات", scheduleKey = "FRIDAY_AFTERNOON"),

    // Occasion-specific (optional, off by default per shia-domain-spec)
    DUA_IFTITAH("dua_iftitah", "دعاء الافتتاح", scheduleKey = "RAMADAN_NIGHT"),

    // Extended Rotation Pool
    HADITH_AL_KISA("hadith_al_kisa", "حديث الكساء"),
    DUA_YASTASHIR("dua_yastashir", "دعاء يستشير"),
    DUA_MASHLOOL("dua_mashlool", "دعاء المشلول"),
    ZIYARAT_AL_YASIN("ziyarat_al_yasin", "زيارة آل ياسين");

    val isBundledCore: Boolean get() = bundledRawName != null

    companion object {
        fun dailyDuaFor(dayOfWeek: DayOfWeek): DuaId = when (dayOfWeek) {
            DayOfWeek.SATURDAY -> DUA_DAY_SATURDAY
            DayOfWeek.SUNDAY -> DUA_DAY_SUNDAY
            DayOfWeek.MONDAY -> DUA_DAY_MONDAY
            DayOfWeek.TUESDAY -> DUA_DAY_TUESDAY
            DayOfWeek.WEDNESDAY -> DUA_DAY_WEDNESDAY
            DayOfWeek.THURSDAY -> DUA_DAY_THURSDAY
            DayOfWeek.FRIDAY -> DUA_DAY_FRIDAY
        }

        val dailyWeekdayDuas: List<DuaId> = listOf(
            DUA_DAY_SATURDAY,
            DUA_DAY_SUNDAY,
            DUA_DAY_MONDAY,
            DUA_DAY_TUESDAY,
            DUA_DAY_WEDNESDAY,
            DUA_DAY_THURSDAY,
            DUA_DAY_FRIDAY
        )

        /**
         * Default enabled Scheduled Du'as (optional Ramadan Du'a al-Iftitah and post-Adhan Du'a al-Faraj
         * start off by default per _shared/shia-domain-spec.md).
         */
        val defaultScheduledEnabled: Set<DuaId> = setOf(
            DUA_SABAH,
            DUA_AHD,
            DUA_DAY_SATURDAY,
            DUA_DAY_SUNDAY,
            DUA_DAY_MONDAY,
            DUA_DAY_TUESDAY,
            DUA_DAY_WEDNESDAY,
            DUA_DAY_THURSDAY,
            DUA_DAY_FRIDAY,
            DUA_TAWASSUL,
            DUA_KUMAYL,
            DUA_NUDBAH,
            DUA_SIMAT
        )

        val defaultRotationPool: List<DuaId> = listOf(
            ZIYARAT_ASHURA,
            HADITH_AL_KISA,
            DUA_YASTASHIR,
            DUA_MASHLOOL,
            ZIYARAT_AL_YASIN
        )
    }
}

enum class DuaSlotSource {
    SCHEDULED,
    POST_ADHAN,
    ROTATION_POOL,
    MANUAL
}

data class PlannedDuaSlot(
    val duaId: DuaId,
    val scheduledAt: ZonedDateTime,
    val source: DuaSlotSource,
    val priorityOrder: Int,
    val gapBeforeSeconds: Long = 0L,
    val remoteCatalogEntryId: String? = null
)

data class DuaSchedulerConfig(
    val enabledScheduledDuas: Set<DuaId> = DuaId.defaultScheduledEnabled,
    val postAdhanDuaEnabled: Boolean = false,
    val rotationEnabled: Boolean = true,
    val rotationPool: List<DuaId> = DuaId.defaultRotationPool,
    val rotationIntervalHours: Int = 2,
    val quietHoursEnabled: Boolean = true,
    val quietHoursStart: LocalTime = LocalTime.of(23, 0),
    val ramadanNightsException: Boolean = false,
    val preAdhanGuardMinutes: Long = 15L,
    val overlapGapSeconds: Long = 5L
)

data class DuaPlaybackQueueState(
    val active: PlannedDuaSlot? = null,
    val pending: List<PlannedDuaSlot> = emptyList(),
    val pendingGapSeconds: Long = 0L
) {
    /**
     * Enqueues a newly due Du'a slot. If nothing is active, starts immediately; otherwise
     * appends to the deterministic pending queue with [overlapGapSeconds] pause.
     */
    fun enqueue(slot: PlannedDuaSlot, overlapGapSeconds: Long = 5L): DuaPlaybackQueueState {
        if (active == null) {
            return copy(active = slot.copy(gapBeforeSeconds = 0L), pendingGapSeconds = 0L)
        }
        val duplicateKey = slot.remoteCatalogEntryId ?: slot.duaId.id
        val activeKey = active.remoteCatalogEntryId ?: active.duaId.id
        if (activeKey == duplicateKey || pending.any { (it.remoteCatalogEntryId ?: it.duaId.id) == duplicateKey }) {
            return this
        }
        val queuedSlot = slot.copy(gapBeforeSeconds = overlapGapSeconds)
        val sortedPending = (pending + queuedSlot).sortedWith(
            compareBy<PlannedDuaSlot> { it.scheduledAt }.thenBy { it.priorityOrder }
        )
        return copy(pending = sortedPending)
    }

    /**
     * Advances to the next queued Du'a once the active Du'a finishes naturally.
     */
    fun onActiveCompleted(): DuaPlaybackQueueState {
        val next = pending.firstOrNull() ?: return DuaPlaybackQueueState()
        return DuaPlaybackQueueState(
            active = next,
            pending = pending.drop(1),
            pendingGapSeconds = next.gapBeforeSeconds
        )
    }

    /**
     * Adhan preemption: immediately stops and clears both active and queued Du'as
     * so an interrupted Du'a is never resumed after Adhan finishes.
     */
    fun onAdhanTriggered(): DuaPlaybackQueueState = DuaPlaybackQueueState()
}
