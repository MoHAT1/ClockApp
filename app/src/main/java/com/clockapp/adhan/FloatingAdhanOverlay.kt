package com.clockapp.adhan

import android.content.Context
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import com.clockapp.domain.model.DisplayOrientation
import com.clockapp.domain.model.ThemePaletteId
import com.clockapp.domain.model.resolveOrientation
import com.clockapp.domain.prayer.PrayerMilestone

data class OverlayBannerColors(
    val backgroundArgb: Int,
    val borderArgb: Int,
    val textArgb: Int
) {
    companion object {
        fun forPalette(paletteId: ThemePaletteId): OverlayBannerColors = when (paletteId) {
            // The banner covers other TV apps, where the time-of-day sky is not visible.
            ThemePaletteId.DYNAMIC_SKY,
            ThemePaletteId.MIDNIGHT_GOLD -> OverlayBannerColors(
                backgroundArgb = 0xEE070B14.toInt(),
                borderArgb = 0xFFD9B15F.toInt(),
                textArgb = 0xFFF4F1EA.toInt()
            )
            ThemePaletteId.NAJAF_EMERALD -> OverlayBannerColors(
                backgroundArgb = 0xEE050E0C.toInt(),
                borderArgb = 0xFF28B98B.toInt(),
                textArgb = 0xFFF2F5F2.toInt()
            )
            ThemePaletteId.PURE_OBSIDIAN -> OverlayBannerColors(
                backgroundArgb = 0xEE000000.toInt(),
                borderArgb = 0xFFD6B87A.toInt(),
                textArgb = 0xFFF5F3EE.toInt()
            )
        }
    }
}

/**
 * Opt-in floating Adhan banner shown over other TV apps ONLY when explicitly enabled
 * and SYSTEM_ALERT_WINDOW is granted. Swaps measured bounds when rotated 90°/270° and uses
 * physical Gravity.RIGHT/LEFT (never RTL-flipped END/START) so vertical TVs never clip or invert.
 */
class FloatingAdhanOverlay(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: View? = null

    fun showIfPermitted(
        milestone: PrayerMilestone,
        orientation: DisplayOrientation,
        colors: OverlayBannerColors
    ) {
        if (!Settings.canDrawOverlays(context)) return
        dismiss()

        val metrics = context.resources.displayMetrics
        val resolved = resolveOrientation(orientation, metrics.widthPixels, metrics.heightPixels)
        val rotationDeg = resolved.canvasRotationDegrees

        val banner = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(colors.backgroundArgb)
                cornerRadius = dp(16f)
                setStroke(dp(2f).toInt(), colors.borderArgb)
            }
            setPadding(dp(28f).toInt(), dp(16f).toInt(), dp(28f).toInt(), dp(16f).toInt())
        }

        val label = TextView(context).apply {
            text = "حان الآن موعد أذان ${milestone.labelAr}"
            setTextColor(colors.textArgb)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            isSingleLine = true
        }
        banner.addView(label)

        val rotatedHost = RotatedOverlayHost(context, rotationDeg).apply {
            addView(banner)
        }

        val physicalGravity = physicalBannerGravity(rotationDeg)
        val marginPx = dp(32f).toInt()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = physicalGravity
            when (rotationDeg.toInt()) {
                90, 270 -> {
                    x = marginPx
                    y = 0
                }
                else -> {
                    x = 0
                    y = marginPx
                }
            }
        }

        runCatching {
            windowManager.addView(rotatedHost, params)
            rootView = rotatedHost
        }
    }

    fun dismiss() {
        val current = rootView ?: return
        runCatching { windowManager.removeViewImmediate(current) }
        rootView = null
    }

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics)

    companion object {
        /**
         * Uses physical Gravity.RIGHT / Gravity.LEFT (not RTL-dependent END/START) so a
         * 90° CW canvas anchors to the physical right edge (top of vertically mounted TV)
         * and 270° CCW anchors to the physical left edge (top of oppositely mounted TV).
         */
        @Suppress("RtlHardcoded")
        fun physicalBannerGravity(rotationDegrees: Float): Int = when (((rotationDegrees.toInt() % 360) + 360) % 360) {
            90 -> Gravity.RIGHT or Gravity.CENTER_VERTICAL
            270 -> Gravity.LEFT or Gravity.CENTER_VERTICAL
            else -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
        }
    }
}

private class RotatedOverlayHost(
    context: Context,
    private val rotationDegrees: Float
) : ViewGroup(context) {

    private val swapAxes: Boolean = (((rotationDegrees.toInt() % 180) + 180) % 180) != 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (childCount == 0) {
            setMeasuredDimension(0, 0)
            return
        }
        val child = getChildAt(0)
        val unspec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        child.measure(unspec, unspec)
        if (swapAxes) {
            setMeasuredDimension(child.measuredHeight, child.measuredWidth)
        } else {
            setMeasuredDimension(child.measuredWidth, child.measuredHeight)
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        if (childCount == 0) return
        val child = getChildAt(0)
        val w = r - l
        val h = b - t
        val cw = child.measuredWidth
        val ch = child.measuredHeight
        val left = (w - cw) / 2
        val top = (h - ch) / 2
        child.layout(left, top, left + cw, top + ch)
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (rotationDegrees == 0f) {
            super.dispatchDraw(canvas)
            return
        }
        canvas.save()
        canvas.rotate(rotationDegrees, width / 2f, height / 2f)
        super.dispatchDraw(canvas)
        canvas.restore()
    }
}
