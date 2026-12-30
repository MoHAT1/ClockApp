package com.clockapp.domain.model

enum class ScreenLayout(val labelAr: String) {
    DASHBOARD("لوحة كاملة"),
    MINIMAL("ساعة فقط");

    fun toggle(): ScreenLayout = if (this == DASHBOARD) MINIMAL else DASHBOARD
}

enum class ThemePaletteId(val labelAr: String) {
    /** Follows the sky through the day's Prayer Milestones instead of one fixed set of colors. */
    DYNAMIC_SKY("متغيّر مع وقت اليوم"),
    MIDNIGHT_GOLD("ذهب منتصف الليل"),
    NAJAF_EMERALD("زمرد النجف"),
    PURE_OBSIDIAN("أسود حالك")
}

enum class NumeralScript(val labelAr: String) {
    EASTERN_ARABIC("أرقام عربية مشرقية (٠١٢٣)"),
    WESTERN("أرقام غربية (0123)");

    fun toggle(): NumeralScript = if (this == EASTERN_ARABIC) WESTERN else EASTERN_ARABIC
}

enum class DisplayOrientation(
    val rotationDegrees: Float,
    val isVertical: Boolean,
    val labelAr: String
) {
    HORIZONTAL_0(0f, false, "أفقي (0°)"),
    VERTICAL_90_CW(90f, true, "عمودي يمين (90°)"),
    VERTICAL_270_CCW(270f, true, "عمودي يسار (270°)");

    fun next(): DisplayOrientation = entries[(ordinal + 1) % entries.size]
}

data class ResolvedOrientation(
    val selected: DisplayOrientation,
    val useVerticalLayout: Boolean,
    val canvasRotationDegrees: Float,
    val isNativePortrait: Boolean
)

fun resolveOrientation(
    selected: DisplayOrientation,
    viewportWidthPx: Int,
    viewportHeightPx: Int
): ResolvedOrientation {
    val isNativePortrait = viewportHeightPx > viewportWidthPx
    return if (isNativePortrait) {
        if (selected.isVertical) {
            ResolvedOrientation(
                selected = selected,
                useVerticalLayout = true,
                canvasRotationDegrees = 0f,
                isNativePortrait = true
            )
        } else {
            ResolvedOrientation(
                selected = selected,
                useVerticalLayout = false,
                canvasRotationDegrees = 90f,
                isNativePortrait = true
            )
        }
    } else {
        ResolvedOrientation(
            selected = selected,
            useVerticalLayout = selected.isVertical,
            canvasRotationDegrees = selected.rotationDegrees,
            isNativePortrait = false
        )
    }
}
