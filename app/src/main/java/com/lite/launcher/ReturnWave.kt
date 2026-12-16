package com.lite.launcher

import android.animation.Animator
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.PointF
import android.graphics.RectF
import android.view.View
import android.view.animation.OvershootInterpolator
import kotlin.math.hypot
import kotlin.math.min

/**
 * The wave that plays when you come back to the home screen. Every item does the same small
 * scale-in with a tiny bounce; the only difference is that items farther from the app you came
 * from start a little later, so the wave spreads out from that app. There is no waiting before it starts.
 */
class ReturnWave(
    private val context: Context,
    private val clock: DepthClockView,
    private val rectOf: (View) -> RectF?
) {
    private var items: List<View> = emptyList()
    private val anims = ArrayList<Animator>()

    /** True while a wave is playing or waiting for its first item to start. */
    val running: Boolean get() = anims.any { it.isStarted }

    /** Hides the items and the clock so they can scale in. */
    fun prepare(list: List<View>) {
        reset()
        items = list
        items.forEach { v ->
            v.pivotX = v.width / 2f
            v.pivotY = v.height / 2f
            v.scaleX = FROM
            v.scaleY = FROM
            v.alpha = 0f
        }
        clock.zoomPx = -1f
        clock.zoomPy = -1f
        clock.zoom = FROM
        clock.digitAlpha = 0f
    }

    /** Plays the wave, spreading out from [origin]. */
    fun run(origin: PointF) {
        val dm = context.resources.displayMetrics
        val maxD = hypot(dm.widthPixels.toFloat(), dm.heightPixels.toFloat())
        val spring = OvershootInterpolator(1.1f)
        fun delayFor(v: View): Long {
            val r = rectOf(v) ?: return 0L
            return (hypot(r.centerX() - origin.x, r.centerY() - origin.y) / maxD * SPREAD_MS).toLong()
        }
        items.forEach { v ->
            val delay = delayFor(v)
            val grow = ObjectAnimator.ofPropertyValuesHolder(
                v,
                PropertyValuesHolder.ofFloat(View.SCALE_X, FROM, 1f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, FROM, 1f)
            ).apply { startDelay = delay; duration = DURATION_MS; interpolator = spring }
            val fade = ObjectAnimator.ofFloat(v, View.ALPHA, 0f, 1f).apply { startDelay = delay; duration = FADE_MS }
            anims += grow
            anims += fade
            grow.start()
            fade.start()
        }
        val clockAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = delayFor(clock)
            duration = DURATION_MS
            interpolator = spring
            addUpdateListener {
                val f = it.animatedValue as Float
                clock.zoom = FROM + (1f - FROM) * f
                clock.digitAlpha = min(1f, f * 3f)
            }
        }
        anims += clockAnim
        clockAnim.start()
    }

    /** Stops the wave and puts everything back to normal. */
    fun cancel() {
        anims.forEach { it.cancel() }
        anims.clear()
        reset()
    }

    private fun reset() {
        items.forEach {
            it.alpha = 1f
            it.scaleX = 1f
            it.scaleY = 1f
            it.translationX = 0f
            it.translationY = 0f
        }
        clock.digitAlpha = 1f
        clock.zoom = 1f
        clock.zoomPx = -1f
        clock.zoomPy = -1f
    }

    private companion object {
        const val FROM = 0.9f
        const val SPREAD_MS = 250f
        const val DURATION_MS = 480L
        const val FADE_MS = 180L
    }
}
