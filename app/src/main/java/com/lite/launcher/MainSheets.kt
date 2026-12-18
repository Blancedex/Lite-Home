package com.lite.launcher

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

// Bottom sheets.
// Extension functions on MainActivity; state lives in MainActivity.kt.

internal fun MainActivity.sheet(dim: Boolean, content: View, lift: Int = 0): Dialog {
    val d = Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
    content.background = GradientDrawable().apply {
        setColor(Color.rgb(24, 24, 28))
        val r = dp(24).toFloat()
        val b = if (lift > 0) r else 0f
        cornerRadii = floatArrayOf(r, r, r, r, b, b, b, b)
    }
    content.setPadding(dp(20), dp(18), dp(20), if (lift > 0) dp(18) else dp(28))
    d.setContentView(content)
    d.window?.apply {
        setLayout(MATCH_PARENT, WRAP_CONTENT)
        setGravity(Gravity.BOTTOM)
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        setWindowAnimations(R.style.SheetAnim)
        if (!dim) clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        val lp = attributes
        lp.y = lift
        attributes = lp
    }
    d.show()
    return d
}

internal fun MainActivity.lift() = if (bottomStackReady && panel.height > 0) bottomStack.height - panel.height else 0

internal fun MainActivity.menuSheet(labels: List<String>, onPick: (Int) -> Unit) {
    var d: Dialog? = null
    val col = column()
    labels.forEachIndexed { i, t ->
        col.addView(TextView(this).apply {
            text = t
            textSize = 17f
            setTextColor(Color.WHITE)
            setPadding(dp(8), dp(16), dp(8), dp(16))
            setOnClickListener { d?.dismiss(); onPick(i) }
        })
    }
    d = sheet(true, col)
}

internal fun MainActivity.chips(opts: List<String>, current: () -> Int, onPick: (Int) -> Unit): View {
    val rowL = LinearLayout(this)
    val views = ArrayList<TextView>()
    fun paint() = views.forEachIndexed { i, v ->
        val on = i == current()
        v.setTextColor(if (on) Color.BLACK else Color.WHITE)
        v.background = GradientDrawable().apply {
            cornerRadius = dp(18).toFloat()
            setColor(if (on) Color.WHITE else Color.argb(40, 255, 255, 255))
        }
    }
    opts.forEachIndexed { i, o ->
        val v = TextView(this).apply {
            text = o
            textSize = 14f
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener { onPick(i); paint() }
        }
        views += v
        rowL.addView(v, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            marginEnd = dp(8)
            topMargin = dp(6)
            bottomMargin = dp(10)
        })
    }
    paint()
    return FadeHScroll(this).apply {
        isHorizontalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        autoFade = dpf(26f)
        addView(rowL)
    }
}

internal fun MainActivity.slider(name: String, key: String, def: Int, max: Int, after: () -> Unit): View {
    val sb = SeekBar(this).apply {
        this.max = max
        progress = prefs.getInt(key, def)
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                prefs.edit().putInt(key, p).apply()
                after()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
    }
    return column(label(name), sb)
}

internal fun MainActivity.setInt(key: String, v: Int, after: () -> Unit) {
    prefs.edit().putInt(key, v).apply()
    after()
}
