package com.clockapp.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clockapp.ui.theme.ClockButton
import com.clockapp.audio.PlaybackState
import com.clockapp.data.ClockSettings
import com.clockapp.domain.format.NumeralFormatter
import com.clockapp.domain.model.NumeralScript
import com.clockapp.ui.theme.LocalClockPalette

@Immutable
data class DashboardActions(
    val onShowDock: () -> Unit,
    val onHideDock: () -> Unit,
    val onOpenReader: () -> Unit,
    val onCloseReader: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onToggleScreenLayout: () -> Unit,
    val onCycleOrientation: () -> Unit,
    val onToggleNumeralScript: () -> Unit,
    val onHijriMinus: () -> Unit,
    val onHijriPlus: () -> Unit,
    val onToggleDuaPlay: () -> Unit,
    val onSkipDua: () -> Unit,
    val onToggleMute: () -> Unit,
    val onDismissAdhan: () -> Unit
)

/**
 * Auto-hiding TV remote Quick Action Dock triggered by OK/D-pad input.
 * All digits route through NumeralFormatter uniformly.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickActionDock(
    settings: ClockSettings,
    playbackState: PlaybackState,
    hasActiveDuaText: Boolean,
    actions: DashboardActions,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalClockPalette.current
    val script = settings.numeralScript
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { firstFocus.requestFocus() }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.surface.copy(alpha = 0.97f), RoundedCornerShape(20.dp))
            .border(1.5.dp, palette.accent.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
            .padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val offsetFormatted = NumeralFormatter.formatInt(settings.hijriOffsetDays, script)
        val orientationLabel = NumeralFormatter.format(settings.displayOrientation.labelAr, script)
        Text(
            text = "التحكم السريع • فرق الهلال: $offsetFormatted • $orientationLabel",
            color = palette.accent,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            DockActionButton(
                label = settings.screenLayout.labelAr,
                modifier = Modifier.focusRequester(firstFocus),
                onFocused = onInteraction,
                onClick = { onInteraction(); actions.onToggleScreenLayout() }
            )
            DockActionButton(
                label = "الاتجاه",
                onFocused = onInteraction,
                onClick = { onInteraction(); actions.onCycleOrientation() }
            )
            DockActionButton(
                label = if (script == NumeralScript.EASTERN_ARABIC) "٠١٢٣" else "0123",
                onFocused = onInteraction,
                onClick = { onInteraction(); actions.onToggleNumeralScript() }
            )
            DockActionButton(
                label = NumeralFormatter.format("الهجري -1", script),
                onFocused = onInteraction,
                onClick = { onInteraction(); actions.onHijriMinus() }
            )
            DockActionButton(
                label = NumeralFormatter.format("الهجري +1", script),
                onFocused = onInteraction,
                onClick = { onInteraction(); actions.onHijriPlus() }
            )
            DockActionButton(
                label = when {
                    playbackState is PlaybackState.Dua && playbackState.isPlaying -> "إيقاف الدعاء"
                    playbackState is PlaybackState.Dua -> "استئناف الدعاء"
                    playbackState is PlaybackState.PendingDua -> "تشغيل الدعاء التالي"
                    else -> "تشغيل دعاء"
                },
                onFocused = onInteraction,
                onClick = { onInteraction(); actions.onToggleDuaPlay() }
            )
            if (playbackState is PlaybackState.Dua || playbackState is PlaybackState.PendingDua) {
                DockActionButton(
                    label = "الدعاء التالي",
                    onFocused = onInteraction,
                    onClick = { onInteraction(); actions.onSkipDua() }
                )
            }
            if (hasActiveDuaText) {
                DockActionButton(
                    label = "نص الدعاء",
                    onFocused = onInteraction,
                    onClick = { onInteraction(); actions.onHideDock(); actions.onOpenReader() }
                )
            }
            DockActionButton(
                label = if (settings.muted) "إلغاء الكتم" else "كتم الصوت",
                onFocused = onInteraction,
                onClick = { onInteraction(); actions.onToggleMute() }
            )
            DockActionButton(
                label = "الإعدادات",
                onFocused = onInteraction,
                onClick = { onInteraction(); actions.onHideDock(); actions.onOpenSettings() }
            )
        }
    }
}

@Composable
private fun DockActionButton(
    label: String,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ClockButton(
        onClick = onClick,
        modifier = modifier.onFocusChanged { if (it.isFocused) onFocused() }
    ) {
        Text(
            text = label,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
