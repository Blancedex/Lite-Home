package com.lite.launcher

import android.content.SharedPreferences
import android.graphics.Color

enum class IconShape(val id: Int) {
    CIRCLE(0),
    SQUIRCLE(1),
    ROUNDED(2);

    companion object {
        fun fromId(id: Int): IconShape = entries.find { it.id == id } ?: SQUIRCLE
    }
}

enum class IconPlate(val id: Int, val topColor: Int, val bottomColor: Int) {
    BLACK(0, 0xFF2A2A2D.toInt(), 0xFF0B0B0C.toInt()),
    GRAPHITE(1, 0xFF3A3A3F.toInt(), 0xFF1C1C1F.toInt()),
    MIDNIGHT(2, 0xFF1B2236.toInt(), 0xFF080B14.toInt());

    companion object {
        fun fromId(id: Int): IconPlate = entries.find { it.id == id } ?: BLACK
    }
}

enum class IconTint(val id: Int, val color: Int) {
    WHITE(0, Color.WHITE),
    CREAM(1, 0xFFF2E9D8.toInt()),
    GREY(2, 0xFFB9B9BF.toInt());

    companion object {
        fun fromId(id: Int): IconTint = entries.find { it.id == id } ?: WHITE
    }
}

data class IconTheme(
    val shape: Int,
    val plate: Int,
    val tint: Int,
    val logoPct: Int,
    val rim: Int,
    val shine: Int
) {
    val iconShape: IconShape
        get() = IconShape.fromId(shape)

    val iconPlate: IconPlate
        get() = IconPlate.fromId(plate)

    val iconTint: IconTint
        get() = IconTint.fromId(tint)

    val tintColor: Int
        get() = iconTint.color

    val plateTop: Int
        get() = iconPlate.topColor

    val plateBottom: Int
        get() = iconPlate.bottomColor

    fun key() = "e$ENGINE-s$shape-p$plate-t$tint-l$logoPct-r$rim-h$shine"

    companion object {
        // Increment when icon rendering changes to invalidate cached bitmaps.
        const val ENGINE = 4

        fun load(prefs: SharedPreferences) = IconTheme(
            shape = prefs.getInt("iconShape", IconShape.SQUIRCLE.id),
            plate = prefs.getInt("iconPlate", IconPlate.BLACK.id),
            tint = prefs.getInt("iconTint", IconTint.WHITE.id),
            logoPct = 54,
            rim = 150,
            shine = 60
        )
    }
}
