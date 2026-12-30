package com.clockapp.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clockapp.audio.AudioTier
import com.clockapp.audio.PlaybackState
import com.clockapp.data.ClockSettings
import com.clockapp.domain.format.NumeralFormatter
import com.clockapp.domain.hijri.HijriCalendarEngine
import com.clockapp.domain.hijri.LiturgicalContext
import com.clockapp.domain.model.ScreenLayout
import com.clockapp.domain.prayer.DailyPrayerSchedule
import com.clockapp.domain.prayer.PrayerMilestone
import com.clockapp.ui.clock.AnalogClockFace
import com.clockapp.ui.clock.DigitalClockFace
import com.clockapp.ui.orientation.LocalResolvedOrientation
import com.clockapp.ui.theme.LocalClockPalette
import com.clockapp.ui.theme.LocalClockTypography
import com.clockapp.ui.theme.SkyScene
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.ZonedDateTime

private const val DOCK_AUTO_HIDE_MS = 5_000L

@Composable
fun ClockDashboardScreen(
    uiState: ClockDashboardUiState,
    skyScene: SkyScene?,
    dockVisible: Boolean,
    readerVisible: Boolean,
    actions: DashboardActions,
    modifier: Modifier = Modifier
) {
    val palette = LocalClockPalette.current
    val resolvedOrientation = LocalResolvedOrientation.current
    val settings = uiState.settings
    val playbackState = uiState.playbackState
    val isAdhanActive = playbackState is PlaybackState.Adhan
    val activeDua = playbackState as? PlaybackState.Dua
    val bareClockFocus = remember { FocusRequester() }
    var lastDockActivityMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var swallowKeyUntilUp by remember { mutableStateOf<Key?>(null) }

    LaunchedEffect(dockVisible, lastDockActivityMs) {
        if (dockVisible) {
            delay(DOCK_AUTO_HIDE_MS)
            actions.onHideDock()
        }
    }

    LaunchedEffect(dockVisible, readerVisible, isAdhanActive) {
        if (!dockVisible && !readerVisible && !isAdhanActive) {
            delay(80)
            runCatching { bareClockFocus.requestFocus() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .focusRequester(bareClockFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                // Swallow repeat KeyDown and the matching KeyUp of the press that opened the
                // Quick Action Dock or dismissed AdhanView, so newly focused buttons never fire
                // on the same OK/Enter release.
                if (swallowKeyUntilUp == event.key) {
                    if (event.type == KeyEventType.KeyUp) {
                        swallowKeyUntilUp = null
                    }
                    return@onPreviewKeyEvent true
                }
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false

                val isConfirmKey = event.key == Key.DirectionCenter ||
                    event.key == Key.Enter ||
                    event.key == Key.NumPadEnter

                if (isAdhanActive) {
                    if (isConfirmKey) {
                        swallowKeyUntilUp = event.key
                        actions.onDismissAdhan()
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }
                if (!dockVisible && !readerVisible) {
                    val wakesDock = isConfirmKey || event.key in setOf(
                        Key.Menu,
                        Key.DirectionUp,
                        Key.DirectionDown,
                        Key.DirectionLeft,
                        Key.DirectionRight
                    )
                    if (wakesDock) {
                        swallowKeyUntilUp = event.key
                        lastDockActivityMs = System.currentTimeMillis()
                        actions.onShowDock()
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
    ) {
        // 0. Time-of-day sky, only with the dynamic theme; shared by both layouts and the Adhan View
        if (skyScene != null) {
            SkyBackground(scene = skyScene)
        }

        // 1. Primary Screen Layout (Minimal vs. Dashboard Horizontal 16:9 / Vertical 9:16)
        when {
            playbackState is PlaybackState.Adhan -> {
                AdhanView(
                    milestone = playbackState.milestone,
                    cityNameAr = settings.activeCity.nameAr,
                    reciterAr = playbackState.audio.reciterAr,
                    isTest = playbackState.isTest,
                    onDismiss = actions.onDismissAdhan
                )
            }

            settings.screenLayout == ScreenLayout.MINIMAL -> {
                MinimalClockContent(
                    now = uiState.now,
                    settings = settings,
                    useVertical = resolvedOrientation.useVerticalLayout
                )
            }

            resolvedOrientation.useVerticalLayout -> {
                VerticalDashboardContent(uiState = uiState)
            }

            else -> {
                HorizontalDashboardContent(uiState = uiState)
            }
        }

        // 2. Visual Night Dimming Scrim — intentionally BELOW QuickActionDock & DuaTextReaderOverlay
        // so interactive overlays remain 100% crisp when opened at night (no pixel shifting).
        if (uiState.isNightDimmingActive && !isAdhanActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = settings.nightDimmingOpacity.coerceIn(0.15f, 0.85f)))
            )
        }

        // 3. Auto-hiding Quick Action Dock (with >= 32dp TV overscan padding)
        if (dockVisible && !readerVisible && !isAdhanActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 36.dp, vertical = 32.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                QuickActionDock(
                    settings = settings,
                    playbackState = playbackState,
                    hasActiveDuaText = uiState.activeDuaText != null,
                    actions = actions,
                    onInteraction = { lastDockActivityMs = System.currentTimeMillis() }
                )
            }
        }

        // 4. Expandable Arabic Du'a Text Reader
        if (readerVisible && activeDua != null) {
            DuaTextReaderOverlay(
                audio = activeDua.audio,
                readingText = uiState.activeDuaText,
                isPlaying = activeDua.isPlaying,
                onTogglePlayPause = actions.onToggleDuaPlay,
                onSkip = actions.onSkipDua,
                onClose = actions.onCloseReader
            )
        }
    }
}

@Composable
private fun MinimalClockContent(
    now: ZonedDateTime,
    settings: ClockSettings,
    useVertical: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(if (useVertical) 30.dp else 36.dp),
        contentAlignment = Alignment.Center
    ) {
        DualClockFace(
            now = now,
            settings = settings,
            maxAnalogSizeDp = if (useVertical) 450 else 460,
            isMinimal = true,
            isVerticalLayout = useVertical
        )
    }
}

@Composable
private fun HorizontalDashboardContent(uiState: ClockDashboardUiState) {
    val settings = uiState.settings
    val activeDua = uiState.playbackState as? PlaybackState.Dua
    val litCtx = uiState.liturgicalContext
    val hasOccasions = !litCtx?.daytimeOccasions.isNullOrEmpty() || !litCtx?.eveningPreviewLabelsAr.isNullOrEmpty()
    val showRamadanImsak = litCtx?.showRamadanImsak == true
    val visibleMilestones = rememberVisibleMilestones(showRamadanImsak, settings)
    val isCompactInfo = hasOccasions || activeDua != null || visibleMilestones.size > 6

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Start column (Right side in RTL): Larger Analog dial + Digital readout + City label
            Column(
                modifier = Modifier
                    .weight(1.02f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                DualClockFace(
                    now = uiState.now,
                    settings = settings,
                    maxAnalogSizeDp = 390,
                    isMinimal = false,
                    isVerticalLayout = false,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = settings.activeCity.displayLabelAr.trimEnd('،', ' '),
                    color = LocalClockPalette.current.onSurfaceMuted,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // End column (Left side in RTL): Hijri Date, Occasions, Countdown, Milestones
            Column(
                modifier = Modifier
                    .weight(1.08f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(
                    if (isCompactInfo) 8.dp else 14.dp,
                    Alignment.CenterVertically
                )
            ) {
                DateAndOccasionHeader(
                    now = uiState.now,
                    liturgicalContext = litCtx,
                    settings = settings,
                    centered = false,
                    compact = isCompactInfo
                )
                NextMilestoneCountdownCard(
                    nextMilestone = uiState.nextMilestone,
                    countdown = uiState.nextMilestoneCountdown,
                    settings = settings,
                    compact = isCompactInfo
                )
                PrayerMilestonesGrid(
                    schedule = uiState.todaySchedule,
                    visibleMilestones = visibleMilestones,
                    nextMilestone = uiState.nextMilestone,
                    showRamadanImsak = showRamadanImsak,
                    settings = settings,
                    columns = 3,
                    compact = isCompactInfo
                )
            }
        }

        if (activeDua != null) {
            Spacer(modifier = Modifier.height(10.dp))
            NowPlayingDuaBar(dua = activeDua, settings = settings)
        }
    }
}

@Composable
private fun VerticalDashboardContent(uiState: ClockDashboardUiState) {
    val settings = uiState.settings
    val activeDua = uiState.playbackState as? PlaybackState.Dua
    val litCtx = uiState.liturgicalContext
    val hasOccasions = !litCtx?.daytimeOccasions.isNullOrEmpty() || !litCtx?.eveningPreviewLabelsAr.isNullOrEmpty()
    val showRamadanImsak = litCtx?.showRamadanImsak == true
    val visibleMilestones = rememberVisibleMilestones(showRamadanImsak, settings)
    val isCompactInfo = hasOccasions || activeDua != null || visibleMilestones.size > 6
    val gridColumns = if (visibleMilestones.size > 6) 3 else 2

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        DateAndOccasionHeader(
            now = uiState.now,
            liturgicalContext = litCtx,
            settings = settings,
            centered = true,
            compact = isCompactInfo
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            DualClockFace(
                now = uiState.now,
                settings = settings,
                maxAnalogSizeDp = 390,
                isMinimal = false,
                isVerticalLayout = true
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(if (isCompactInfo) 10.dp else 14.dp)
        ) {
            NextMilestoneCountdownCard(
                nextMilestone = uiState.nextMilestone,
                countdown = uiState.nextMilestoneCountdown,
                settings = settings,
                compact = isCompactInfo
            )

            PrayerMilestonesGrid(
                schedule = uiState.todaySchedule,
                visibleMilestones = visibleMilestones,
                nextMilestone = uiState.nextMilestone,
                showRamadanImsak = showRamadanImsak,
                settings = settings,
                columns = gridColumns,
                compact = isCompactInfo
            )

            if (activeDua != null) {
                NowPlayingDuaBar(dua = activeDua, settings = settings)
            }
        }
    }
}

@Composable
private fun rememberVisibleMilestones(
    showRamadanImsak: Boolean,
    settings: ClockSettings
): List<PrayerMilestone> = remember(
    showRamadanImsak,
    settings.showOptionalMilestones,
    settings.adhanTriggerMode
) {
    settings.visibleMilestones(showRamadanImsak)
}

@Composable
private fun DualClockFace(
    now: ZonedDateTime,
    settings: ClockSettings,
    maxAnalogSizeDp: Int,
    isMinimal: Boolean,
    isVerticalLayout: Boolean,
    modifier: Modifier = Modifier
) {
    val localTime = now.toLocalTime()
    if (isMinimal && !isVerticalLayout) {
        // 16:9 Minimal: side-by-side large Analog dial and Digital clock
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(42.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnalogClockFace(
                time = localTime,
                numeralScript = settings.numeralScript,
                showSeconds = settings.showSeconds,
                sweepSeconds = settings.analogSweepSeconds,
                modifier = Modifier.sizeIn(maxWidth = maxAnalogSizeDp.dp, maxHeight = maxAnalogSizeDp.dp)
            )
            DigitalClockFace(
                time = localTime,
                numeralScript = settings.numeralScript,
                use24Hour = settings.use24HourFormat,
                showSeconds = settings.showSeconds,
                isMinimal = true,
                isVerticalLayout = false
            )
        }
    } else {
        // Dashboard (16:9 & 9:16) and Minimal 9:16: large Analog dial above Digital readout
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AnalogClockFace(
                time = localTime,
                numeralScript = settings.numeralScript,
                showSeconds = settings.showSeconds,
                sweepSeconds = settings.analogSweepSeconds,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .sizeIn(maxWidth = maxAnalogSizeDp.dp, maxHeight = maxAnalogSizeDp.dp)
            )
            Spacer(modifier = Modifier.height(if (isMinimal) 22.dp else 6.dp))
            DigitalClockFace(
                time = localTime,
                numeralScript = settings.numeralScript,
                use24Hour = settings.use24HourFormat,
                showSeconds = settings.showSeconds,
                isMinimal = isMinimal,
                isVerticalLayout = isVerticalLayout
            )
        }
    }
}

@Composable
private fun DateAndOccasionHeader(
    now: ZonedDateTime,
    liturgicalContext: LiturgicalContext?,
    settings: ClockSettings,
    centered: Boolean,
    compact: Boolean
) {
    val palette = LocalClockPalette.current
    val alignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
    val textAlign = if (centered) TextAlign.Center else TextAlign.Start

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        val hijri = liturgicalContext?.civilHijriDate
        if (hijri != null) {
            Text(
                text = NumeralFormatter.formatHijriDate(hijri, settings.numeralScript),
                color = palette.accent,
                fontSize = if (compact) 26.sp else 30.sp,
                fontWeight = FontWeight.Bold,
                textAlign = textAlign,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        val gregDate = now.toLocalDate()
        val gregMonth = HijriCalendarEngine.gregorianMonthNameAr(gregDate.monthValue)
        val gregStr = NumeralFormatter.format(
            "${gregDate.dayOfMonth} $gregMonth ${gregDate.year} م",
            settings.numeralScript
        )
        Text(
            text = gregStr,
            color = palette.onSurfaceMuted,
            fontSize = if (compact) 16.sp else 18.sp,
            textAlign = textAlign,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        val daytimeOccasions = liturgicalContext?.daytimeOccasions.orEmpty()
        val eveningPreviews = liturgicalContext?.eveningPreviewLabelsAr.orEmpty()
        val bothBannersVisible = daytimeOccasions.isNotEmpty() && eveningPreviews.isNotEmpty()

        if (daytimeOccasions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(if (bothBannersVisible) 5.dp else 7.dp))
            val combinedTitle = daytimeOccasions.joinToString(" • ") {
                NumeralFormatter.format(it.titleAr, settings.numeralScript)
            }
            OccasionBannerPill(text = combinedTitle, compact = compact || bothBannersVisible)
        }

        if (eveningPreviews.isNotEmpty()) {
            Spacer(modifier = Modifier.height(5.dp))
            val combinedPreview = eveningPreviews.joinToString(" • ") {
                NumeralFormatter.format(it, settings.numeralScript)
            }
            OccasionBannerPill(
                text = combinedPreview,
                isEveningPreview = true,
                compact = compact || bothBannersVisible
            )
        }
    }
}

@Composable
private fun OccasionBannerPill(
    text: String,
    isEveningPreview: Boolean = false,
    compact: Boolean = false
) {
    val palette = LocalClockPalette.current
    Box(
        modifier = Modifier
            .background(
                color = if (isEveningPreview) palette.surfaceElevated else palette.occasionBadgeBg,
                shape = RoundedCornerShape(10.dp)
            )
            .border(
                width = 1.dp,
                color = if (isEveningPreview) palette.secondaryAccent.copy(alpha = 0.7f) else palette.accent.copy(alpha = 0.5f),
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 12.dp, vertical = if (compact) 4.dp else 6.dp)
    ) {
        Text(
            text = text,
            color = palette.occasionBadgeText,
            fontSize = if (compact) 15.sp else 17.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun NextMilestoneCountdownCard(
    nextMilestone: PrayerMilestone?,
    countdown: Duration,
    settings: ClockSettings,
    compact: Boolean
) {
    val palette = LocalClockPalette.current
    val tabularStyle = LocalClockTypography.current.tabularDigits
    val countdownText = NumeralFormatter.formatCountdown(countdown, settings.numeralScript)
    val label = if (nextMilestone != null) {
        nextMilestone.remainingLabelAr(
            triggersAdhan = nextMilestone in settings.adhanTriggerMode.triggeredMilestones
        )
    } else {
        "أوقات الصلاة"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceElevated, RoundedCornerShape(14.dp))
            .border(1.5.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(horizontal = 18.dp, vertical = if (compact) 8.dp else 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = palette.onBackground,
            fontSize = if (compact) 19.sp else 21.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = countdownText,
                color = palette.accent,
                fontSize = if (compact) 26.sp else 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
                style = tabularStyle,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun PrayerMilestonesGrid(
    schedule: DailyPrayerSchedule?,
    visibleMilestones: List<PrayerMilestone>,
    nextMilestone: PrayerMilestone?,
    showRamadanImsak: Boolean,
    settings: ClockSettings,
    columns: Int,
    compact: Boolean
) {
    val palette = LocalClockPalette.current
    if (schedule == null) return

    val rows = visibleMilestones.chunked(columns)
    val cellSpacing = if (compact) 6.dp else 9.dp
    Column(verticalArrangement = Arrangement.spacedBy(cellSpacing)) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(cellSpacing)
            ) {
                rowItems.forEach { milestone ->
                    val isNext = milestone == nextMilestone
                    val isRamadanImsak = milestone == PrayerMilestone.IMSAK && showRamadanImsak
                    val bg = when {
                        isNext -> palette.highlightFill(palette.accent)
                        isRamadanImsak -> palette.highlightFill(palette.secondaryAccent)
                        else -> palette.surface
                    }
                    val borderColor = when {
                        isNext -> palette.accent
                        isRamadanImsak -> palette.secondaryAccent
                        else -> palette.border
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .background(bg, RoundedCornerShape(12.dp))
                            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                            .padding(horizontal = 8.dp, vertical = if (compact) 6.dp else 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = milestone.labelAr,
                            color = if (isNext) palette.accent else palette.onSurfaceMuted,
                            fontSize = if (compact) 14.sp else 16.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(if (compact) 2.dp else 4.dp))
                        Text(
                            text = NumeralFormatter.formatMilestoneTime(
                                schedule.timeOf(milestone),
                                settings.use24HourFormat,
                                settings.numeralScript
                            ),
                            color = palette.onBackground,
                            fontSize = if (compact) 18.sp else 20.sp,
                            fontWeight = FontWeight.Bold,
                            style = LocalClockTypography.current.tabularDigits,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun NowPlayingDuaBar(
    dua: PlaybackState.Dua,
    settings: ClockSettings
) {
    val palette = LocalClockPalette.current
    val item = dua.audio

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface, RoundedCornerShape(12.dp))
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = if (dua.isPlaying) "▶" else "❚❚",
                    color = palette.accent,
                    fontSize = 17.sp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = item.titleAr,
                    color = palette.onBackground,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.reciterAr.isNotBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "• ${item.reciterAr}",
                        color = palette.onSurfaceMuted,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = buildString {
                    append(if (item.tier == AudioTier.BUNDLED) "مدمج" else "بث")
                    if (settings.muted) append(" • مكتوم")
                    append(" • اضغط موافق للتحكم والنص")
                },
                color = palette.onSurfaceMuted,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        LinearProgressIndicator(
            progress = { dua.progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp),
            color = palette.accent,
            trackColor = palette.border
        )
    }
}
