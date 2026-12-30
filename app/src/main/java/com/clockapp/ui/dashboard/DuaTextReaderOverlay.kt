package com.clockapp.ui.dashboard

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clockapp.ui.theme.ClockButton
import com.clockapp.audio.ActiveAudio
import com.clockapp.audio.AudioTier
import com.clockapp.data.DuaReadingText
import com.clockapp.ui.orientation.LocalResolvedOrientation
import com.clockapp.ui.theme.LocalClockPalette
import com.clockapp.ui.theme.LocalClockTypography
import kotlinx.coroutines.launch

/**
 * Expandable couch-readable Arabic Du'a text overlay.
 * Scrollable via logical D-pad Up/Down (works cleanly in 0°, 90°, and 270° modes)
 * and stacks its header vertically on narrow 9:16 screens.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DuaTextReaderOverlay(
    audio: ActiveAudio,
    readingText: DuaReadingText?,
    isPlaying: Boolean,
    onTogglePlayPause: () -> Unit,
    onSkip: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalClockPalette.current
    val typography = LocalClockTypography.current
    val isVertical = LocalResolvedOrientation.current.useVerticalLayout
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    val closeFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { closeFocus.requestFocus() }
    }

    val titleText = readingText?.titleAr ?: audio.titleAr
    val subtitleText = buildString {
        val attr = readingText?.attributionAr.orEmpty()
        if (attr.isNotBlank()) append(attr)
        if (audio.reciterAr.isNotBlank()) {
            if (isNotEmpty()) append(" • ")
            append(audio.reciterAr)
        }
        if (isNotEmpty()) append(" • ")
        append(if (audio.tier == AudioTier.BUNDLED) "مدمج" else "بث مباشر")
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background.copy(alpha = 0.95f))
            .padding(horizontal = if (isVertical) 32.dp else 44.dp, vertical = 32.dp)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionDown -> {
                        coroutineScope.launch { scrollState.animateScrollTo(scrollState.value + 160) }
                        true
                    }
                    Key.DirectionUp -> {
                        coroutineScope.launch { scrollState.animateScrollTo((scrollState.value - 160).coerceAtLeast(0)) }
                        true
                    }
                    else -> false
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.surface, RoundedCornerShape(20.dp))
                .border(1.5.dp, palette.border, RoundedCornerShape(20.dp))
                .padding(if (isVertical) 24.dp else 32.dp)
        ) {
            if (isVertical) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = titleText,
                        color = palette.accent,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = subtitleText,
                        color = palette.onSurfaceMuted,
                        fontSize = 17.sp
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ClockButton(onClick = onTogglePlayPause) {
                            Text(text = if (isPlaying) "إيقاف مؤقت" else "استئناف", fontSize = 17.sp)
                        }
                        ClockButton(onClick = onSkip) {
                            Text(text = "التالي", fontSize = 17.sp)
                        }
                        ClockButton(
                            onClick = onClose,
                            modifier = Modifier.focusRequester(closeFocus)
                        ) {
                            Text(text = "إغلاق", fontSize = 17.sp)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = titleText,
                            color = palette.accent,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = subtitleText,
                            color = palette.onSurfaceMuted,
                            fontSize = 18.sp
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ClockButton(onClick = onTogglePlayPause) {
                            Text(text = if (isPlaying) "إيقاف مؤقت" else "استئناف", fontSize = 18.sp)
                        }
                        ClockButton(onClick = onSkip) {
                            Text(text = "التالي", fontSize = 18.sp)
                        }
                        ClockButton(
                            onClick = onClose,
                            modifier = Modifier.focusRequester(closeFocus)
                        ) {
                            Text(text = "إغلاق", fontSize = 18.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(vertical = 8.dp)
            ) {
                Text(
                    text = readingText?.textAr ?: "لا يتوفر نص مكتوب لهذا الدعاء حالياً.",
                    color = palette.onBackground,
                    style = typography.readerBody,
                    textAlign = TextAlign.Start
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "استخدم الأسهم للأعلى وللأسفل للتمرير • اضغط رجوع للإغلاق",
                color = palette.onSurfaceMuted,
                fontSize = 16.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}
