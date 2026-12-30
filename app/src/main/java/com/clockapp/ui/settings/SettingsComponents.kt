package com.clockapp.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clockapp.ui.theme.ClockButton
import com.clockapp.audio.AudioTier
import com.clockapp.audio.ClockAudioEngine
import com.clockapp.audio.DuaReciterChoice
import com.clockapp.data.CatalogSyncStatus
import com.clockapp.data.ClockSettings
import com.clockapp.domain.dua.DuaId
import com.clockapp.domain.format.NumeralFormatter
import com.clockapp.domain.model.DisplayOrientation
import com.clockapp.domain.model.NumeralScript
import com.clockapp.domain.model.ScreenLayout
import com.clockapp.domain.model.ThemePaletteId
import com.clockapp.domain.prayer.AdhanTriggerMode
import com.clockapp.domain.prayer.CalculationMethod
import com.clockapp.domain.prayer.PrayerMilestone
import com.clockapp.ui.dashboard.ClockDashboardUiState
import com.clockapp.ui.orientation.rotatedLazyListNavigation
import com.clockapp.ui.theme.LocalClockPalette
import com.clockapp.ui.theme.LocalClockTypography
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LocationPrayerTab(
    settings: ClockSettings,
    onUpdateSettings: ((ClockSettings) -> ClockSettings) -> Unit
) {
    val palette = LocalClockPalette.current
    val script = settings.numeralScript
    var showLocationEditor by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LazyColumn(
        state = listState,
        modifier = Modifier.rotatedLazyListNavigation(listState),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionTitle("الموقع الحالي")
            Text(
                text = settings.activeCity.displayLabelAr.trimEnd('،', ' '),
                color = palette.onBackground,
                fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            ClockButton(onClick = { showLocationEditor = !showLocationEditor }) {
                Text(
                    text = if (showLocationEditor) "إخفاء محرر الموقع" else "تغيير المدينة أو الإحداثيات اليدوية",
                    fontSize = 17.sp
                )
            }
        }

        if (showLocationEditor) {
            item {
                LocationPickerContent(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings,
                    useEmbeddedLazyList = false,
                    onCityPicked = { showLocationEditor = false }
                )
            }
        }

        item {
            SectionTitle("طريقة الحساب والأذان")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CalculationMethod.entries.forEach { method ->
                    ClockButton(onClick = { onUpdateSettings { it.copy(calculationMethod = method) } }) {
                        Text(
                            text = "${if (settings.calculationMethod == method) "✓ " else ""}${method.labelAr}",
                            fontSize = 16.sp
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AdhanTriggerMode.entries.forEach { mode ->
                    ClockButton(onClick = { onUpdateSettings { it.copy(adhanTriggerMode = mode) } }) {
                        Text(
                            text = "${if (settings.adhanTriggerMode == mode) "✓ " else ""}${NumeralFormatter.format(mode.labelAr, script)}",
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }

        item {
            StepperRow(
                label = "فرق التاريخ الهجري (ثبوت الهلال)",
                valueText = "${NumeralFormatter.formatInt(settings.hijriOffsetDays, script)} يوم",
                onMinus = { onUpdateSettings { it.withAdjustedHijriOffset(-1) } },
                onPlus = { onUpdateSettings { it.withAdjustedHijriOffset(1) } }
            )
            Spacer(modifier = Modifier.height(8.dp))
            ToggleRow(
                label = "إظهار المواقيت الاختيارية (الإمساك، العصر، العشاء)",
                checked = settings.showOptionalMilestones,
                onToggle = { onUpdateSettings { it.copy(showOptionalMilestones = !it.showOptionalMilestones) } }
            )
        }

        item {
            SectionTitle("ضبط الدقائق لكل وقت")
        }

        items(PrayerMilestone.entries) { milestone ->
            val currentOffset = settings.prayerOffsets.offsetMinutes(milestone)
            StepperRow(
                label = milestone.labelAr,
                valueText = "${NumeralFormatter.formatInt(currentOffset, script)} دقيقة",
                onMinus = {
                    onUpdateSettings { it.copy(prayerOffsets = it.prayerOffsets.withOffset(milestone, currentOffset - 1)) }
                },
                onPlus = {
                    onUpdateSettings { it.copy(prayerOffsets = it.prayerOffsets.withOffset(milestone, currentOffset + 1)) }
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdhanAudioTab(
    uiState: ClockDashboardUiState,
    exactAlarmAllowed: Boolean,
    overlayAllowed: Boolean,
    onUpdateSettings: ((ClockSettings) -> ClockSettings) -> Unit,
    onTestAdhan: () -> Unit,
    onPreviewAdhan: (PrayerMilestone) -> Unit
) {
    val context = LocalContext.current
    val settings = uiState.settings
    val script = settings.numeralScript
    val listState = rememberLazyListState()

    val allAdhanChoices = remember(uiState.availableAdhans) {
        uiState.availableAdhans.map { choice ->
            val label = when {
                choice.tier == AudioTier.STREAMED -> "${choice.titleAr} (بث)"
                choice.isLocallyBundled -> choice.titleAr
                else -> "${choice.titleAr} (بانتظار الملف)"
            }
            choice.id to label
        }
    }
    // A saved Adhan that is no longer offered plays the default, so mark the default as selected.
    val offeredAdhanIds = allAdhanChoices.map { it.first }
    val selectedAdhanId = settings.selectedAdhanId.takeIf { it in offeredAdhanIds }
        ?: ClockSettings.DEFAULT_ADHAN_ID
    val selectedFajrAdhanId = settings.selectedFajrAdhanId.takeIf { it in offeredAdhanIds }
        ?: ClockSettings.DEFAULT_FAJR_ADHAN_ID

    LazyColumn(
        state = listState,
        modifier = Modifier.rotatedLazyListNavigation(listState),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionTitle("تجربة الأذان والتشغيل في الخلفية")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ClockButton(onClick = onTestAdhan) {
                    Text(text = "تجربة الأذان الآن", fontSize = 18.sp)
                }
                if (!exactAlarmAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ClockButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                )
                            }
                        }
                    ) {
                        Text(text = "تفعيل إذن التنبيه الدقيق", fontSize = 17.sp)
                    }
                }
            }
        }

        item {
            ToggleRow(
                label = "تشغيل الأذان في الخلفية أثناء مشاهدة تطبيقات أخرى",
                checked = settings.backgroundAdhanEnabled,
                onToggle = { onUpdateSettings { it.copy(backgroundAdhanEnabled = !it.backgroundAdhanEnabled) } }
            )
        }

        item {
            ToggleRow(
                label = "إظهار شريط أذان عائم فوق التطبيقات (${if (overlayAllowed) "الإذن ممنوح" else "يتطلب إذن الظهور فوق التطبيقات"})",
                checked = settings.floatingAdhanBannerEnabled,
                onToggle = { onUpdateSettings { it.copy(floatingAdhanBannerEnabled = !it.floatingAdhanBannerEnabled) } }
            )
            if (!overlayAllowed) {
                Spacer(modifier = Modifier.height(6.dp))
                ClockButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }
                    }
                ) {
                    Text(text = "فتح إعداد إذن الظهور فوق التطبيقات", fontSize = 16.sp)
                }
            }
        }

        item {
            SectionTitle("مستويات الصوت المستقلة")
            StepperRow(
                label = NumeralFormatter.format("مستوى صوت الأذان (تدرّج 3 ثوانٍ)", script),
                valueText = "${NumeralFormatter.formatInt((settings.adhanVolume * 100).roundToInt(), script)}%",
                onMinus = { onUpdateSettings { it.copy(adhanVolume = (it.adhanVolume - 0.1f).coerceIn(0f, 1f)) } },
                onPlus = { onUpdateSettings { it.copy(adhanVolume = (it.adhanVolume + 0.1f).coerceIn(0f, 1f)) } }
            )
            Spacer(modifier = Modifier.height(8.dp))
            StepperRow(
                label = "مستوى صوت الأدعية",
                valueText = "${NumeralFormatter.formatInt((settings.duaVolume * 100).roundToInt(), script)}%",
                onMinus = { onUpdateSettings { it.copy(duaVolume = (it.duaVolume - 0.1f).coerceIn(0f, 1f)) } },
                onPlus = { onUpdateSettings { it.copy(duaVolume = (it.duaVolume + 0.1f).coerceIn(0f, 1f)) } }
            )
        }

        item {
            ToggleRow(
                label = "تخصيص أذان وصوت مستقل لصلاة الفجر",
                checked = settings.useSeparateFajrAdhan,
                onToggle = { onUpdateSettings { it.copy(useSeparateFajrAdhan = !it.useSeparateFajrAdhan) } }
            )
            if (settings.useSeparateFajrAdhan) {
                Spacer(modifier = Modifier.height(8.dp))
                StepperRow(
                    label = "مستوى صوت أذان الفجر",
                    valueText = "${NumeralFormatter.formatInt((settings.fajrAdhanVolume * 100).roundToInt(), script)}%",
                    onMinus = { onUpdateSettings { it.copy(fajrAdhanVolume = (it.fajrAdhanVolume - 0.1f).coerceIn(0f, 1f)) } },
                    onPlus = { onUpdateSettings { it.copy(fajrAdhanVolume = (it.fajrAdhanVolume + 0.1f).coerceIn(0f, 1f)) } }
                )
            }
        }

        item {
            SectionTitle("اختيار المؤذن (الأذان الأساسي)")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                allAdhanChoices.forEach { (id, title) ->
                    ClockButton(onClick = { onUpdateSettings { it.copy(selectedAdhanId = id) } }) {
                        Text(if (selectedAdhanId == id) "✓ $title" else title, fontSize = 16.sp)
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            ClockButton(onClick = { onPreviewAdhan(PrayerMilestone.MAGHRIB) }) {
                Text(text = "معاينة المؤذن المختار", fontSize = 16.sp)
            }
        }

        if (settings.useSeparateFajrAdhan) {
            item {
                SectionTitle("اختيار مؤذن صلاة الفجر")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allAdhanChoices.forEach { (id, title) ->
                        ClockButton(onClick = { onUpdateSettings { it.copy(selectedFajrAdhanId = id) } }) {
                            Text(if (selectedFajrAdhanId == id) "✓ $title" else title, fontSize = 16.sp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                ClockButton(onClick = { onPreviewAdhan(PrayerMilestone.FAJR) }) {
                    Text(text = "معاينة مؤذن الفجر", fontSize = 16.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DuaScheduleTab(
    uiState: ClockDashboardUiState,
    availableRecitersFor: (DuaId) -> List<DuaReciterChoice>,
    onUpdateSettings: ((ClockSettings) -> ClockSettings) -> Unit,
    onPreviewDua: (DuaId) -> Unit
) {
    val settings = uiState.settings
    val script = settings.numeralScript
    val listState = rememberLazyListState()
    var expandedReciterDua by remember { mutableStateOf<DuaId?>(null) }

    val scheduledToggles = remember {
        listOf(
            DuaId.DUA_SABAH to "دعاء الصباح (بعد الفجر)",
            DuaId.DUA_AHD to "دعاء العهد (صباحاً)",
            DuaId.DUA_TAWASSUL to "دعاء التوسل (ليلة الأربعاء / مساء الثلاثاء)",
            DuaId.DUA_KUMAYL to "دعاء كميل (ليلة الجمعة / مساء الخميس)",
            DuaId.DUA_NUDBAH to "دعاء الندبة (صباح الجمعة)",
            DuaId.DUA_SIMAT to "دعاء السمات (عصر الجمعة)",
            DuaId.DUA_IFTITAH to "دعاء الافتتاح (ليالي شهر رمضان — اختياري)"
        )
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.rotatedLazyListNavigation(listState),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionTitle("الأدعية المجدولة") }

        items(scheduledToggles) { (duaId, label) ->
            val enabled = duaId in settings.enabledScheduledDuas
            val reciters = remember(duaId, uiState.streamCatalog) { availableRecitersFor(duaId) }
            DuaScheduleReciterRow(
                label = label,
                selectedReciterId = settings.selectedReciterFor(duaId),
                reciters = reciters,
                expanded = expandedReciterDua == duaId,
                onToggleExpand = { expandedReciterDua = if (expandedReciterDua == duaId) null else duaId },
                onSelectReciter = { reciterId ->
                    onUpdateSettings { it.withDuaReciter(duaId, reciterId) }
                },
                onPreview = { onPreviewDua(duaId) },
                checked = enabled,
                onToggle = {
                    onUpdateSettings { current ->
                        val updated = if (enabled) current.enabledScheduledDuas - duaId else current.enabledScheduledDuas + duaId
                        current.copy(enabledScheduledDuas = updated)
                    }
                }
            )
        }

        item { SectionTitle("أدعية الأيام السبعة للإمام السجاد (ع)") }

        items(DuaId.dailyWeekdayDuas) { dayDua ->
            val enabled = dayDua in settings.enabledScheduledDuas
            val reciters = remember(dayDua, uiState.streamCatalog) { availableRecitersFor(dayDua) }
            DuaScheduleReciterRow(
                label = dayDua.titleAr,
                selectedReciterId = settings.selectedReciterFor(dayDua),
                reciters = reciters,
                expanded = expandedReciterDua == dayDua,
                onToggleExpand = { expandedReciterDua = if (expandedReciterDua == dayDua) null else dayDua },
                onSelectReciter = { reciterId ->
                    onUpdateSettings { it.withDuaReciter(dayDua, reciterId) }
                },
                onPreview = { onPreviewDua(dayDua) },
                checked = enabled,
                onToggle = {
                    onUpdateSettings { current ->
                        val updated = if (enabled) current.enabledScheduledDuas - dayDua else current.enabledScheduledDuas + dayDua
                        current.copy(enabledScheduledDuas = updated)
                    }
                }
            )
        }

        item {
            val farajReciters = remember(uiState.streamCatalog) { availableRecitersFor(DuaId.DUA_FARAJ) }
            DuaScheduleReciterRow(
                label = "تشغيل دعاء الفرج / التعقيبات بعد انتهاء الأذان (اختياري)",
                selectedReciterId = settings.selectedReciterFor(DuaId.DUA_FARAJ),
                reciters = farajReciters,
                expanded = expandedReciterDua == DuaId.DUA_FARAJ,
                onToggleExpand = {
                    expandedReciterDua = if (expandedReciterDua == DuaId.DUA_FARAJ) null else DuaId.DUA_FARAJ
                },
                onSelectReciter = { reciterId ->
                    onUpdateSettings { it.withDuaReciter(DuaId.DUA_FARAJ, reciterId) }
                },
                onPreview = { onPreviewDua(DuaId.DUA_FARAJ) },
                checked = settings.postAdhanDuaEnabled,
                onToggle = { onUpdateSettings { it.copy(postAdhanDuaEnabled = !it.postAdhanDuaEnabled) } }
            )
        }

        item { SectionTitle("قراء أدعية التناوب الدوري والزيارات") }

        items(DuaId.defaultRotationPool) { poolDua ->
            val reciters = remember(poolDua, uiState.streamCatalog) { availableRecitersFor(poolDua) }
            DuaScheduleReciterRow(
                label = poolDua.titleAr,
                selectedReciterId = settings.selectedReciterFor(poolDua),
                reciters = reciters,
                expanded = expandedReciterDua == poolDua,
                onToggleExpand = { expandedReciterDua = if (expandedReciterDua == poolDua) null else poolDua },
                onSelectReciter = { reciterId ->
                    onUpdateSettings { it.withDuaReciter(poolDua, reciterId) }
                },
                onPreview = { onPreviewDua(poolDua) },
                checked = null,
                onToggle = null
            )
        }

        item {
            SectionTitle("التناوب الدوري وساعات الهدوء")
            ToggleRow(
                label = "تفعيل التناوب الدوري للأدعية والزيارات",
                checked = settings.rotationEnabled,
                onToggle = { onUpdateSettings { it.copy(rotationEnabled = !it.rotationEnabled) } }
            )
            Spacer(modifier = Modifier.height(8.dp))
            StepperRow(
                label = NumeralFormatter.format("الفاصل الزمني للتناوب (مع حاجز 15 دقيقة قبل الأذان)", script),
                valueText = "كل ${NumeralFormatter.formatInt(settings.rotationIntervalHours, script)} ساعة",
                onMinus = { onUpdateSettings { it.copy(rotationIntervalHours = (it.rotationIntervalHours - 1).coerceIn(1, 6)) } },
                onPlus = { onUpdateSettings { it.copy(rotationIntervalHours = (it.rotationIntervalHours + 1).coerceIn(1, 6)) } }
            )
        }

        item {
            ToggleRow(
                label = "ساعات الهدوء الليلية (تمنع الأدعية التلقائية حتى الفجر مع بقاء الأذان)",
                checked = settings.quietHoursEnabled,
                onToggle = { onUpdateSettings { it.copy(quietHoursEnabled = !it.quietHoursEnabled) } }
            )
            if (settings.quietHoursEnabled) {
                Spacer(modifier = Modifier.height(8.dp))
                StepperRow(
                    label = "بداية ساعات الهدوء",
                    valueText = NumeralFormatter.formatHourMinute(settings.quietHoursStartHour, 0, script),
                    onMinus = { onUpdateSettings { it.copy(quietHoursStartHour = (it.quietHoursStartHour + 23) % 24) } },
                    onPlus = { onUpdateSettings { it.copy(quietHoursStartHour = (it.quietHoursStartHour + 1) % 24) } }
                )
                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    label = "استثناء ليالي شهر رمضان لتشغيل دعاء الافتتاح",
                    checked = settings.ramadanNightsException,
                    onToggle = { onUpdateSettings { it.copy(ramadanNightsException = !it.ramadanNightsException) } }
                )
            }
        }
    }
}

@Composable
internal fun StreamCacheTab(
    uiState: ClockDashboardUiState,
    onSaveAndRefreshCatalog: (String) -> Unit,
    onClearCatalog: () -> Unit,
    onClearAudioCache: (() -> Unit) -> Unit
) {
    val palette = LocalClockPalette.current
    val settings = uiState.settings
    val script = settings.numeralScript
    val listState = rememberLazyListState()

    var urlInput by remember(settings.streamCatalogUrl) { mutableStateOf(settings.streamCatalogUrl) }
    var cacheNote by remember { mutableStateOf("") }

    LazyColumn(
        state = listState,
        modifier = Modifier.rotatedLazyListNavigation(listState),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionTitle("رابط فهرس البث السحابي")
            Text(
                text = "الرابط الافتراضي مضبوط مسبقاً ولا حاجة لتغييره. لاستخدام فهرس خاص بك، أدخل رابطاً آمناً يبدأ بـ https://",
                color = palette.onSurfaceMuted,
                fontSize = 17.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("https://...") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = palette.onBackground,
                    unfocusedTextColor = palette.onBackground,
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.border
                ),
                modifier = Modifier.dpadLeavesTextField().fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ClockButton(onClick = { onSaveAndRefreshCatalog(urlInput) }) {
                    Text(text = "حفظ وتحديث الفهرس", fontSize = 18.sp)
                }
                ClockButton(
                    onClick = {
                        urlInput = ClockSettings.DEFAULT_STREAM_CATALOG_URL
                        onClearCatalog()
                    }
                ) {
                    Text(text = "استعادة الرابط الافتراضي", fontSize = 18.sp)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            val statusText = when (val st = uiState.catalogSyncStatus) {
                CatalogSyncStatus.Idle -> "يعمل الفهرس المدمج تلقائياً."
                CatalogSyncStatus.Loading -> "جاري تحميل فهرس البث..."
                is CatalogSyncStatus.Loaded -> {
                    val src = if (st.fromCache) "من الذاكرة المحلية" else "محدّث من الإنترنت"
                    NumeralFormatter.format(
                        "تم التحميل ($src): ${st.adhanCount} أذان • ${st.duaCount} دعاء",
                        script
                    )
                }
                is CatalogSyncStatus.Failed -> st.reasonAr
            }
            Text(text = statusText, color = palette.secondaryAccent, fontSize = 17.sp)
        }

        item {
            SectionTitle(NumeralFormatter.format("الذاكرة المؤقتة للبث (حد أقصى 250 ميجابايت)", script))
            val usedMb = uiState.audioCacheBytes / (1024.0 * 1024.0)
            val usedText = NumeralFormatter.format(String.format("%.1f", usedMb), script)
            Text(
                text = "المساحة المستخدمة حالياً: $usedText ميجابايت",
                color = palette.onBackground,
                fontSize = 19.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            ClockButton(
                onClick = {
                    onClearAudioCache { cacheNote = "تم مسح الذاكرة المؤقتة بنجاح" }
                }
            ) {
                Text(text = "مسح ذاكرة البث المؤقتة", fontSize = 18.sp)
            }
            if (cacheNote.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = cacheNote, color = palette.secondaryAccent, fontSize = 16.sp)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DisplaySystemTab(
    settings: ClockSettings,
    overlayAllowed: Boolean,
    onUpdateSettings: ((ClockSettings) -> ClockSettings) -> Unit,
    onPreviewNightDimming: () -> Unit,
    onPreviewDaySky: () -> Unit,
    onRerunOnboarding: () -> Unit
) {
    val context = LocalContext.current
    val script = settings.numeralScript
    val listState = rememberLazyListState()

    LazyColumn(
        state = listState,
        modifier = Modifier.rotatedLazyListNavigation(listState),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionTitle("اتجاه الشاشة")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DisplayOrientation.entries.forEach { orient ->
                    val label = NumeralFormatter.format(orient.labelAr, script)
                    ClockButton(onClick = { onUpdateSettings { it.copy(displayOrientation = orient) } }) {
                        Text(if (settings.displayOrientation == orient) "✓ $label" else label, fontSize = 16.sp)
                    }
                }
            }
        }

        item {
            SectionTitle("تخطيط الشاشة والأرقام")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScreenLayout.entries.forEach { layout ->
                    ClockButton(onClick = { onUpdateSettings { it.copy(screenLayout = layout) } }) {
                        Text(if (settings.screenLayout == layout) "✓ ${layout.labelAr}" else layout.labelAr, fontSize = 16.sp)
                    }
                }
                NumeralScript.entries.forEach { candidate ->
                    ClockButton(onClick = { onUpdateSettings { it.copy(numeralScript = candidate) } }) {
                        Text(if (settings.numeralScript == candidate) "✓ ${candidate.labelAr}" else candidate.labelAr, fontSize = 16.sp)
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            ToggleRow(
                label = NumeralFormatter.format("نظام 24 ساعة (إيقاف = 12 ساعة ص/م)", script),
                checked = settings.use24HourFormat,
                onToggle = { onUpdateSettings { it.copy(use24HourFormat = !it.use24HourFormat) } }
            )
            Spacer(modifier = Modifier.height(6.dp))
            ToggleRow(
                label = "إظهار الثواني",
                checked = settings.showSeconds,
                onToggle = { onUpdateSettings { it.copy(showSeconds = !it.showSeconds) } }
            )
            Spacer(modifier = Modifier.height(6.dp))
            ToggleRow(
                label = "حركة سلسة لعقرب الثواني (ساعة العقارب)",
                checked = settings.analogSweepSeconds,
                onToggle = { onUpdateSettings { it.copy(analogSweepSeconds = !it.analogSweepSeconds) } }
            )
        }

        item {
            SectionTitle("المظهر وألوان المناسبات")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemePaletteId.entries.forEach { paletteId ->
                    ClockButton(onClick = { onUpdateSettings { it.copy(paletteId = paletteId) } }) {
                        Text(if (settings.paletteId == paletteId) "✓ ${paletteId.labelAr}" else paletteId.labelAr, fontSize = 16.sp)
                    }
                }
            }
            if (settings.paletteId == ThemePaletteId.DYNAMIC_SKY) {
                Spacer(modifier = Modifier.height(8.dp))
                ClockButton(onClick = onPreviewDaySky) {
                    Text(text = "معاينة ألوان اليوم كاملاً", fontSize = 16.sp)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            ToggleRow(
                label = "تلوين خفيف تلقائي للمناسبات (الأفراح والأحزان)",
                checked = settings.occasionTintEnabled,
                onToggle = { onUpdateSettings { it.copy(occasionTintEnabled = !it.occasionTintEnabled) } }
            )
        }

        item {
            SectionTitle("التعتيم الليلي وتشغيل الجهاز")
            ToggleRow(
                label = "تفعيل التعتيم الليلي التلقائي",
                checked = settings.nightDimmingEnabled,
                onToggle = { onUpdateSettings { it.copy(nightDimmingEnabled = !it.nightDimmingEnabled) } }
            )
            Spacer(modifier = Modifier.height(6.dp))
            ClockButton(onClick = onPreviewNightDimming) {
                Text(text = "تجربة التعتيم الليلي", fontSize = 16.sp)
            }
            if (settings.nightDimmingEnabled) {
                Spacer(modifier = Modifier.height(8.dp))
                StepperRow(
                    label = "بداية التعتيم",
                    valueText = NumeralFormatter.formatHourMinute(settings.nightDimmingStartHour, 0, script),
                    onMinus = { onUpdateSettings { it.copy(nightDimmingStartHour = (it.nightDimmingStartHour + 23) % 24) } },
                    onPlus = { onUpdateSettings { it.copy(nightDimmingStartHour = (it.nightDimmingStartHour + 1) % 24) } }
                )
                Spacer(modifier = Modifier.height(6.dp))
                StepperRow(
                    label = "نهاية التعتيم",
                    valueText = NumeralFormatter.formatHourMinute(settings.nightDimmingEndHour, 0, script),
                    onMinus = { onUpdateSettings { it.copy(nightDimmingEndHour = (it.nightDimmingEndHour + 23) % 24) } },
                    onPlus = { onUpdateSettings { it.copy(nightDimmingEndHour = (it.nightDimmingEndHour + 1) % 24) } }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            val bootNote = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !overlayAllowed) {
                " (يتطلب إذن الظهور فوق التطبيقات على أندرويد الحديث)"
            } else {
                ""
            }
            ToggleRow(
                label = "فتح الساعة تلقائياً عند تشغيل التلفاز$bootNote",
                checked = settings.autoLaunchOnBoot,
                onToggle = { onUpdateSettings { it.copy(autoLaunchOnBoot = !it.autoLaunchOnBoot) } }
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && settings.autoLaunchOnBoot && !overlayAllowed) {
                Spacer(modifier = Modifier.height(6.dp))
                ClockButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }
                    }
                ) {
                    Text(text = "منح إذن التشغيل التلقائي (الظهور فوق التطبيقات)", fontSize = 16.sp)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            ClockButton(onClick = onRerunOnboarding) {
                Text(text = "إعادة تشغيل معالج الإعداد الأولي", fontSize = 16.sp)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DuaScheduleReciterRow(
    label: String,
    selectedReciterId: String,
    reciters: List<DuaReciterChoice>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelectReciter: (String) -> Unit,
    onPreview: () -> Unit,
    checked: Boolean?,
    onToggle: (() -> Unit)?
) {
    val palette = LocalClockPalette.current
    val currentChoice = reciters.firstOrNull { it.id == selectedReciterId } ?: reciters.firstOrNull()
    val reciterSummary = currentChoice?.labelAr.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceElevated, RoundedCornerShape(12.dp))
            .border(1.dp, if (expanded) palette.accent.copy(alpha = 0.65f) else palette.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = label,
                color = palette.onBackground,
                fontSize = 18.sp,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ClockButton(onClick = onToggleExpand) {
                    Text(
                        text = if (expanded) "القارئ: $reciterSummary ▲" else "القارئ: $reciterSummary ▼",
                        fontSize = 15.sp
                    )
                }
                if (checked != null && onToggle != null) {
                    ClockButton(onClick = onToggle) {
                        Text(text = if (checked) "مفعّل" else "معطّل", fontSize = 16.sp)
                    }
                }
            }
        }

        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface, RoundedCornerShape(10.dp))
                    .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "اختر القارئ لهذا الدعاء:",
                    color = palette.accent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    reciters.forEach { choice ->
                        val suffix = when {
                            choice.tier == AudioTier.STREAMED -> " (بث)"
                            choice.isLocallyBundled -> " (مدمج)"
                            else -> " (بانتظار الملف)"
                        }
                        val selected = selectedReciterId == choice.id
                        ClockButton(onClick = { onSelectReciter(choice.id) }) {
                            Text(
                                text = "${if (selected) "✓ " else ""}${choice.labelAr}$suffix",
                                fontSize = 15.sp
                            )
                        }
                    }
                    ClockButton(onClick = onPreview) {
                        Text(text = "معاينة هذا الدعاء", fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text = text,
        color = LocalClockPalette.current.accent,
        style = LocalClockTypography.current.sectionTitle
    )
}

@Composable
internal fun ToggleRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val palette = LocalClockPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceElevated, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = palette.onBackground,
            fontSize = 18.sp,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(12.dp))
        ClockButton(onClick = onToggle) {
            Text(text = if (checked) "مفعّل ✓" else "معطّل", fontSize = 16.sp)
        }
    }
}

@Composable
internal fun StepperRow(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    val palette = LocalClockPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceElevated, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = palette.onBackground,
            fontSize = 18.sp,
            modifier = Modifier.weight(1f)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ClockButton(onClick = onMinus) { Text(text = "-", fontSize = 18.sp) }
            Text(
                text = valueText,
                color = palette.accent,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            ClockButton(onClick = onPlus) { Text(text = "+", fontSize = 18.sp) }
        }
    }
}
