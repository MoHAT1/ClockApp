package com.clockapp.ui.clock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clockapp.domain.format.NumeralFormatter
import com.clockapp.domain.model.NumeralScript
import com.clockapp.ui.theme.ClockPalette
import com.clockapp.ui.theme.LocalClockPalette
import com.clockapp.ui.theme.LocalClockTypography
import java.time.LocalTime

/**
 * Decoupled Digital Clock Face supporting 12h (ص / م) & 24h formats,
 * toggleable seconds, tabular numerals (tnum), and responsive 16:9 / 9:16 sizing.
 */
@Composable
fun DigitalClockFace(
    time: LocalTime,
    numeralScript: NumeralScript,
    use24Hour: Boolean,
    showSeconds: Boolean,
    isMinimal: Boolean,
    isVerticalLayout: Boolean = false,
    modifier: Modifier = Modifier,
    palette: ClockPalette = LocalClockPalette.current
) {
    val parts = NumeralFormatter.formatClockParts(time, use24Hour, numeralScript)
    val tabularStyle = LocalClockTypography.current.tabularDigits

    val mainFontSize: TextUnit = when {
        isMinimal && isVerticalLayout -> if (showSeconds) 72.sp else 88.sp
        isMinimal -> if (showSeconds) 80.sp else 96.sp
        isVerticalLayout -> if (showSeconds) 46.sp else 56.sp
        else -> if (showSeconds) 44.sp else 52.sp
    }
    val secFontSize: TextUnit = when {
        isMinimal && isVerticalLayout -> 30.sp
        isMinimal -> 36.sp
        else -> 21.sp
    }
    val periodFontSize: TextUnit = when {
        isMinimal && isVerticalLayout -> 24.sp
        isMinimal -> 28.sp
        else -> 18.sp
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Keep HH:MM:SS reading strictly left-to-right even inside an RTL Arabic screen
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "${parts.hour}:${parts.minute}",
                    color = palette.onBackground,
                    fontSize = mainFontSize,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                    style = tabularStyle,
                    maxLines = 1,
                    softWrap = false
                )
                if (showSeconds) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = ":${parts.second}",
                        color = palette.accent,
                        fontSize = secFontSize,
                        fontWeight = FontWeight.SemiBold,
                        style = tabularStyle,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (parts.periodAr != null) {
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = parts.periodAr,
                        color = palette.secondaryAccent,
                        fontSize = periodFontSize,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
