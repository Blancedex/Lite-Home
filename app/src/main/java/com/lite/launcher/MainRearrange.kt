package com.lite.launcher

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// Dock rearrange (wiggle) mode.
// Extension functions on MainActivity; state lives in MainActivity.kt.

internal fun MainActivity.startRearrange() {
    if (rearrange) return
    cancelRipple()
    rearrange = true
    renderDock()
    hideHome(true)
    val pill = TextView(this).apply {
        text = "Done"
        textSize = 15f
        setTextColor(Color.BLACK)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(dp(28), dp(10), dp(28), dp(10))
        background = GradientDrawable().apply { cornerRadius = dpf(24f); setColor(Color.WHITE) }
        setOnClickListener { tick(); endRearrange() }
    }
    pill.alpha = 0f
    donePill = pill
    dock.post {
        if (!rearrange || donePill !== pill) return@post
        val dl = IntArray(2)
        dock.getLocationInWindow(dl)
        val rl = IntArray(2)
        rootFl.getLocationInWindow(rl)
        var top = dl[1] - rl[1]
        for (i in 0 until dock.childCount) {
            val ic = (dock.getChildAt(i) as? FrameLayout)?.getChildAt(0) ?: continue
            val il = IntArray(2)
            ic.getLocationInWindow(il)
            top = minOf(top, il[1] - rl[1])
        }
        rootFl.addView(pill, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = rootFl.height - top + dp(10)
        })
        pill.animate().alpha(1f).setDuration(200).start()
    }
}

internal fun MainActivity.endRearrange() {
    if (!rearrange) return
    rearrange = false
    donePill?.let { pl -> if (pl.parent != null) pl.animate().alpha(0f).setDuration(150).withEndAction { rootFl.removeView(pl) }.start() }
    donePill = null
    hideHome(false)
    renderDock()
}

internal fun MainActivity.dockRows() = prefs.getInt("dockRows", 1).coerceIn(1, 3)

internal fun MainActivity.dockN() = prefs.getInt("dockN", 4).coerceIn(3, 6)

@android.annotation.SuppressLint("ClickableViewAccessibility")
internal fun MainActivity.dragSlot(rowView: LinearLayout, base: Int, i: Int, n: Int): View.OnTouchListener {
    var startX = 0f
    var to = i
    return View.OnTouchListener { v, e ->
        val sw = rowView.width.toFloat() / n
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = e.rawX
                to = i
                v.parent.requestDisallowInterceptTouchEvent(true)
                v.animate().scaleX(1.12f).scaleY(1.12f).setDuration(120).start()
                v.translationZ = dp(8).toFloat()
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = (e.rawX - startX).coerceIn(-i * sw, (n - 1 - i) * sw)
                v.translationX = dx
                to = ((i * sw + sw / 2 + dx) / sw).toInt().coerceIn(0, n - 1)
                for (j in 0 until n) if (j != i) {
                    val tx = when {
                        i < to && j in (i + 1)..to -> -sw
                        i > to && j in to until i -> sw
                        else -> 0f
                    }
                    rowView.getChildAt(j).animate().translationX(tx).setDuration(160).start()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (e.actionMasked == MotionEvent.ACTION_CANCEL) to = i
                v.animate().translationX((to - i) * sw).scaleX(1f).scaleY(1f).setDuration(160).withEndAction {
                    v.translationZ = 0f
                    if (to != i) {
                        val list = (0 until n).map { prefs.getString("dock${base + it}", null) }.toMutableList()
                        val x = list.removeAt(i)
                        list.add(to, x)
                        val ed = prefs.edit()
                        list.forEachIndexed { k, pk -> if (pk == null) ed.remove("dock${base + k}") else ed.putString("dock${base + k}", pk) }
                        ed.apply()
                        renderDock()
                    } else {
                        for (j in 0 until n) rowView.getChildAt(j)?.animate()?.translationX(0f)?.setDuration(120)?.start()
                    }
                }.start()
                if (to != i) tick()
            }
        }
        true
    }
}

internal fun MainActivity.renderDock() {
    wiggles.forEach { it.cancel() }
    wiggles.clear()
    dockSlotViews.clear()
    dock.removeAllViews()
    dock.clipChildren = false
    dock.orientation = LinearLayout.VERTICAL
    val n = dockN()
    val rows = dockRows()
    val swipe = prefs.getInt("dockMode", 0) == 1 && rows > 1
    val wDp = resources.displayMetrics.widthPixels / resources.displayMetrics.density
    val px = dp(minOf(40 + prefs.getInt("dockS", 20), ((wDp - 24) / n).toInt() - 4))
    fun buildRow(r: Int): LinearLayout {
        val row = LinearLayout(this)
        row.clipChildren = false
        for (i in 0 until n) {
            val slotIdx = r * 6 + i
            val pkg = prefs.getString("dock$slotIdx", null)
            val ok = pkg != null && icon(pkg) != null
            val slot = FrameLayout(this)
            val v: View = if (ok) {
                ImageView(this).apply { setImageBitmap(IconFactory.get(self, pkg!!)) }
            } else {
                TextView(this).apply {
                    text = "+"
                    textSize = 26f
                    gravity = Gravity.CENTER
                    setTextColor(Color.argb(170, 255, 255, 255))
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(45, 255, 255, 255)) }
                }
            }
            slot.addView(v, FrameLayout.LayoutParams(px, px, Gravity.CENTER))
            slot.tag = pkg
            dockSlotViews += slot
            if (rearrange) {
                slot.setOnTouchListener(dragSlot(row, r * 6, i, n))
                wiggles += ObjectAnimator.ofFloat(v, "rotation", -2.4f, 2.4f).apply {
                    duration = 120L + (i % 3) * 16L
                    repeatMode = ValueAnimator.REVERSE
                    repeatCount = ValueAnimator.INFINITE
                    interpolator = LinearInterpolator()
                    startDelay = i * 23L
                    start()
                }
            } else {
                slot.pressable().setOnClickListener { if (ok) launch(pkg!!) else pickDock(slotIdx) }
                slot.hold { if (ok) dockAppMenu(slotIdx, pkg!!) else pickDock(slotIdx) }
            }
            row.addView(slot, LinearLayout.LayoutParams(0, px + dp(12), 1f))
        }
        return row
    }
    if (swipe) {
        val pager = DockPager(this).apply { locked = rearrange; setCount(rows) }
        val pw = resources.displayMetrics.widthPixels
        for (r in 0 until rows) pager.pages.addView(buildRow(r), LinearLayout.LayoutParams(pw, WRAP_CONTENT))
        val dots = DockPager.Dots(this).apply { this.n = rows }
        pager.dots = dots
        dock.addView(pager, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        dock.addView(dots, LinearLayout.LayoutParams(MATCH_PARENT, dp(14)))
        dockPager = pager
    } else {
        dockPager = null
        for (r in 0 until rows) dock.addView(buildRow(r), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }
    dockChanged?.invoke()
}

internal fun MainActivity.pickDock(slot: Int) = appPicker("Dock app", null, false, emptySet()) {
    prefs.edit().putString("dock$slot", it.first()).apply()
    renderDock()
}

internal fun MainActivity.setMode(pkg: String, m: Int) {
    prefs.edit().putInt("im_$pkg", m).apply()
    iconChanged()
}

internal fun MainActivity.iconChanged() {
    renderDock()
    refreshDrawerList()
}

@Suppress("DEPRECATION")
internal fun MainActivity.pickImage(pkg: String) {
    pendingPkg = pkg
    startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 9)
}
