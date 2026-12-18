package com.lite.launcher

// Building the home screen UI.
// Extension functions on MainActivity; state lives in MainActivity.kt.

// One-time preference migrations from older scale ranges so existing user layouts stay consistent across updates.
internal fun MainActivity.migrateLegacyPreferences() {
    if (!prefs.getBoolean("feelV2", false)) {
        prefs.edit().putInt("bendP", prefs.getInt("bendP", 70) / 2).putBoolean("feelV2", true).apply()
    }
    if (!prefs.getBoolean("clockV3", false)) {
        val old = 0.4f + prefs.getInt("sizeP", 67) * 0.009f
        prefs.edit()
            .putInt("sizeP", Math.round(old / 0.03f).coerceIn(5, 100))
            .putInt("pxP", prefs.getInt("pxP", 50).coerceIn(5, 100))
            .putInt("pyP", prefs.getInt("pyP", 32).coerceIn(5, 100))
            .putBoolean("clockV3", true)
            .apply()
    }
    if (!prefs.getBoolean("clockV2", false)) {
        prefs.edit().putInt("pxP", 50).putInt("pyP", 32).putBoolean("clockV2", true).apply()
    }
}
