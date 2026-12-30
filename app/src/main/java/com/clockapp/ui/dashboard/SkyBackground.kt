package com.clockapp.ui.dashboard

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.clockapp.ui.theme.SkyScene
import com.clockapp.ui.theme.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.random.Random

private const val HORIZON = 0.90f
private const val SUN_TOP = 0.10f
private const val LIGHT_SWITCH_MS = 2_000

private class Star(val x: Float, val y: Float, val radiusDp: Float, val alpha: Float)

private val stars: List<Star> = Random(1448).let { random ->
    List(90) {
        Star(
            x = random.nextFloat(),
            y = random.nextFloat() * HORIZON * 0.95f,
            radiusDp = 0.5f + random.nextFloat() * 0.8f,
            alpha = 0.25f + random.nextFloat() * 0.5f
        )
    }
}

/**
 * Fades quickly when the theme switches between light text and dark text, the only two moments of
 * the day when the scene jumps instead of drifting.
 */
@Composable
fun rememberFadedSkyScene(target: SkyScene?): SkyScene? {
    val memory = remember { LastSkyScenes() }
    val lightness by animateFloatAsState(
        targetValue = if (target?.palette?.isLight == true) 1f else 0f,
        animationSpec = tween(LIGHT_SWITCH_MS, easing = LinearOutSlowInEasing),
        label = "skyLightSwitch"
    )
    if (target == null) return null

    if (target.palette.isLight) memory.light = target else memory.dark = target
    val dark = memory.dark
    val light = memory.light
    if (dark == null || light == null || lightness <= 0f || lightness >= 1f) return target
    return target.copy(
        palette = lerp(dark.palette, light.palette, lightness),
        sky = lerp(dark.sky, light.sky, lightness)
    )
}

private class LastSkyScenes {
    var dark: SkyScene? = null
    var light: SkyScene? = null
}

/** Sky, stars, Sun and dunes behind the clock. The Sun crosses from right to left, the reading direction. */
@Composable
fun SkyBackground(scene: SkyScene, modifier: Modifier = Modifier) {
    // Its own layer, so the clock's constant redraws do not record the sky again.
    Canvas(modifier = modifier.fillMaxSize().graphicsLayer()) {
        val sky = scene.sky
        val horizonY = size.height * HORIZON
        drawRect(
            brush = Brush.verticalGradient(
                0f to sky.top,
                0.55f to sky.middle,
                HORIZON to sky.horizon,
                1f to sky.horizon
            )
        )

        if (sky.stars > 0f) {
            stars.forEach { star ->
                drawCircle(
                    color = Color.White.copy(alpha = star.alpha * sky.stars),
                    radius = star.radiusDp.dp.toPx(),
                    center = Offset(star.x * size.width, star.y * size.height)
                )
            }
        }

        val sunRadius = size.minDimension * 0.045f
        val sunX = size.width * (0.5f + 0.47f * cos(PI * scene.sunProgress).toFloat())
        val sunrisePositionY = horizonY + sunRadius
        val sunY = sunrisePositionY - (scene.sunHeight ?: 0f) * (sunrisePositionY - size.height * SUN_TOP)
        val sunCenter = Offset(sunX, sunY)

        if (sky.glow.alpha > 0f) {
            val glowRadius = size.minDimension * 0.6f
            drawCircle(
                brush = Brush.radialGradient(
                    0f to sky.glow,
                    0.2f to sky.glow.copy(alpha = sky.glow.alpha * 0.45f),
                    0.5f to sky.glow.copy(alpha = sky.glow.alpha * 0.12f),
                    1f to sky.glow.copy(alpha = 0f),
                    center = sunCenter,
                    radius = glowRadius
                ),
                radius = glowRadius,
                center = sunCenter
            )
        }
        if (scene.sunHeight != null) {
            drawCircle(color = sky.sun, radius = sunRadius, center = sunCenter)
        }

        drawDune(lerp(sky.horizon, sky.ground, 0.6f), rightY = HORIZON, middleY = 0.935f, leftY = HORIZON + 0.005f)
        drawDune(sky.ground, rightY = 0.965f, middleY = 0.925f, leftY = 0.96f)
    }
}

private fun DrawScope.drawDune(color: Color, rightY: Float, middleY: Float, leftY: Float) {
    val area: Size = size
    val path = Path().apply {
        moveTo(0f, leftY * area.height)
        cubicTo(
            area.width * 0.25f, leftY * area.height,
            area.width * 0.30f, middleY * area.height,
            area.width * 0.55f, middleY * area.height
        )
        cubicTo(
            area.width * 0.78f, middleY * area.height,
            area.width * 0.80f, rightY * area.height,
            area.width, rightY * area.height
        )
        lineTo(area.width, area.height)
        lineTo(0f, area.height)
        close()
    }
    drawPath(path, color)
}
