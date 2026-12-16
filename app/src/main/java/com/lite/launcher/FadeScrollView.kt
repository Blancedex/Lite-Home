package com.lite.launcher

import android.content.Context
import android.graphics.*
import android.widget.HorizontalScrollView
import android.widget.ScrollView

/**
 * A ScrollView whose content fades out softly at its edges (no hard cut).
 * fadeTop / fadeBottom fade always; autoFade fades only the edges that still have more to scroll to.
 */
class FadeScrollView(c: Context) : ScrollView(c) {
    var fadeTop = 0f
    var fadeBottom = 0f
    var autoFade = 0f
    private val p = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }

    override fun onScrollChanged(l: Int, t: Int, ol: Int, ot: Int) { super.onScrollChanged(l, t, ol, ot); if (autoFade > 0f) invalidate() }

    override fun dispatchDraw(cv: Canvas) {
        val ft: Float; val fb: Float
        if (autoFade > 0f) { ft = if (canScrollVertically(-1)) autoFade else 0f; fb = if (canScrollVertically(1)) autoFade else 0f }
        else { ft = fadeTop; fb = fadeBottom }
        if (ft <= 0f && fb <= 0f) { super.dispatchDraw(cv); return }
        // inside a scrolled view the canvas is in content coordinates: the visible window starts at scrollY
        val w = width.toFloat(); val h = height.toFloat(); val y0 = scrollY.toFloat()
        val sc = cv.saveLayer(0f, y0, w, y0 + h, null)
        super.dispatchDraw(cv)
        if (fb > 0f) {
            p.shader = LinearGradient(0f, y0 + h - fb, 0f, y0 + h, 0x00000000, 0xFF000000.toInt(), Shader.TileMode.CLAMP)
            cv.drawRect(0f, y0 + h - fb, w, y0 + h, p)
        }
        if (ft > 0f) {
            p.shader = LinearGradient(0f, y0, 0f, y0 + ft, 0xFF000000.toInt(), 0x00000000, Shader.TileMode.CLAMP)
            cv.drawRect(0f, y0, w, y0 + ft, p)
        }
        cv.restoreToCount(sc)
    }
}

/** A HorizontalScrollView that fades its left / right edge while there is more to scroll to. */
class FadeHScroll(c: Context) : HorizontalScrollView(c) {
    var autoFade = 0f
    private val p = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }

    override fun onScrollChanged(l: Int, t: Int, ol: Int, ot: Int) { super.onScrollChanged(l, t, ol, ot); if (autoFade > 0f) invalidate() }

    override fun dispatchDraw(cv: Canvas) {
        val fl = if (autoFade > 0f && canScrollHorizontally(-1)) autoFade else 0f
        val fr = if (autoFade > 0f && canScrollHorizontally(1)) autoFade else 0f
        if (fl <= 0f && fr <= 0f) { super.dispatchDraw(cv); return }
        val w = width.toFloat(); val h = height.toFloat(); val x0 = scrollX.toFloat()
        val sc = cv.saveLayer(x0, 0f, x0 + w, h, null)
        super.dispatchDraw(cv)
        if (fr > 0f) {
            p.shader = LinearGradient(x0 + w - fr, 0f, x0 + w, 0f, 0x00000000, 0xFF000000.toInt(), Shader.TileMode.CLAMP)
            cv.drawRect(x0 + w - fr, 0f, x0 + w, h, p)
        }
        if (fl > 0f) {
            p.shader = LinearGradient(x0, 0f, x0 + fl, 0f, 0xFF000000.toInt(), 0x00000000, Shader.TileMode.CLAMP)
            cv.drawRect(x0, 0f, x0 + fl, h, p)
        }
        cv.restoreToCount(sc)
    }
}
