package com.clockapp.ui.theme

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.LocalContentColor as TvLocalContentColor

/**
 * TV button whose content color also reaches the regular Material 3 `Text` used across the app.
 *
 * The TV and regular Material libraries keep separate content colors, so a Material 3 `Text`
 * placed directly in a TV `Button` falls back to black and is unreadable on dark palettes.
 */
@Composable
fun ClockButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val palette = LocalClockPalette.current
    // The default 1.1x focus growth covers neighbours and gets cut off by scrolling containers.
    Button(
        onClick = onClick,
        modifier = modifier,
        scale = ButtonDefaults.scale(focusedScale = 1.03f),
        // The default fill nearly disappears on the white cards of a light palette.
        colors = if (palette.isLight) {
            ButtonDefaults.colors(
                containerColor = palette.border.copy(alpha = 0.5f),
                contentColor = palette.onBackground
            )
        } else {
            ButtonDefaults.colors()
        }
    ) {
        CompositionLocalProvider(LocalContentColor provides TvLocalContentColor.current) {
            content()
        }
    }
}
