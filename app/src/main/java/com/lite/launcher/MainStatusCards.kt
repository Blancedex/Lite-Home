package com.lite.launcher

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast

// Battery, permissions, flashlight and Do Not Disturb cards.
// Extension functions on MainActivity; state lives in MainActivity.kt.

internal fun MainActivity.showBattery(i: Intent) {
    val sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    val p = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / sc
    val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val ch = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
    lastBatt = i
    val saver = getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
    battValue.text = "$p%"
    battLabel.text = if (saver) "Battery saver" else if (ch) "Charging" else "Battery"
    battRing.set(p, ch)
}

internal fun MainActivity.has(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

internal fun MainActivity.askPermissions(): Boolean {
    if (Build.VERSION.SDK_INT >= 31 && !has(Manifest.permission.BLUETOOTH_CONNECT)) {
        requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1)
        return true
    }
    return false
}

internal fun MainActivity.findTorch(): String? {
    val cm = getSystemService(CameraManager::class.java) ?: return null
    return try {
        cm.cameraIdList.firstOrNull { id ->
            val c = cm.getCameraCharacteristics(id)
            c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
    } catch (_: Exception) {
        null
    }
}

internal fun MainActivity.showTorch() {
    flashValue.text = if (torchOn) "On" else "Off"
    flashRing.setOn(torchOn, torchOn != flashRing.isOn)
}

internal fun MainActivity.toggleTorch() {
    val id = torchId
    if (id == null) {
        Toast.makeText(this, "No flashlight found", Toast.LENGTH_SHORT).show()
        return
    }
    tick()
    val want = !torchOn
    try {
        getSystemService(CameraManager::class.java).setTorchMode(id, want)
        torchOn = want
        showTorch()
    } catch (_: Exception) {
        Toast.makeText(this, "Flashlight is busy (camera in use)", Toast.LENGTH_SHORT).show()
    }
}

internal fun MainActivity.dndOn(): Boolean {
    val f = getSystemService(NotificationManager::class.java)?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
    return f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
}

internal fun MainActivity.showDnd(on: Boolean = dndOn()) {
    if (!dndRingReady) return
    dndValue.text = if (on) "On" else "Off"
    dndRing.setOn(on, on != dndRing.isOn)
}

internal fun MainActivity.toggleDnd() {
    val nm = getSystemService(NotificationManager::class.java) ?: return
    if (!nm.isNotificationPolicyAccessGranted) {
        Toast.makeText(this, "Allow Lite Home under Do Not Disturb access, then tap again", Toast.LENGTH_LONG).show()
        try { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) } catch (_: Exception) {}
        return
    }
    tick()
    val want = !dndOn()
    try {
        nm.setInterruptionFilter(if (want) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
        showDnd(want)
    } catch (_: Exception) {}
    dndRing.postDelayed({ showDnd() }, 900)
}
