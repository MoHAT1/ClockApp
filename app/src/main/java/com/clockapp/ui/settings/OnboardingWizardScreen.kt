package com.clockapp.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clockapp.ui.theme.ClockButton
import com.clockapp.data.ClockSettings
import com.clockapp.domain.format.NumeralFormatter
import com.clockapp.domain.hijri.HijriCalendarEngine
import com.clockapp.domain.hijri.ShiaOccasionsCatalog
import com.clockapp.domain.prayer.AdhanTriggerMode
import com.clockapp.domain.prayer.CalculationMethod
import com.clockapp.ui.orientation.LocalResolvedOrientation
import com.clockapp.ui.theme.LocalClockPalette
import java.time.LocalDate

/**
 * 3-step first-run Android TV D-pad onboarding wizard:
 * Step 1: Select city (offline Arabic picker, manual coordinates+timezone, or one-click IP auto-detect)
 * Step 2: Select Ja'fari Calculation Method & 3 vs. 5 Adhan Triggers
 * Step 3: Verify today's Hijri Date with -2..+2 Hijri Offset
 */
@Composable
fun OnboardingWizardScreen(
    settings: ClockSettings,
    onUpdateSettings: ((ClockSettings) -> ClockSettings) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalClockPalette.current
    val isVertical = LocalResolvedOrientation.current.useVerticalLayout
    val script = settings.numeralScript

    var step by remember { mutableIntStateOf(1) }
    val primaryFocus = remember { FocusRequester() }

    LaunchedEffect(step) {
        runCatching { primaryFocus.requestFocus() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(horizontal = if (isVertical) 32.dp else 56.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val stepNum = NumeralFormatter.formatInt(step, script)
            val totalSteps = NumeralFormatter.formatInt(3, script)
            Text(
                text = "الإعداد الأولي لساعة الصلاة • الخطوة $stepNum من $totalSteps",
                color = palette.accent,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = when (step) {
                    1 -> "اختر مدينتك لحساب أوقات الصلاة بدقة دون إنترنت"
                    2 -> "اختر طريقة الحساب الجعفرية وعدد الأذانات اليومية"
                    else -> "تأكد من التاريخ الهجري اليوم واضبط فرق الهلال حسب مرجعك"
                },
                color = palette.onSurfaceMuted,
                fontSize = 20.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(palette.surface, RoundedCornerShape(18.dp))
                .border(1.dp, palette.border, RoundedCornerShape(18.dp))
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            when (step) {
                1 -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "المدينة المختارة حالياً: ${settings.activeCity.displayLabelAr.trimEnd('،', ' ')}",
                        color = palette.accent,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    LocationPickerContent(
                        settings = settings,
                        onUpdateSettings = onUpdateSettings,
                        useEmbeddedLazyList = true,
                        primaryFocus = primaryFocus,
                        modifier = Modifier.weight(1f)
                    )
                }

                2 -> OnboardingStepCalculation(
                    settings = settings,
                    primaryFocus = primaryFocus,
                    onUpdateSettings = onUpdateSettings
                )

                else -> OnboardingStepHijri(
                    settings = settings,
                    primaryFocus = primaryFocus,
                    onUpdateSettings = onUpdateSettings
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (step > 1) {
                ClockButton(onClick = { step -= 1 }) {
                    Text(text = "السابق", fontSize = 20.sp)
                }
            } else {
                Spacer(modifier = Modifier.height(1.dp))
            }

            if (step < 3) {
                ClockButton(onClick = { step += 1 }) {
                    Text(text = "التالي", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                ClockButton(
                    onClick = {
                        onUpdateSettings { it.copy(onboardingCompleted = true) }
                        onFinish()
                    }
                ) {
                    Text(text = "حفظ وبدء الساعة", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnboardingStepCalculation(
    settings: ClockSettings,
    primaryFocus: FocusRequester,
    onUpdateSettings: ((ClockSettings) -> ClockSettings) -> Unit
) {
    val palette = LocalClockPalette.current
    val script = settings.numeralScript
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "طريقة الحساب الفلكي (المذهب الجعفري)",
            color = palette.accent,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CalculationMethod.entries.forEachIndexed { idx, method ->
                val selected = settings.calculationMethod == method
                ClockButton(
                    onClick = { onUpdateSettings { it.copy(calculationMethod = method) } },
                    modifier = if (idx == 0) Modifier.focusRequester(primaryFocus) else Modifier
                ) {
                    val angles = NumeralFormatter.format(
                        "(فجر ${method.fajrAngle}° • مغرب ${method.maghribAngle}° • عشاء ${method.ishaAngle}°)",
                        script
                    )
                    Text(
                        text = "${if (selected) "✓ " else ""}${method.labelAr} $angles",
                        fontSize = 19.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "عدد مرات رفع الأذان يومياً",
            color = palette.accent,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AdhanTriggerMode.entries.forEach { mode ->
                val selected = settings.adhanTriggerMode == mode
                ClockButton(onClick = { onUpdateSettings { it.copy(adhanTriggerMode = mode) } }) {
                    Text(
                        text = "${if (selected) "✓ " else ""}${NumeralFormatter.format(mode.labelAr, script)}",
                        fontSize = 19.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingStepHijri(
    settings: ClockSettings,
    primaryFocus: FocusRequester,
    onUpdateSettings: ((ClockSettings) -> ClockSettings) -> Unit
) {
    val palette = LocalClockPalette.current
    val script = settings.numeralScript
    val today = LocalDate.now(settings.activeZoneId)
    val hijri = HijriCalendarEngine.toShiaHijriDate(today, settings.hijriOffsetDays, settings.activeCoordinates)
    val occasions = ShiaOccasionsCatalog.occasionsFor(hijri.month, hijri.day, hijri.monthLength)
    val hijriLabel = NumeralFormatter.formatHijriDate(hijri, script)
    val offsetLabel = NumeralFormatter.formatInt(settings.hijriOffsetDays, script)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "التاريخ الهجري الحالي",
            color = palette.onSurfaceMuted,
            fontSize = 22.sp
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = hijriLabel,
            color = palette.accent,
            fontSize = 40.sp,
            fontWeight = FontWeight.Bold
        )
        if (occasions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = occasions.joinToString(" • ") { NumeralFormatter.format(it.titleAr, script) },
                color = palette.occasionBadgeText,
                fontSize = 21.sp
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "فرق ثبوت الهلال: $offsetLabel يوم (يمكن تغييره لاحقاً من الشريط السريع)",
            color = palette.onSurfaceMuted,
            fontSize = 19.sp
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ClockButton(
                onClick = { onUpdateSettings { it.withAdjustedHijriOffset(-1) } },
                modifier = Modifier.focusRequester(primaryFocus)
            ) {
                Text(text = NumeralFormatter.format("تأخير يوم (-1)", script), fontSize = 19.sp)
            }
            ClockButton(onClick = { onUpdateSettings { it.copy(hijriOffsetDays = 0) } }) {
                Text(text = NumeralFormatter.format("افتراضي (0)", script), fontSize = 19.sp)
            }
            ClockButton(onClick = { onUpdateSettings { it.withAdjustedHijriOffset(1) } }) {
                Text(text = NumeralFormatter.format("تقديم يوم (+1)", script), fontSize = 19.sp)
            }
        }
    }
}
