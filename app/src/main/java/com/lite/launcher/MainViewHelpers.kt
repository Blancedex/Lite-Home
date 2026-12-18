package com.lite.launcher

import android.graphics.Color
import android.graphics.Typeface
import android.text.TextUtils
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

// Tiny view-building helpers (dp, labels, chips, sliders).
// Extension functions on MainActivity; state lives in MainActivity.kt.

internal fun MainActivity.value() = TextView(this).apply {
    setTextColor(Color.WHITE)
    textSize = 20f
    typeface = Typeface.DEFAULT_BOLD
    maxLines = 1
    ellipsize = TextUtils.TruncateAt.END
}

internal fun MainActivity.label(s: String) = TextView(this).apply {
    text = s
    textSize = 13f
    setTextColor(Color.argb(180, 255, 255, 255))
    maxLines = 1
    ellipsize = TextUtils.TruncateAt.END
}

internal fun MainActivity.card(v: LinearLayout) = v.apply {
    setPadding(dp(16), dp(14), dp(16), dp(14))
    val th = IconTheme.load(prefs)
    background = GlassDrawable(dpf(22f), dpf(1.6f), false, th.rim, th.shine, false)
}

internal fun MainActivity.column(vararg views: View) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    views.forEach { addView(it) }
}
