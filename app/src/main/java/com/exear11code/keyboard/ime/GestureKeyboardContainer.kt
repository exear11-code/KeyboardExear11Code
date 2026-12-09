package com.exear11code.keyboard.ime

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.widget.FrameLayout
import kotlin.math.hypot

class GestureKeyboardContainer @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    var gestureEnabled: Boolean = false
    var onSwipeStart: ((Float, Float) -> Boolean)? = null
    var onSwipeMove: ((Float, Float) -> Unit)? = null
    var onSwipeEnd: (() -> Unit)? = null

    private var downX = 0f
    private var downY = 0f
    private var isSwiping = false
    private val swipeThresholdPx = 22f * resources.displayMetrics.density

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (!gestureEnabled) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                isSwiping = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isSwiping && hypot(ev.x - downX, ev.y - downY) > swipeThresholdPx) {
                    val canStart = onSwipeStart?.invoke(downX, downY) ?: false
                    if (canStart) {
                        isSwiping = true
                        onSwipeMove?.invoke(ev.x, ev.y)
                        return true
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isSwiping = false
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isSwiping) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                onSwipeMove?.invoke(event.x, event.y)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isSwiping = false
                onSwipeEnd?.invoke()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
