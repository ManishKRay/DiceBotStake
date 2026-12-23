package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.widget.LinearLayout
import kotlin.math.hypot

/**
 * Root container for the floating small window that lets users press and drag from ANY point
 * on the window without breaking normal button clicks, while letting dedicated resize handles
 * opt out of drag interception.
 */
class DraggableOverlayRoot @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.coerceAtLeast(8)
    private var downRawX = 0f
    private var downRawY = 0f
    private var isDragging = false
    private var ignoreGesture = false
    private var velocityTracker: VelocityTracker? = null

    var shouldIgnoreIntercept: ((MotionEvent) -> Boolean)? = null
    var onDragStart: (() -> Unit)? = null
    var onDragMove: ((dx: Int, dy: Int, rawX: Float, rawY: Float) -> Unit)? = null
    var onDragEnd: ((rawX: Float, rawY: Float, velocityX: Float) -> Unit)? = null

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                ignoreGesture = shouldIgnoreIntercept?.invoke(ev) == true
                isDragging = false
                downRawX = ev.rawX
                downRawY = ev.rawY
                resetVelocityTracker()
                if (!ignoreGesture) {
                    velocityTracker = VelocityTracker.obtain()?.apply { addMovement(ev) }
                }
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                if (ignoreGesture) return false
                velocityTracker?.addMovement(ev)
                val dist = hypot((ev.rawX - downRawX).toDouble(), (ev.rawY - downRawY).toDouble())
                if (dist > touchSlop) {
                    isDragging = true
                    onDragStart?.invoke()
                    return true
                }
                return false
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!isDragging) {
                    recycleVelocityTracker()
                }
                ignoreGesture = false
                return false
            }
        }
        return false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (ignoreGesture) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = ev.rawX
                downRawY = ev.rawY
                isDragging = false
                resetVelocityTracker()
                velocityTracker = VelocityTracker.obtain()?.apply { addMovement(ev) }
                onDragStart?.invoke()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (velocityTracker == null) {
                    velocityTracker = VelocityTracker.obtain()
                }
                velocityTracker?.addMovement(ev)
                val dx = (ev.rawX - downRawX).toInt()
                val dy = (ev.rawY - downRawY).toInt()
                if (!isDragging && hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                    isDragging = true
                }
                onDragMove?.invoke(dx, dy, ev.rawX, ev.rawY)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val vx = velocityTracker?.let { vt ->
                    vt.addMovement(ev)
                    vt.computeCurrentVelocity(1000)
                    vt.xVelocity
                } ?: 0f
                val wasDragging = isDragging
                isDragging = false
                ignoreGesture = false
                recycleVelocityTracker()
                if (wasDragging) {
                    onDragEnd?.invoke(ev.rawX, ev.rawY, vx)
                }
                return true
            }
        }
        return super.onTouchEvent(ev)
    }

    private fun resetVelocityTracker() {
        velocityTracker?.clear()
        velocityTracker?.recycle()
        velocityTracker = null
    }

    private fun recycleVelocityTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }

    override fun onDetachedFromWindow() {
        recycleVelocityTracker()
        super.onDetachedFromWindow()
    }
}
