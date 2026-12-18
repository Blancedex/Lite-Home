package com.lite.launcher

import android.graphics.Typeface
import android.text.format.DateFormat

// Small helpers that used to sit before the first section.
// Extension functions on MainActivity; state lives in MainActivity.kt.

// System serif/mono aliases map to a single fallback typeface on ColorOS, so custom clock fonts are loaded from assets/fonts.
internal fun MainActivity.loadBundledFont(file: String): Typeface = try {
    Typeface.createFromAsset(assets, "fonts/$file.ttf")
} catch (_: Exception) {
    Typeface.DEFAULT_BOLD
}

internal fun MainActivity.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

internal fun MainActivity.dpf(v: Float) = v * resources.displayMetrics.density

internal fun MainActivity.h24() = prefs.getBoolean("h24", DateFormat.is24HourFormat(this))
