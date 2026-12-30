package com.clockapp.ui.dashboard

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clockapp.ui.theme.ClockButton
import com.clockapp.domain.prayer.PrayerMilestone
import com.clockapp.ui.orientation.LocalResolvedOrientation
import com.clockapp.ui.theme.LocalClockPalette
import kotlinx.coroutines.delay

private val shiaAdhanLines = listOf(
    "اللهُ أَكْبَرُ • اللهُ أَكْبَرُ",
    "أَشْهَدُ أَنْ لَا إِلَهَ إِلَّا اللهُ",
    "أَشْهَدُ أَنَّ مُحَمَّداً رَسُولُ اللهِ",
    "أَشْهَدُ أَنَّ عَلِيّاً وَلِيُّ اللهِ",
    "حَيَّ عَلَى الصَّلَاةِ",
    "حَيَّ عَلَى الْفَلَاحِ",
    "حَيَّ عَلَى خَيْرِ الْعَمَلِ",
    "اللهُ أَكْبَرُ • لَا إِلَهَ إِلَّا اللهُ"
)

/**
 * Dedicated full-screen Adhan View adapted for both 16:9 Horizontal (compact 2-column lines
 * fitting 540dp TV height with zero clipping) and 9:16 Vertical (stacked single column).
 */
@Composable
fun AdhanView(
    milestone: PrayerMilestone,
    cityNameAr: String,
    reciterAr: String,
    isTest: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalClockPalette.current
    val isVertical = LocalResolvedOrientation.current.useVerticalLayout
    val dismissFocus = remember { FocusRequester() }

    val infiniteTransition = rememberInfiniteTransition(label = "adhanPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    LaunchedEffect(Unit) {
        delay(150)
        runCatching { dismissFocus.requestFocus() }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseRadius = size.minDimension * 0.28f
            drawCircle(
                color = palette.accent.copy(alpha = 0.14f),
                radius = baseRadius * pulse,
                style = Stroke(width = 4f)
            )
            drawCircle(
                color = palette.secondaryAccent.copy(alpha = 0.10f),
                radius = baseRadius * (pulse * 1.25f),
                style = Stroke(width = 2.5f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isVertical) 36.dp else 48.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (isTest) {
                Text(
                    text = "وضع التجربة",
                    color = palette.secondaryAccent,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            Text(
                text = "حان الآن موعد أذان ${milestone.labelAr}",
                color = palette.accent,
                fontSize = if (isVertical) 40.sp else 38.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            val subtitle = when {
                reciterAr.isBlank() -> cityNameAr
                else -> "$cityNameAr • بصوت $reciterAr"
            }
            Text(
                text = subtitle,
                color = palette.onSurfaceMuted,
                fontSize = 20.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(if (isVertical) 28.dp else 20.dp))

            if (isVertical) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    shiaAdhanLines.forEach { line ->
                        Text(
                            text = line,
                            color = palette.onBackground.copy(alpha = 0.92f),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                // 2-column layout fits all 8 Twelver Shia Adhan phrases comfortably inside 540dp TV height
                Column(
                    modifier = Modifier.fillMaxWidth(0.88f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    shiaAdhanLines.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp)
                        ) {
                            pair.forEach { line ->
                                Text(
                                    text = line,
                                    color = palette.onBackground.copy(alpha = 0.92f),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (isVertical) 32.dp else 22.dp))

            ClockButton(
                onClick = onDismiss,
                modifier = Modifier.focusRequester(dismissFocus)
            ) {
                Text(
                    text = "إغلاق الأذان (رجوع)",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
