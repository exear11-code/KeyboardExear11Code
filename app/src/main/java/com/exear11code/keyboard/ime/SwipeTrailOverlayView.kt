package com.exear11code.keyboard.ime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

class SwipeTrailOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val path = Path()
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 18f
        color = 0x5500E5FF
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 7f
        color = 0xFF00E5FF.toInt()
    }
    private var hasTrail = false

    fun setTrailColor(accentColor: Int) {
        corePaint.color = accentColor
        glowPaint.color = (accentColor and 0x00FFFFFF) or 0x55000000
    }

    fun startTrail(x: Float, y: Float) {
        path.reset()
        path.moveTo(x, y)
        hasTrail = true
        invalidate()
    }

    fun addPoint(x: Float, y: Float) {
        if (!hasTrail) {
            startTrail(x, y)
            return
        }
        path.lineTo(x, y)
        invalidate()
    }

    fun clearTrail() {
        if (hasTrail) {
            path.reset()
            hasTrail = false
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (hasTrail) {
            canvas.drawPath(path, glowPaint)
            canvas.drawPath(path, corePaint)
        }
    }
}
