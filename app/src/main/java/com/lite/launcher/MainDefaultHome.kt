package com.lite.launcher

import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast

// Default launcher role and keep-alive prompts.
// Extension functions on MainActivity; state lives in MainActivity.kt.

internal fun MainActivity.maybeAskDefault() {
    if (prefs.getBoolean("askedDefault", false)) return
    prefs.edit().putBoolean("askedDefault", true).apply()
    if (!setDefault()) askBattery()
}

internal fun MainActivity.setDefault(): Boolean {
    if (Build.VERSION.SDK_INT >= 29) {
        val rm = getSystemService(RoleManager::class.java)
        if (rm.isRoleHeld(RoleManager.ROLE_HOME)) {
            Toast.makeText(this, "Already your default launcher", Toast.LENGTH_SHORT).show()
            return false
        }
        if (rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
            try {
                startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), 7)
                return true
            } catch (_: Exception) {}
        }
    }
    try {
        startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
    } catch (_: Exception) {
        startActivity(Intent(Settings.ACTION_SETTINGS))
    }
    return true
}

@android.annotation.SuppressLint("BatteryLife")
internal fun MainActivity.askBattery() {
    if (prefs.getBoolean("askedBatt", false)) return
    prefs.edit().putBoolean("askedBatt", true).apply()
    if (getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)) {
        Toast.makeText(this, "Already kept alive", Toast.LENGTH_SHORT).show()
        return
    }
    try { startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) } catch (_: Exception) {}
}
