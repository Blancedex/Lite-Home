package com.lite.launcher

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.RectF
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The update reveal. The home screen shakes with a rising tone, then the banner pops in like a ball and
 * shoves everything around it outward. Each item is pushed away from the ball, tilted and squished, then
 * springs back as a wave that spreads out from the banner's centre. The clock bends around the ball.
 */
class UpdateReveal(
    private val context: Context,
    private val banner: View,
    private val bannerParams: LinearLayout.LayoutParams,
    private val clock: DepthClockView,
    private val shaken: List<View>,
    private val pushed: List<View>,
    private val rectOf: (View) -> RectF?,
    private val onFinished: (popped: Boolean) -> Unit
) {
    private val d = context.resources.displayMetrics.density
    private val warp = WarpFx(clock)
    private var anim: ValueAnimator? = null
    private var popped = false

    /** How one item moves: ([ux], [uy]) points from the ball to the item, [reach] fades with distance, [delay] makes the wave. */
    private class Push(val view: View, val ux: Float, val uy: Float, val reach: Float, val delay: Float)

    /** Starts the reveal for a banner of height [full] with [gap] below it, centred on ([cx], [cy]). */
    fun start(full: Int, gap: Int, cx: Float, cy: Float) {
        popped = false
        val dm = context.resources.displayMetrics
        val screenW = dm.widthPixels.toFloat()
        val maxD = hypot(screenW, dm.heightPixels.toFloat())
        val pushes = pushed.map { v ->
            v.pivotX = v.width / 2f
            v.pivotY = v.height / 2f
            val r = rectOf(v)
            val dx = (r?.centerX() ?: cx) - cx
            val dy = (r?.centerY() ?: cy) - cy
            val dist = max(hypot(dx, dy), 1f)
            val k = dist / (0.55f * screenW)
            Push(v, dx / dist, dy / dist, 1f / (1f + k * k), dist / maxD * SPREAD_MS)
        }
        val clockRect = rectOf(clock)
        val clockX = cx - (clockRect?.left ?: 0f)
        val clockY = cy - (clockRect?.top ?: 0f)
        val total = SHAKE_MS + POP_MS + SPREAD_MS + SETTLE_MS
        playWhine(SHAKE_MS.toInt())
        buzzBuildUp()
        val pop = OvershootInterpolator(1.2f)
        anim = ValueAnimator.ofFloat(0f, total).apply {
            duration = total.toLong()
            interpolator = LinearInterpolator()
            addUpdateListener { ua ->
                val t = ua.animatedValue as Float
                if (t < SHAKE_MS) {
                    shake(t)
                } else {
                    if (!popped) showBanner(full, gap)
                    val s = t - SHAKE_MS
                    val f = min(1f, s / POP_MS)
                    val sc = 0.3f + 0.7f * pop.getInterpolation(f)
                    banner.scaleX = sc
                    banner.scaleY = sc
                    banner.alpha = min(1f, f * 4f)
                    pushes.forEach { p -> push(p, envelope(s - p.delay) * p.reach) }
                    bendClock(clockX, clockY, envelope(s))
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) = finish()
            })
            start()
        }
    }

    /** Stops the reveal where it is and tidies everything up. */
    fun cancel() {
        anim?.cancel()
    }

    // The shake before the pop grows stronger the closer it gets.
    private fun shake(t: Float) {
        val p = t / SHAKE_MS
        val amp = (1.2f + 8f * p * p) * d
        val dx = (sin(t * 0.11f) * amp)
        val dy = (cos(t * 0.15f) * amp * 0.6f)
        shaken.forEach { it.translationX = dx; it.translationY = dy }
    }

    private fun showBanner(full: Int, gap: Int) {
        popped = true
        shaken.forEach { it.translationX = 0f; it.translationY = 0f }
        bannerParams.height = full
        bannerParams.bottomMargin = gap
        banner.visibility = View.VISIBLE
        banner.scaleX = 0.3f
        banner.scaleY = 0.3f
        banner.alpha = 0f
        banner.layoutParams = bannerParams
        banner.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    /** Push strength over time: grows during the pop, then a damped spring that overshoots a little and settles. */
    private fun envelope(s: Float): Float = when {
        s <= 0f -> 0f
        s < POP_MS -> 1f - (1f - s / POP_MS) * (1f - s / POP_MS)
        else -> {
            val u = (s - POP_MS) / 1000f
            exp(-6.5f * u) * cos(13f * u)
        }
    }

    // Pushed away from the ball, tilted, and squished along the push direction.
    private fun push(p: Push, e: Float) {
        val v = p.view
        val dist = e * 34f * d
        v.translationX = p.ux * dist
        v.translationY = p.uy * dist
        v.rotation = e * 7f * p.ux
        val ax = abs(p.ux)
        val ay = abs(p.uy)
        v.scaleX = 1f - 0.16f * e * ax + 0.05f * e * ay
        v.scaleY = 1f - 0.16f * e * ay + 0.05f * e * ax
    }

    // On Android 13+ the clock really bends around the ball; older versions just nudge it up.
    private fun bendClock(x: Float, y: Float, e: Float) {
        if (warp.supported) warp.set(x, y, 320f * d, 70f * d * e, 0f, 1f, 0f) else clock.translationY = -18f * d * e
    }

    private fun finish() {
        shaken.forEach { it.translationX = 0f; it.translationY = 0f }
        pushed.forEach {
            it.translationX = 0f
            it.translationY = 0f
            it.rotation = 0f
            it.scaleX = 1f
            it.scaleY = 1f
        }
        warp.clear()
        clock.translationY = 0f
        banner.scaleX = 1f
        banner.scaleY = 1f
        if (popped) {
            banner.alpha = 1f
        } else {
            bannerParams.height = 0
            bannerParams.bottomMargin = 0
            banner.visibility = View.GONE
        }
        anim = null
        onFinished(popped)
    }

    // A 180 Hz -> 900 Hz exponential sweep followed by a 1.5 kHz pop, played from a background thread.
    private fun playWhine(ms: Int) {
        Thread {
            try {
                val sr = 22050
                val whine = sr * ms / 1000
                val pop = sr * 140 / 1000
                val buf = ShortArray(whine + pop)
                var ph = 0.0
                for (i in 0 until whine) {
                    val p = i / whine.toDouble()
                    val f = 180.0 * Math.pow(5.0, p)
                    ph += 2.0 * Math.PI * f / sr
                    val env = Math.min(1.0, p * 14.0) * (0.25 + 0.75 * p)
                    buf[i] = (Math.sin(ph) * env * 8000.0).toInt().toShort()
                }
                for (i in 0 until pop) {
                    val t = i / sr.toDouble()
                    buf[whine + i] = (Math.sin(2.0 * Math.PI * 1500.0 * t) * Math.exp(-t * 32.0) * 11000.0).toInt().toShort()
                }
                val at = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(buf.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                at.write(buf, 0, buf.size)
                at.play()
                Thread.sleep(ms + 400L)
                at.release()
            } catch (_: Throwable) {}
        }.start()
    }

    // Twelve pulses that get stronger, in step with the shake.
    @Suppress("DEPRECATION")
    private fun buzzBuildUp() {
        try {
            val v = context.getSystemService(Vibrator::class.java) ?: return
            val n = 12
            val timings = LongArray(n * 2) { if (it % 2 == 0) 32L else 68L }
            val amps = IntArray(n * 2) { if (it % 2 == 0) 40 + 215 * (it / 2) / (n - 1) else 0 }
            v.vibrate(VibrationEffect.createWaveform(timings, amps, -1))
        } catch (_: Throwable) {}
    }

    private companion object {
        const val SHAKE_MS = 1200f
        const val POP_MS = 350f
        const val SPREAD_MS = 250f
        const val SETTLE_MS = 700f
    }
}
