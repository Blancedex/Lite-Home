package com.lite.launcher

import android.content.SharedPreferences
import android.graphics.Color

/**
 * One definition of the icon look. Every icon is built from this, and the cache key contains all of it,
 * so changing anything here makes the icons regenerate by themselves.
 */
data class IconTheme(
    val shape: Int,   // 0 circle, 1 squircle, 2 rounded
    val plate: Int,   // 0 black, 1 graphite, 2 midnight
    val tint: Int,    // 0 white, 1 cream, 2 grey
    val logoPct: Int, // longest side of the logo, percent of the icon
    val rim: Int,     // rim brightness 0..255
    val shine: Int    // top shine brightness 0..255
) {
    val tintColor: Int
        get() = when (tint) { 1 -> 0xFFF2E9D8.toInt(); 2 -> 0xFFB9B9BF.toInt(); else -> Color.WHITE }

    val plateTop: Int
        get() = when (plate) { 1 -> 0xFF3A3A3F.toInt(); 2 -> 0xFF1B2236.toInt(); else -> 0xFF2A2A2D.toInt() }

    val plateBottom: Int
        get() = when (plate) { 1 -> 0xFF1C1C1F.toInt(); 2 -> 0xFF080B14.toInt(); else -> 0xFF0B0B0C.toInt() }

    fun key() = "e$ENGINE-s$shape-p$plate-t$tint-l$logoPct-r$rim-h$shine"

    companion object {
        /** Bump when the drawing code changes, so old cached icons are thrown away. */
        const val ENGINE = 4

        fun load(p: SharedPreferences) = IconTheme(
            p.getInt("iconShape", 1), p.getInt("iconPlate", 0), p.getInt("iconTint", 0), 54, 150, 60
        )
    }
}
