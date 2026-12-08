package com.exear11code.keyboard.theme

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import androidx.core.graphics.ColorUtils

object ThemeDrawableFactory {

    fun buildKeyboardBackground(config: ThemeConfig): Drawable {
        return if (config.useGradient) {
            GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(config.bgColor, config.bgGradientEndColor)
            )
        } else {
            GradientDrawable().apply {
                setColor(config.bgColor)
            }
        }
    }

    fun buildKeyDrawable(
        context: Context,
        config: ThemeConfig,
        baseColor: Int,
        pressedColor: Int
    ): Drawable {
        val radiusPx = dpToPx(context, config.cornerRadiusDp)
        val alpha = ((config.keyOpacityPercent / 100f) * 255).toInt().coerceIn(85, 255)
        val effectiveBase = ColorUtils.setAlphaComponent(baseColor, alpha)
        val effectivePressed = ColorUtils.setAlphaComponent(pressedColor, alpha)

        val normalDrawable: Drawable = if (config.shadow3dEnabled) {
            val shadow = GradientDrawable().apply {
                setColor(ColorUtils.setAlphaComponent(config.shadowColor, alpha))
                cornerRadius = radiusPx
            }
            val face = GradientDrawable().apply {
                setColor(effectiveBase)
                cornerRadius = radiusPx
                if (config.neonEnabled) {
                    setStroke(dpToPx(context, 1.3f).toInt(), config.neonColor)
                }
            }
            LayerDrawable(arrayOf(shadow, face)).apply {
                setLayerInset(1, 0, 0, 0, dpToPx(context, 1.8f).toInt())
            }
        } else {
            GradientDrawable().apply {
                setColor(effectiveBase)
                cornerRadius = radiusPx
                if (config.neonEnabled) {
                    setStroke(dpToPx(context, 1.3f).toInt(), config.neonColor)
                }
            }
        }

        val pressedDrawable = GradientDrawable().apply {
            setColor(effectivePressed)
            cornerRadius = radiusPx
            if (config.neonEnabled) {
                setStroke(dpToPx(context, 1.8f).toInt(), config.neonColor)
            }
        }

        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressedDrawable)
            addState(intArrayOf(), normalDrawable)
        }
    }

    fun resolveTypeface(fontStyleId: String): Typeface {
        return when (KeyFontStyle.fromId(fontStyleId)) {
            KeyFontStyle.SANS -> Typeface.SANS_SERIF
            KeyFontStyle.MONO -> Typeface.MONOSPACE
            KeyFontStyle.SERIF -> Typeface.SERIF
            KeyFontStyle.BOLD -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }

    fun lightenOrDarken(color: Int, factor: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[2] = (hsv[2] * factor).coerceIn(0f, 1f)
        return Color.HSVToColor(Color.alpha(color), hsv)
    }

    fun dpToPx(context: Context, dp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, context.resources.displayMetrics)
}
