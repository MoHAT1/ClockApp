package com.clockapp.ui.settings

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.clockapp.ui.theme.ClockButton
import com.clockapp.audio.DuaReciterChoice
import com.clockapp.data.ClockSettings
import com.clockapp.domain.dua.DuaId
import com.clockapp.domain.prayer.PrayerMilestone
import com.clockapp.ui.dashboard.ClockDashboardUiState
import com.clockapp.ui.orientation.LocalResolvedOrientation
import com.clockapp.ui.theme.LocalClockPalette
import com.clockapp.ui.theme.LocalClockTypography

private enum class SettingsTab(val titleAr: String) {
    LOCATION_PRAYER("الموقع والصلاة"),
    ADHAN_AUDIO("الأذان والصوت"),
    DUA_SCHEDULE("الأدعية والهدوء"),
    STREAM_CACHE("فهرس البث والتخزين"),
    DISPLAY_SYSTEM("العرض والنظام")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: ClockDashboardUiState,
    canScheduleExactAlarms: () -> Boolean,
    onUpdateSettings: ((ClockSettings) -> ClockSettings) -> Unit,
    onSaveAndRefreshCatalog: (String) -> Unit,
    onClearCatalog: () -> Unit,
    onClearAudioCache: (() -> Unit) -> Unit,
    onTestAdhan: () -> Unit,
    onPreviewAdhan: (PrayerMilestone) -> Unit,
    availableRecitersFor: (DuaId) -> List<DuaReciterChoice>,
    onPreviewDua: (DuaId) -> Unit,
    onPreviewNightDimming: () -> Unit,
    onPreviewDaySky: () -> Unit,
    onRerunOnboarding: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalClockPalette.current
    val typography = LocalClockTypography.current
    val isVertical = LocalResolvedOrientation.current.useVerticalLayout
    val settings = uiState.settings

    var activeTab by remember { mutableStateOf(SettingsTab.LOCATION_PRAYER) }
    var exactAlarmAllowed by remember { mutableStateOf(canScheduleExactAlarms()) }
    var overlayAllowed by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    val firstTabFocus = remember { FocusRequester() }

