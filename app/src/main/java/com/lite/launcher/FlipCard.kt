package com.lite.launcher

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.sign

class FlipCard(
    context: Context,
    private var front: View,
    private var back: View,
    private val onFlip: (Int) -> Unit
) : FrameLayout(context) {

    var face = 0
        private set

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var startX = 0f
    private var dragging = false
    private var blocked = false
    private var velocityTracker: VelocityTracker? = null
    private var settleAnimator: ValueAnimator? = null

    private val directionSign = 1f

    init {
        addView(front, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(back, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        cameraDistance = 8000f * context.resources.displayMetrics.density
        setFace(0)
    }

    fun setFaces(newFront: View, newBack: View) {
        settleAnimator?.cancel()
        removeAllViews()
        (newFront.parent as? ViewGroup)?.removeView(newFront)
        (newBack.parent as? ViewGroup)?.removeView(newBack)
        front = newFront
        back = newBack
        addView(front, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(back, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        renderAngle(0f)
    }

    fun setFace(targetFace: Int) {
        settleAnimator?.cancel()
        face = targetFace.coerceIn(0, 1)
        renderAngle(0f)
    }

    private fun renderAngle(angleDegrees: Float) {
        val pastHalfway = abs(angleDegrees) > 90f
        val visibleFace = if (pastHalfway) 1 - face else face
        front.visibility = if (visibleFace == 0) VISIBLE else INVISIBLE
        back.visibility = if (visibleFace == 1) VISIBLE else INVISIBLE
        // Counter-rotate past 90 degrees so the revealed back face renders unmirrored.
        rotationY = directionSign * (if (pastHalfway) angleDegrees - 180f * sign(angleDegrees) else angleDegrees)
    }

    fun demoFlip() {
        if (dragging || settleAnimator?.isRunning == true) return
        settle(0f, 180f)
    }

    private fun maybeStartDrag(event: MotionEvent): Boolean {
        if (dragging || blocked) return dragging
        val dx = event.rawX - downX
        val dy = event.rawY - downY
        if (abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.2f) {
            dragging = true
            startX = event.rawX
            velocityTracker?.recycle()
            velocityTracker = VelocityTracker.obtain()
            parent?.requestDisallowInterceptTouchEvent(true)
            return true
        }
        return false
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                dragging = false
                blocked = settleAnimator?.isRunning == true
                if (blocked) return true
            }
            MotionEvent.ACTION_MOVE -> if (maybeStartDrag(event)) return true
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (blocked) {
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                blocked = false
            }
            return true
        }
        if (!dragging) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    dragging = false
                    blocked = settleAnimator?.isRunning == true
                    return true
                }
                MotionEvent.ACTION_MOVE -> if (!maybeStartDrag(event)) return true
                else -> return true
            }
        }
        velocityTracker?.addMovement(event)
        val cardWidth = width.coerceAtLeast(1).toFloat()
        val angleDegrees = ((event.rawX - startX) / cardWidth * 180f).coerceIn(-180f, 180f)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> renderAngle(angleDegrees)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                var vx = 0f
                velocityTracker?.let {
                    it.computeCurrentVelocity(1000)
                    vx = it.xVelocity
                    it.recycle()
                }
                velocityTracker = null
                val direction = if (abs(angleDegrees) > 20f) sign(angleDegrees) else sign(vx)
                val isFlick = abs(vx) > 1100f && sign(vx) == direction && abs(angleDegrees) > 8f
                val shouldComplete = event.actionMasked == MotionEvent.ACTION_UP &&
                    direction != 0f &&
                    (abs(angleDegrees) > 75f || isFlick)
                settle(angleDegrees, if (shouldComplete) direction * 180f else 0f)
            }
        }
        return true
    }

    private fun settle(fromDegrees: Float, toDegrees: Float) {
        settleAnimator?.cancel()
        settleAnimator = ValueAnimator.ofFloat(fromDegrees, toDegrees).apply {
            duration = (140 + 260 * abs(toDegrees - fromDegrees) / 180f).toLong()
            interpolator = DecelerateInterpolator(1.3f)
            addUpdateListener { renderAngle(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled) return
                    if (abs(toDegrees) > 90f) {
                        face = 1 - face
                        renderAngle(0f)
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onFlip(face)
                    } else {
                        renderAngle(0f)
                    }
                }
            })
            start()
        }
    }
}
