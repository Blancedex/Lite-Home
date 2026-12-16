package com.lite.launcher

import android.content.SharedPreferences

/** What one side of a flip card can show. [id] is the value saved in the preferences. */
enum class CardFace(val id: Int, val title: String) {
    BATTERY(0, "Battery"),
    FLASHLIGHT(1, "Flashlight"),
    BLUETOOTH(2, "Bluetooth"),
    DND(3, "Do Not Disturb");

    companion object {
        fun fromId(id: Int): CardFace = entries.find { it.id == id } ?: BATTERY

        /**
         * Resets the saved layout to the defaults if it points at a face that no longer exists
         * (the old Wi-Fi, Calculator, Battery saver and Location faces) or shows one face twice.
         */
        fun sanitize(prefs: SharedPreferences, keyOf: (card: Int, side: Int) -> String) {
            val saved = (0..1).flatMap { c -> (0..1).map { s -> prefs.getInt(keyOf(c, s), c * 2 + s) } }
            val valid = saved.all { id -> entries.any { it.id == id } } && saved.toSet().size == saved.size
            if (valid) return
            val ed = prefs.edit()
            for (c in 0..1) for (s in 0..1) ed.remove(keyOf(c, s))
            ed.apply()
        }
    }
}