    // Refresh OS permission states whenever user returns from Android System Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                exactAlarmAllowed = canScheduleExactAlarms()
                overlayAllowed = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        runCatching { firstTabFocus.requestFocus() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(horizontal = if (isVertical) 32.dp else 44.dp, vertical = 32.dp)
    ) {
        // Responsive Header (stacks cleanly on narrow 9:16 vertical displays)
        if (isVertical) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "إعدادات ساعة الصلاة",
                    color = palette.accent,
                    style = typography.screenTitle
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ClockButton(onClick = onTestAdhan) { Text(text = "تجربة الأذان", fontSize = 17.sp) }
                    ClockButton(onClick = onPreviewNightDimming) { Text(text = "تجربة التعتيم الليلي", fontSize = 17.sp) }
                    ClockButton(onClick = onClose) { Text(text = "إغلاق (رجوع)", fontSize = 17.sp) }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "إعدادات ساعة الصلاة",
                    color = palette.accent,
                    style = typography.screenTitle
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ClockButton(onClick = onTestAdhan) { Text(text = "تجربة الأذان", fontSize = 18.sp) }
                    ClockButton(onClick = onPreviewNightDimming) { Text(text = "تجربة التعتيم الليلي", fontSize = 18.sp) }
                    ClockButton(onClick = onClose) { Text(text = "إغلاق (رجوع)", fontSize = 18.sp) }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        if (isVertical) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SettingsTab.entries.forEachIndexed { idx, tab ->
                    ClockButton(
                        onClick = { activeTab = tab },
                        modifier = if (idx == 0) Modifier.focusRequester(firstTabFocus) else Modifier
                    ) {
                        Text(
                            text = if (tab == activeTab) "✓ ${tab.titleAr}" else tab.titleAr,
                            fontSize = 16.sp
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            SettingsContentPane(
                activeTab = activeTab,
                uiState = uiState,
                exactAlarmAllowed = exactAlarmAllowed,
                overlayAllowed = overlayAllowed,
                onUpdateSettings = onUpdateSettings,
                onSaveAndRefreshCatalog = onSaveAndRefreshCatalog,
                onClearCatalog = onClearCatalog,
                onClearAudioCache = onClearAudioCache,
                onTestAdhan = onTestAdhan,
                onPreviewAdhan = onPreviewAdhan,
                availableRecitersFor = availableRecitersFor,
                onPreviewDua = onPreviewDua,
                onPreviewNightDimming = onPreviewNightDimming,
                onPreviewDaySky = onPreviewDaySky,
                onRerunOnboarding = onRerunOnboarding,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        } else {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .width(260.dp)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsTab.entries.forEachIndexed { idx, tab ->
                        ClockButton(
                            onClick = { activeTab = tab },
                            modifier = (if (idx == 0) Modifier.focusRequester(firstTabFocus) else Modifier)
                                .fillMaxWidth()
                        ) {
                            Text(
                                text = if (tab == activeTab) "✓ ${tab.titleAr}" else tab.titleAr,
                                fontSize = 18.sp
                            )
                        }
                    }
                }

                SettingsContentPane(
                    activeTab = activeTab,
                    uiState = uiState,
                    exactAlarmAllowed = exactAlarmAllowed,
                    overlayAllowed = overlayAllowed,
                    onUpdateSettings = onUpdateSettings,
                    onSaveAndRefreshCatalog = onSaveAndRefreshCatalog,
                    onClearCatalog = onClearCatalog,
                    onClearAudioCache = onClearAudioCache,
                    onTestAdhan = onTestAdhan,
                    onPreviewAdhan = onPreviewAdhan,
                    availableRecitersFor = availableRecitersFor,
                    onPreviewDua = onPreviewDua,
                    onPreviewNightDimming = onPreviewNightDimming,
                    onPreviewDaySky = onPreviewDaySky,
                    onRerunOnboarding = onRerunOnboarding,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun SettingsContentPane(
    activeTab: SettingsTab,
    uiState: ClockDashboardUiState,
    exactAlarmAllowed: Boolean,
    overlayAllowed: Boolean,
    onUpdateSettings: ((ClockSettings) -> ClockSettings) -> Unit,
    onSaveAndRefreshCatalog: (String) -> Unit,
    onClearCatalog: () -> Unit,
    onClearAudioCache: (() -> Unit) -> Unit,
    onTestAdhan: () -> Unit,
    onPreviewAdhan: (PrayerMilestone) -> Unit,
    availableRecitersFor: (DuaId) -> List<DuaReciterChoice>,
    onPreviewDua: (DuaId) -> Unit,
    onPreviewNightDimming: () -> Unit,
    onPreviewDaySky: () -> Unit,
    onRerunOnboarding: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalClockPalette.current
    Box(
        modifier = modifier
            .background(palette.surface, RoundedCornerShape(18.dp))
            .border(1.dp, palette.border, RoundedCornerShape(18.dp))
            .padding(24.dp)
    ) {
        when (activeTab) {
            SettingsTab.LOCATION_PRAYER -> LocationPrayerTab(uiState.settings, onUpdateSettings)
            SettingsTab.ADHAN_AUDIO -> AdhanAudioTab(
                uiState = uiState,
                exactAlarmAllowed = exactAlarmAllowed,
                overlayAllowed = overlayAllowed,
                onUpdateSettings = onUpdateSettings,
                onTestAdhan = onTestAdhan,
                onPreviewAdhan = onPreviewAdhan
            )
            SettingsTab.DUA_SCHEDULE -> DuaScheduleTab(
                uiState = uiState,
                availableRecitersFor = availableRecitersFor,
                onUpdateSettings = onUpdateSettings,
                onPreviewDua = onPreviewDua
            )
            SettingsTab.STREAM_CACHE -> StreamCacheTab(
                uiState = uiState,
                onSaveAndRefreshCatalog = onSaveAndRefreshCatalog,
                onClearCatalog = onClearCatalog,
                onClearAudioCache = onClearAudioCache
            )
            SettingsTab.DISPLAY_SYSTEM -> DisplaySystemTab(
                settings = uiState.settings,
                overlayAllowed = overlayAllowed,
                onUpdateSettings = onUpdateSettings,
                onPreviewNightDimming = onPreviewNightDimming,
                onPreviewDaySky = onPreviewDaySky,
                onRerunOnboarding = onRerunOnboarding
            )
        }
    }
}
