package com.lite.launcher

import android.content.Context
import android.graphics.*
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The A-Z strip on the right edge. At rest it is a plain vertical column. While a finger is on it,
 * the strip slides to the finger and bends toward it in a smooth arc, with a bubble next to the active letter.
 * Labels: "*" = favorites (star), "°" = menu, anything else = a letter.
 */
class DrawerStrip(ctx: Context) : View(ctx) {
    var labels: List<String> = emptyList()
        set(v) { field = v; invalidate() }
    var onStart: (() -> Unit)? = null
    var haptics = true // tick as the finger crosses each letter
    var onFocus: ((Int) -> Unit)? = null
    var onEnd: ((Int) -> Unit)? = null // index, or -1 if the touch was cancelled

    private val d = ctx.resources.displayMetrics.density
    private var top = 0f
    private var itemH = 0f
    private var dragging = false
    private var downY = 0f
    var bendGain = 1.5f // how far the strip swings toward the finger
    var resist = 0.04f  // 0 = follows the finger fully, 1 = does not move at all
    private var idx = -1
    private var bendT = 0f; private var apexT = 0f; private var tyT = 0f
    private var bend = 0f
    private var apex = 0f; private var ty = 0f
    private var bubble = 0f

    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
        setShadowLayer(4 * d, 0f, 0f, 0xB0000000.toInt())
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = Color.WHITE; strokeWidth = 1.6f * d; strokeJoin = Paint.Join.ROUND
        setShadowLayer(4 * d, 0f, 0f, 0xB0000000.toInt())
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val darkLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.BLACK; strokeWidth = 2f * d; strokeJoin = Paint.Join.ROUND }

    /** Soft shadows behind the letters and the bubble (can be turned off in the home menu). */
    var shadows = true
        set(v) { field = v; applyShadow(); invalidate() }

    private fun applyShadow() {
        if (shadows) {
            text.setShadowLayer(6 * d, 0f, d, 0xE6000000.toInt()); line.setShadowLayer(6 * d, 0f, d, 0xE6000000.toInt())
            fill.setShadowLayer(10 * d, 0f, 2 * d, 0xAA000000.toInt())
        } else { text.clearShadowLayer(); line.clearShadowLayer(); fill.clearShadowLayer() }
    }

    init { applyShadow() }

    /** Sets the area the strip may use; letters are spaced at most 17dp apart and sit at the bottom of it. */
    fun setRegion(areaTop: Float, areaBottom: Float) {
        val n = max(labels.size, 1)
        itemH = min(17f * d, (areaBottom - areaTop) / n)
        top = areaBottom - itemH * n
        updateExclusion()
        invalidate()
    }

    private fun updateExclusion() {
        val n = labels.size
        if (width > 0 && n > 0 && itemH > 0f) systemGestureExclusionRects = listOf(Rect((width - 72 * d).toInt(), (top - 8 * d).toInt(), width, (top + n * itemH + 8 * d).toInt()))
    }

    private fun restX() = width - 25f * d

    // how far a letter follows the bend, by its distance in letters from the active one
    private fun follow(dist: Float): Float {
        if (dist >= 15f) return 0f
        return (0.5f * (1f + cos(Math.PI.toFloat() * dist / 15f))).pow(1.3f)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        updateExclusion()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val n = labels.size
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (n == 0 || itemH <= 0f) return false
                if (e.x < width - 64 * d || e.y < top - 12 * d || e.y > top + n * itemH + 12 * d) return false
                dragging = true; idx = -1; downY = e.y
                parent?.requestDisallowInterceptTouchEvent(true)
                onStart?.invoke()
                update(e, true)
                postInvalidateOnAnimation()
                return true
            }
            MotionEvent.ACTION_MOVE -> if (dragging) update(e, false)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                dragging = false
                tyT = 0f
                val i = if (e.actionMasked == MotionEvent.ACTION_UP) idx else -1
                onEnd?.invoke(i)
                postInvalidateOnAnimation()
            }
        }
        return dragging
    }

    @Suppress("DEPRECATION")
    private fun update(e: MotionEvent, first: Boolean) {
        val n = labels.size
        val k = 1f - resist
        val ey = downY + (e.y - downY) * k
        val i = ((ey - top) / itemH).toInt().coerceIn(0, n - 1)
        if (i != idx) {
            idx = i
            if (haptics) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING)
            onFocus?.invoke(i)
        }
        bendT = ((restX() - (e.x - 30 * d)) * bendGain * k).coerceIn(0f, restX() - 40 * d)
        apexT = ((ey - top) / itemH - 0.5f).coerceIn(0f, (n - 1).toFloat())
        tyT = 0f // the strip never slides up or down, it only bends
        if (first) { apex = apexT; ty = tyT }
        invalidate()
    }

    private fun star(c: Canvas, cx: Float, cy: Float, r: Float, p: Paint) {
        val path = Path()
        for (k in 0 until 10) {
            val rad = if (k % 2 == 0) r else r * 0.42f
            val a = -Math.PI / 2 + k * Math.PI / 5
            val x = cx + (rad * Math.cos(a)).toFloat(); val y = cy + (rad * Math.sin(a)).toFloat()
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        c.drawPath(path, p)
    }

    private fun mark(c: Canvas, label: String, x: Float, y: Float, scale: Float) {
        when (label) {
            "*" -> star(c, x, y, 6.5f * d * scale, line)
            "°" -> c.drawCircle(x, y, 3.4f * d * scale, line)
            else -> {
                text.textSize = 13f * d * scale
                c.drawText(label, x, y - (text.ascent() + text.descent()) / 2, text)
            }
        }
    }

    override fun onDraw(c: Canvas) {
        val n = labels.size
        if (n == 0 || itemH <= 0f) return
        // animate
        val target = if (dragging) bendT else 0f
        bend += (target - bend) * (if (dragging) 0.35f else 0.18f) // smooth ease, no bounce
        apex += (apexT - apex) * 0.5f
        ty += (tyT - ty) * 0.5f
        bubble += ((if (dragging) 1f else 0f) - bubble) * 0.35f

        val rx = restX()
        val grow = min(1f, bend / (30f * d))
        for (j in 0 until n) {
            val f = follow(abs(j - apex))
            mark(c, labels[j], rx - bend * f, top + (j + 0.5f) * itemH + ty, 1f + 0.3f * f * grow)
        }
        if (bubble > 0.03f && idx in 0 until n) {
            val f = follow(abs(idx - apex))
            val bx = rx - bend * f - 34f * d
            val by = top + (apex + 0.5f) * itemH + ty
            val rr = 22f * d * (0.6f + 0.4f * bubble)
            fill.color = Color.argb((235 * bubble).toInt(), 238, 238, 238)
            c.drawCircle(bx, by, rr, fill)
            when (val lb = labels[idx]) {
                "*" -> star(c, bx, by, 9f * d, darkLine)
                "°" -> c.drawCircle(bx, by, 4.5f * d, darkLine)
                else -> { dark.textSize = 20f * d * (0.6f + 0.4f * bubble); c.drawText(lb, bx, by - (dark.ascent() + dark.descent()) / 2, dark) }
            }
        }
        if (dragging || abs(target - bend) > 0.4f || bubble > 0.03f || abs(ty) > 0.5f) postInvalidateOnAnimation()
    }
}
