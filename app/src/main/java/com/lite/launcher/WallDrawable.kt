package com.lite.launcher

import android.graphics.*
import android.graphics.drawable.Drawable

/** The wallpaper exactly as the clock layer draws it (center-crop + the same slight darkening), so fading the clock layer out reveals an identical picture. */
class WallDrawable(private val b: Bitmap) : Drawable() {
    private val m = Matrix()
    private val p = Paint(Paint.FILTER_BITMAP_FLAG)

    override fun onBoundsChange(r: Rect) {
        val w = r.width().toFloat(); val h = r.height().toFloat()
        if (w <= 0f || h <= 0f) return
        val s = maxOf(w / b.width, h / b.height)
        m.setScale(s, s)
        m.postTranslate((w - b.width * s) / 2, (h - b.height * s) / 2)
    }

    override fun draw(c: Canvas) {
        c.drawBitmap(b, m, p)
        c.drawColor(Color.argb(70, 0, 0, 0))
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
