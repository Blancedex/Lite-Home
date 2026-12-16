package com.lite.launcher

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.ViewOutlineProvider
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.*

/**
 * First-run setup
 */
class SetupFlow(
    c: Context,
    private val slides: List<Slide>,
    private var topInset: Int,
    private var bottomInset: Int,
    private val startIndex: Int,
    private val fadeIn: Boolean,
    private val configPreview: (DepthClockView) -> Unit,
    private val icons: () -> List<Bitmap>,
    private val params: () -> IntArray,
    private val onIndex: (Int) -> Unit,
    private val onFinale: () -> Unit,
    private val onDone: () -> Unit
) : FrameLayout(c) {

    class Slide(
        val kicker: String, val title: String, val sub: String, val seconds: Float, val visual: Int,
        val finale: Boolean = false, val nextLabel: String = "Next", val compact: Boolean = false, val dynamic: Boolean = false, val visualH: Float = 0f, val controls: (() -> View)? = null
    )

    private val d = c.resources.displayMetrics.density
    private fun dp(v: Float) = (v * d).toInt()
    private fun dpf(v: Float) = v * d
    private val screenH = c.resources.displayMetrics.heightPixels

    private val visual = Visual(c)
    private val kicker = TextView(c).apply { textSize = 12f; letterSpacing = 0.22f; setTextColor(Color.argb(140, 255, 255, 255)) }
    private val title = Headline(c)
    private val sub = TextView(c).apply { textSize = 15.5f; setTextColor(Color.argb(175, 255, 255, 255)); setLineSpacing(0f, 1.15f) }
    private val controlsBox = FrameLayout(c).apply { setPadding(0, 0, 0, dp(30f)) }
    private val controlsScroll = FadeScrollView(c).apply { autoFade = dpf(30f); isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER; addView(controlsBox) }
    private val content = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(26f), dp(10f), dp(26f), 0)
        addView(kicker); addView(title); addView(sub)
        addView(controlsScroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(14f) })
    }
    private val mainBox = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
    private val back = TextView(c).apply { text = "Back"; textSize = 15f; setTextColor(Color.argb(150, 255, 255, 255)); setPadding(dp(8f), dp(12f), dp(22f), dp(12f)) }
    private val next = TextView(c).apply {
        textSize = 15f; setTextColor(Color.BLACK); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        setPadding(dp(32f), dp(14f), dp(32f), dp(14f)); background = GradientDrawable().apply { cornerRadius = dpf(32f); setColor(Color.WHITE) }
    }
    private val skipTop = TextView(c).apply { text = "Skip"; textSize = 13f; setTextColor(Color.argb(140, 255, 255, 255)); setPadding(dp(14f), dp(10f), dp(2f), dp(10f)) }
    private val bottomBar = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL; addView(back); addView(View(c), LinearLayout.LayoutParams(0, 1, 1f)); addView(next) }

    private var idx = -1
    private var anim: ValueAnimator? = null
    private var heightAnim: ValueAnimator? = null
    private var finishing = false

    init {
        setBackgroundColor(Color.rgb(4, 4, 6)); isClickable = true
        mainBox.addView(visual, LinearLayout.LayoutParams(-1, (screenH * 0.27f).toInt()))
        mainBox.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        addView(mainBox, LayoutParams(-1, -1))
        addView(skipTop, LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { rightMargin = dp(14f) })
        addView(bottomBar, LayoutParams(-1, -2, Gravity.BOTTOM).apply { leftMargin = dp(22f); rightMargin = dp(22f) })
        applyInsets()
        skipTop.setOnClickListener { if (!finishing) show(slides.size - 1) }
        next.setOnClickListener { advance() }
        back.setOnClickListener { if (idx > 0) show(idx - 1) }
        alpha = if (fadeIn) 0f else 1f
        post { if (fadeIn) animate().setStartDelay(0).alpha(1f).setDuration(350).start(); show(startIndex.coerceIn(0, slides.size - 2)) }
    }

    private fun applyInsets() {
        mainBox.setPadding(0, topInset + dp(46f), 0, bottomInset + dp(92f))
        (skipTop.layoutParams as? LayoutParams)?.topMargin = topInset + dp(16f)
        (bottomBar.layoutParams as? LayoutParams)?.bottomMargin = bottomInset + dp(22f)
        requestLayout()
    }

    fun setInsets(t: Int, b: Int) { if (t == topInset && b == bottomInset) return; topInset = t; bottomInset = b; applyInsets() }
    fun floatOpened() { for (v in arrayOf<View>(mainBox, bottomBar, skipTop)) v.animate().setStartDelay(0).alpha(0f).setDuration(160).start() }
    fun floatClosed() { for (v in arrayOf<View>(mainBox, bottomBar, skipTop)) v.animate().setStartDelay(0).alpha(1f).setDuration(220).start(); reloadControls() }
    fun reloadControls() {
        if (idx < 0 || finishing) return
        val sl = slides[idx]
        if (sl.dynamic) { controlsBox.removeAllViews(); sl.controls?.let { controlsBox.addView(it()) } }
    }
    fun refresh() { visual.refresh() }
    fun goBackOrIgnore(): Boolean { if (idx > 0 && !finishing && !slides[idx].finale) show(idx - 1); return true }
    fun jumpToEnd() { if (!finishing) show(slides.size - 1) }
    private fun advance() { if (finishing) return; if (idx < slides.size - 1) show(idx + 1) }

    private fun show(i: Int) {
        val first = idx < 0
        val dir = if (i >= idx) 1 else -1
        val prevKind = if (idx >= 0) slides[idx].visual else -1
        idx = i; val s = slides[i]
        val sameKind = !first && prevKind == s.visual
        onIndex(i)
        if (!first) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        anim?.cancel()
        val targetH = (screenH * (if (s.visualH > 0f) s.visualH else if (s.compact) 0.17f else 0.27f)).toInt()
        val vlp = visual.layoutParams as LinearLayout.LayoutParams
        heightAnim?.cancel()
        if (sameKind) {
            val h0 = vlp.height
            heightAnim = ValueAnimator.ofInt(h0, targetH).apply {
                duration = 400; interpolator = android.view.animation.DecelerateInterpolator(1.6f)
                addUpdateListener { vlp.height = it.animatedValue as Int; visual.layoutParams = vlp }
                start()
            }
        } else { vlp.height = targetH; visual.requestLayout() }
        val swap = {
            kicker.text = s.kicker; title.set(s.title, s.compact); sub.text = s.sub
            controlsScroll.visibility = if (s.controls == null) View.GONE else View.VISIBLE
            controlsBox.removeAllViews(); s.controls?.let { controlsBox.addView(it()) }
            controlsScroll.scrollTo(0, 0)
            back.visibility = if (i == 0 || s.finale) View.INVISIBLE else View.VISIBLE
            next.visibility = if (s.finale) View.INVISIBLE else View.VISIBLE
            skipTop.visibility = if (s.finale) View.GONE else View.VISIBLE
            next.text = s.nextLabel
            content.translationX = dir * dpf(140f); content.alpha = 0f
            content.animate().setStartDelay(0).alpha(1f).translationX(0f).setDuration(620).setInterpolator(OvershootInterpolator(0.9f)).start()
        }
        if (first) swap() else content.animate().setStartDelay(0).alpha(0f).translationX(-dir * dpf(100f)).setDuration(170).withEndAction { swap() }.start()
        if (!sameKind) {
            visual.setKind(s.visual)
            visual.scaleX = 0.8f; visual.scaleY = 0.8f; visual.alpha = 0f
            visual.animate().setStartDelay(0).scaleX(1f).scaleY(1f).alpha(1f).setDuration(650).setInterpolator(OvershootInterpolator(1.9f)).start()
        }
        if (s.finale) {
            val a = ValueAnimator.ofFloat(0f, 1f)
            a.duration = (s.seconds * 1000).toLong(); a.interpolator = LinearInterpolator()
            a.addUpdateListener { visual.progress = it.animatedValue as Float }
            a.addListener(object : AnimatorListenerAdapter() {
                var cancelled = false
                override fun onAnimationCancel(an: Animator) { cancelled = true }
                override fun onAnimationEnd(an: Animator) { if (!cancelled) curtain() }
            })
            anim = a; a.start()
        }
    }

    private fun curtain() {
        if (finishing) return
        finishing = true
        onFinale()
        animate().setStartDelay(120).translationY(-height.toFloat()).setDuration(850).setInterpolator(AccelerateDecelerateInterpolator()).withEndAction { onDone() }.start()
    }

    private class Headline(c: Context) : View(c) {
        private val d = c.resources.displayMetrics.density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD) }
        private var lines: List<List<String>> = emptyList()
        private var size = 62f * d
        private var base = 62f * d
        private var t0 = 0L
        fun set(text: String, compact: Boolean) {
            lines = text.uppercase().split("\n").map { l -> l.trim().split(" ").filter { it.isNotEmpty() } }
            base = (if (compact) 46f else 70f) * d; size = base; paint.textSize = size
            t0 = SystemClock.uptimeMillis(); requestLayout(); invalidate()
        }
        override fun onMeasure(wSpec: Int, hSpec: Int) {
            val w = MeasureSpec.getSize(wSpec)
            paint.textSize = base
            val widest = lines.maxOfOrNull { l -> paint.measureText(l.joinToString(" ")) } ?: 0f
            size = if (w > 0 && widest > w) base * w / widest * 0.97f else base
            paint.textSize = size
            setMeasuredDimension(w, (lines.size * size * 0.9f + 14 * d).toInt())
        }
        override fun onDraw(cv: Canvas) {
            val now = (SystemClock.uptimeMillis() - t0) / 1000f; val lh = size * 0.9f
            var wi = 0; var busy = false
            for ((li, words) in lines.withIndex()) {
                var x = 0f
                for (w in words) {
                    val u = ((now - wi * 0.08f) / 0.6f).coerceIn(0f, 1f)
                    val t = u - 1f
                    val e = 1f + 2.4f * t * t * t + 1.4f * t * t
                    paint.alpha = (255 * (u * 3f).coerceAtMost(1f)).toInt()
                    cv.drawText(w, x, (li + 1) * lh - size * 0.04f + (1f - e) * size * 1.15f, paint)
                    x += paint.measureText("$w ")
                    if (u < 1f) busy = true
                    wi++
                }
            }
            if (busy) postInvalidateOnAnimation()
        }
    }

    // ---------------------------------------------------------------- the animated picture on every slide
    private inner class Visual(c: Context) : FrameLayout(c) {
        private var kind = 0
        private var t0 = SystemClock.uptimeMillis()
        var progress = 0f
            set(v) { field = v; ring?.progress = v }
        private var preview: DepthClockView? = null
        private var ring: TickRing? = null
        private var bmps: List<Bitmap> = emptyList()
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val st = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        private val tx = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD) }
        private val path = Path()
        private val rf = RectF()
        private val cards = arrayOf(arrayOf("Battery", "87%", "Flashlight", "Off"), arrayOf("Bluetooth", "On", "Do Not Disturb", "Off"))

        init { setWillNotDraw(false) }

        fun setKind(k: Int) {
            kind = k; t0 = SystemClock.uptimeMillis(); progress = 0f
            if (k == 1) { if (preview == null) {
                    preview = DepthClockView(context).apply {
                        setBackgroundColor(Color.BLACK); clipToOutline = true
                        outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, 22 * d) } }
                    }
                    addView(preview, LayoutParams(0, 0))
                }; layoutPreview(); configPreview(preview!!) }
            else preview?.let { removeView(it); preview = null }
            if (k == 8) { if (ring == null) { ring = TickRing(context); addView(ring, LayoutParams(-1, -1)) } } else ring?.let { removeView(it); ring = null }
            bmps = icons()
            invalidate()
        }

        fun refresh() { bmps = icons(); preview?.let { configPreview(it); it.invalidate() }; invalidate() }

        private fun layoutPreview() {
            val pv = preview ?: return
            val h = (this@SetupFlow.visual.layoutParams as? LinearLayout.LayoutParams)?.height?.takeIf { it > 0 } ?: (screenH * 0.27f).toInt()
            val lp = LayoutParams((h * 0.447f).toInt(), h, Gravity.CENTER); pv.layoutParams = lp
        }

        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); layoutPreview() }

        private fun ease(x: Float) = 1f - (1f - x.coerceIn(0f, 1f)).pow(3)
        private fun back(x: Float): Float { val c1 = 1.7f; val t = x.coerceIn(0f, 1f) - 1f; return 1f + (c1 + 1f) * t * t * t + c1 * t * t }

        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            val t = (SystemClock.uptimeMillis() - t0) / 1000f
            when (kind) {
                0 -> drawIntro(cv, w, h, t)
                1 -> { st.color = Color.argb(70, 255, 255, 255); st.strokeWidth = 1.5f * d
                    val pw = h * 0.447f; rf.set((w - pw) / 2, 0f, (w + pw) / 2, h); cv.drawRoundRect(rf, 22 * d, 22 * d, st) }
                2 -> drawIcons(cv, w, h, t)
                3 -> drawDock(cv, w, h, t)
                4 -> drawCards(cv, w, h, t)
                5 -> drawDrawer(cv, w, h, t)
                6 -> drawBackup(cv, w, h, t)
                7 -> drawPermissions(cv, w, h, t)
                9 -> drawWaves(cv, w, h, t)
            }
            if (kind != 1 && kind != 8) postInvalidateOnAnimation()
        }

        private fun drawIntro(cv: Canvas, w: Float, h: Float, t: Float) {
            val size = h * 0.44f; tx.textSize = size
            val lines = arrayOf("LITE", "HOME")
            for ((li, line) in lines.withIndex()) {
                val total = tx.measureText(line); var x = (w - total) / 2
                for ((ci, ch) in line.withIndex()) {
                    val s = ch.toString(); val adv = tx.measureText(s)
                    val a = ease((t - (li * 4 + ci) * 0.10f) / 0.55f)
                    tx.alpha = (255 * a).toInt()
                    cv.drawText(s, x, h * 0.46f + li * size * 0.86f + (1 - a) * h * 0.12f, tx); x += adv
                }
            }
            tx.alpha = 255
        }

        private fun drawIcons(cv: Canvas, w: Float, h: Float, t: Float) {
            val n = 5; val size = min(w / (n + 1.4f), h * 0.46f); val gap = (w - n * size) / (n + 1)
            for (i in 0 until n) {
                val a = back((t - i * 0.12f) / 0.6f)   // plays once, then stays
                val cx = gap + i * (size + gap) + size / 2; val cy = h * 0.5f
                p.alpha = (255 * a.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
                val s2 = size * a.coerceAtLeast(0f); rf.set(cx - s2 / 2, cy - s2 / 2, cx + s2 / 2, cy + s2 / 2)
                val b = bmps.getOrNull(i)
                if (b != null) cv.drawBitmap(b, null, rf, p) else { p.color = Color.argb(p.alpha / 2, 255, 255, 255); cv.drawRoundRect(rf, size * 0.28f, size * 0.28f, p) }
            }
            p.alpha = 255
        }

        private fun drawDock(cv: Canvas, w: Float, h: Float, t: Float) {
            val pr = params(); val n = pr[3].coerceIn(3, 6); val factor = (40 + pr[2]) / 80f
            val barW = w * 0.92f
            val size = min(barW / (n + 1.2f), h * 0.66f) * (0.55f + 0.45f * factor)
            val barH = size * 1.5f
            val slide = (1f - ease(t / 0.6f)) * h * 0.3f
            val top = (h - barH) / 2 + slide
            rf.set((w - barW) / 2, top, (w + barW) / 2, top + barH)
            p.color = Color.argb(46, 255, 255, 255); cv.drawRoundRect(rf, barH * 0.4f, barH * 0.4f, p)
            st.color = Color.argb(90, 255, 255, 255); st.strokeWidth = 1.5f * d; cv.drawRoundRect(rf, barH * 0.4f, barH * 0.4f, st)
            val gap = (barW - n * size) / (n + 1)
            for (i in 0 until n) {
                val a = back((t - 0.25f - i * 0.1f) / 0.5f).coerceAtLeast(0f)
                val cx = (w - barW) / 2 + gap + i * (size + gap) + size / 2; val cy = rf.centerY()
                val s2 = size * a; val r2 = RectF(cx - s2 / 2, cy - s2 / 2, cx + s2 / 2, cy + s2 / 2)
                p.alpha = (255 * a.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
                val b = bmps.getOrNull(i); if (b != null) cv.drawBitmap(b, null, r2, p) else { p.color = Color.argb(p.alpha / 2, 255, 255, 255); cv.drawRoundRect(r2, size * 0.28f, size * 0.28f, p) }
            }
            p.alpha = 255
        }

        private fun drawCards(cv: Canvas, w: Float, h: Float, t: Float) {
            val cw = w * 0.42f; val ch = h * 0.52f
            for (k in 0..1) {
                val cx = w / 2 + (if (k == 0) -1 else 1) * (cw / 2 + w * 0.02f); val cy = h * 0.5f
                val ph = t - k * 0.35f   // flips over once, then back once, then rests
                val pi = PI.toFloat()
                val ang = if (ph < 0f) 0f else if (ph < 0.8f) ease(ph / 0.8f) * pi else if (ph < 1.9f) pi else if (ph < 2.7f) pi + ease((ph - 1.9f) / 0.8f) * pi else 2 * pi
                val c0 = cos(ang); val face = if (c0 >= 0) 0 else 1
                cv.save(); cv.translate(cx, cy); cv.scale(max(0.02f, abs(c0)), 1f)
                rf.set(-cw / 2, -ch / 2, cw / 2, ch / 2)
                p.color = Color.argb(46, 255, 255, 255); cv.drawRoundRect(rf, 22 * d, 22 * d, p)
                st.color = Color.argb(90, 255, 255, 255); st.strokeWidth = 1.5f * d; cv.drawRoundRect(rf, 22 * d, 22 * d, st)
                val lab = cards[k][face * 2]; val vl = cards[k][face * 2 + 1]
                p.color = Color.argb(150, 255, 255, 255); p.textSize = 12f * d; cv.drawText(lab, -cw / 2 + 14 * d, -ch / 2 + 26 * d, p)
                tx.textSize = 30f * d; cv.drawText(vl, -cw / 2 + 14 * d, ch / 2 - 18 * d, tx)
                st.strokeWidth = 3f * d; st.color = Color.WHITE; cv.drawCircle(cw / 2 - 30 * d, ch / 2 - 30 * d, 17 * d, st)
                cv.restore()
            }
        }

        private fun drawDrawer(cv: Canvas, w: Float, h: Float, t: Float) {
            val pr = params()
            val gain = 0.4f + pr[0] * 0.032f                       // same maths as the real strip
            val k = 1f - ((pr[1] - 1) / 99f).coerceIn(0f, 1f)
            // a few quiet app rows on the left
            val rows = 4; val rh = h / (rows + 1)
            for (i in 0 until rows) {
                val y = rh * (i + 1)
                p.color = Color.argb(40, 255, 255, 255); rf.set(w * 0.1f, y - rh * 0.2f, w * 0.1f + rh * 0.4f, y + rh * 0.2f); cv.drawRoundRect(rf, 7 * d, 7 * d, p)
                p.color = Color.argb(70, 255, 255, 255); rf.set(w * 0.1f + rh * 0.62f, y - 4 * d, w * 0.1f + rh * 0.62f + w * (0.2f + 0.05f * ((i * 3) % 3)), y + 4 * d); cv.drawRoundRect(rf, 4 * d, 4 * d, p)
            }
            val letters = arrayOf("A", "C", "F", "I", "L", "O", "R", "U", "Z"); val n = letters.size
            val itemH = min(15f * d, h * 0.74f / n); val top = (h - itemH * n) / 2f
            val restX = w - 25f * d
            // the finger sweeps up and down; resistance shrinks how far the strip follows it
            val mid = top + itemH * n / 2f
            val fy = mid + sin(t * 1.5f) * itemH * n * 0.55f
            val ey = mid + (fy - mid) * k
            val apex = ((ey - top) / itemH - 0.5f).coerceIn(0f, (n - 1).toFloat())
            val bend = ((55f + 30f) * d * gain * k * 0.3f).coerceIn(0f, w * 0.3f)
            val grow = min(1f, bend / (30f * d))
            fun follow(dist: Float): Float { val dd = dist * 2.4f; return if (dd >= 15f) 0f else (0.5f * (1f + cos(PI.toFloat() * dd / 15f))).pow(1.3f) }
            p.textAlign = Paint.Align.CENTER; p.isFakeBoldText = true
            for (i in 0 until n) {
                val fo = follow(abs(i - apex))
                p.textSize = 13f * d * (1f + 0.3f * fo * grow)
                p.color = Color.argb((150 + 105 * fo).toInt(), 255, 255, 255)
                cv.drawText(letters[i], restX - bend * fo, top + (i + 0.5f) * itemH - (p.ascent() + p.descent()) / 2f, p)
            }
            val idx = Math.round(apex).coerceIn(0, n - 1)
            val bx = restX - bend * follow(abs(idx - apex)) - 30f * d; val by = top + (apex + 0.5f) * itemH
            p.color = Color.argb(235, 238, 238, 238); cv.drawCircle(bx, by, 14f * d, p)
            p.color = Color.BLACK; p.textSize = 16f * d
            cv.drawText(letters[idx], bx, by - (p.ascent() + p.descent()) / 2f, p)
            p.isFakeBoldText = false; p.textAlign = Paint.Align.LEFT; p.alpha = 255
        }

        private fun drawBackup(cv: Canvas, w: Float, h: Float, t: Float) {
            val cx = w / 2f
            st.color = Color.WHITE; st.strokeWidth = 4f * d; st.strokeCap = Paint.Cap.ROUND; st.strokeJoin = Paint.Join.ROUND; st.alpha = 255
            // tray
            val half = min(w * 0.19f, h * 0.55f); val x0 = cx - half; val x1 = cx + half
            val ty = h * 0.62f; val by = h * 0.84f; val r = 14f * d
            path.reset(); path.moveTo(x0, ty); path.lineTo(x0, by - r); path.quadTo(x0, by, x0 + r, by); path.lineTo(x1 - r, by); path.quadTo(x1, by, x1, by - r); path.lineTo(x1, ty)
            cv.drawPath(path, st)
            // arrow drops into the tray, then a tick replaces it
            val len = h * 0.28f
            val fall = ease((t / 1.4f).coerceIn(0f, 1f))
            val y = h * 0.04f + fall * (h * 0.70f - len - h * 0.04f)
            val a = if (t < 1.4f) 255 else (255 * (1f - ((t - 1.4f) / 0.4f).coerceIn(0f, 1f))).toInt()
            st.alpha = a
            cv.drawLine(cx, y, cx, y + len, st)
            path.reset(); path.moveTo(cx - 13f * d, y + len - 13f * d); path.lineTo(cx, y + len); path.lineTo(cx + 13f * d, y + len - 13f * d)
            cv.drawPath(path, st)
            if (t > 1.5f) {
                val k = ease(((t - 1.5f) / 0.5f).coerceIn(0f, 1f)); st.alpha = (255 * k).toInt()
                val my = h * 0.70f
                path.reset(); path.moveTo(cx - 17f * d, my); path.lineTo(cx - 5f * d, my + 12f * d); path.lineTo(cx + 18f * d, my - 14f * d)
                cv.drawPath(path, st)
            }
            st.alpha = 255
        }

        private fun drawPermissions(cv: Canvas, w: Float, h: Float, t: Float) {
            val cx = w / 2; val cy = h / 2
            for (k in 0..2) {
                val ph = ((t / 3f) + k / 3f) % 1f
                st.color = Color.argb((120 * (1f - ph)).toInt(), 255, 255, 255); st.strokeWidth = 2f * d
                cv.drawCircle(cx, cy, h * (0.16f + ph * 0.34f), st)
            }
            st.color = Color.WHITE; st.strokeWidth = 4f * d
            rf.set(cx - h * 0.12f, cy - h * 0.02f, cx + h * 0.12f, cy + h * 0.17f); cv.drawRoundRect(rf, 8 * d, 8 * d, st)
            path.reset(); path.moveTo(cx - h * 0.07f, cy - h * 0.02f); path.lineTo(cx - h * 0.07f, cy - h * 0.09f); path.arcTo(RectF(cx - h * 0.07f, cy - h * 0.2f, cx + h * 0.07f, cy - h * 0.02f), 180f, 180f); path.lineTo(cx + h * 0.07f, cy - h * 0.02f)
            cv.drawPath(path, st)
        }

        private fun drawWaves(cv: Canvas, w: Float, h: Float, t: Float) {
            for (k in 0..2) {
                path.reset(); path.moveTo(0f, h)
                var x = 0f
                while (x <= w + 6) { path.lineTo(x, h * (0.55f + k * 0.12f) + sin(x / w * 5.5f + t * (0.7f + k * 0.3f) + k) * h * (0.07f - k * 0.012f)); x += 6f }
                path.lineTo(w, h); path.close()
                p.color = Color.argb(30 - k * 7, 255, 255, 255); cv.drawPath(path, p)
            }
            p.color = Color.argb(200, 255, 255, 255); cv.drawCircle(w * 0.7f, h * 0.2f + sin(t * 0.8f) * 6 * d, h * 0.07f, p)
        }
    }
}
