package com.lite.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout

class DockPager(c: Context) : HorizontalScrollView(c) {
    val pages = LinearLayout(c)
    var locked = false
    var onPage: ((Int) -> Unit)? = null
    private var flung = false
    private var count = 1

    init {
        isHorizontalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER; isFillViewport = true
        addView(pages, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    fun setCount(n: Int) { count = n }
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean = if (locked) false else super.onInterceptTouchEvent(e)
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (locked) return false
        if (e.actionMasked == MotionEvent.ACTION_DOWN) flung = false
        val r = super.onTouchEvent(e)
        if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) post { if (!flung) snap(0) }
        return r
    }
    override fun fling(velocityX: Int) { flung = true; snap(if (velocityX > 500) 1 else if (velocityX < -500) -1 else 0) }
    private fun snap(dir: Int) {
        val w = width.coerceAtLeast(1)
        val cur = (scrollX + w / 2) / w
        val t = (cur + dir).coerceIn(0, count - 1)
        smoothScrollTo(t * w, 0); onPage?.invoke(t)
    }
    override fun onScrollChanged(l: Int, t: Int, ol: Int, ot: Int) { super.onScrollChanged(l, t, ol, ot); (dots)?.pos = l / width.coerceAtLeast(1).toFloat() }
    var dots: Dots? = null
    class Dots(c: Context) : View(c) {
        var n = 1
        var pos = 0f
            set(v) { field = v; invalidate() }
        private val d = c.resources.displayMetrics.density
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(cv: Canvas) {
            if (n < 2) return
            val gap = 14 * d; val total = (n - 1) * gap; val cx = width / 2f - total / 2; val cy = height / 2f
            for (i in 0 until n) {
                val near = (1f - kotlin.math.abs(pos - i)).coerceIn(0f, 1f)
                p.color = Color.argb((90 + 165 * near).toInt(), 255, 255, 255)
                cv.drawCircle(cx + i * gap, cy, (2.2f + 1.4f * near) * d, p)
            }
        }
    }
}
