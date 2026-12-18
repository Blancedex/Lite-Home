package com.lite.launcher

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Intent
import android.os.Build

// Bluetooth card.
// Extension functions on MainActivity; state lives in MainActivity.kt.

internal fun MainActivity.showBt(label: String, text: String, size: Float, on: Boolean, headphones: Boolean) {
    btLabel.text = label
    hpValue.text = text
    hpValue.textSize = size
    if (btGlyphBmp == null) btGlyphBmp = Lawn.byName(this, "bluetooth")
    if (hpGlyphBmp == null) hpGlyphBmp = Lawn.byName(this, "headphones")
    btRing.setGlyph(if (headphones) hpGlyphBmp else null)
    btRing.setOn(on, on != btRing.isOn)
}

internal fun MainActivity.refreshHeadphones() {
    if (Build.VERSION.SDK_INT >= 31 && !has(Manifest.permission.BLUETOOTH_CONNECT)) {
        showBt("Bluetooth", "Allow", 22f, false, false)
        return
    }
    val ad = getSystemService(BluetoothManager::class.java)?.adapter ?: run {
        showBt("Bluetooth", "n/a", 22f, false, false)
        return
    }
    val real = ad.state == BluetoothAdapter.STATE_ON || ad.state == BluetoothAdapter.STATE_TURNING_ON
    // Ignore transient adapter state broadcasts during the 3s toggle grace period so the UI ring doesn't flicker.
    btPending?.let { p -> if (System.currentTimeMillis() > btPendingUntil || p == real) btPending = null else return }
    if (!real) {
        showBt("Bluetooth", "Off", 26f, false, false)
        return
    }
    showBt("Bluetooth", "On", 26f, true, false)
    ad.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
            proxy.connectedDevices.firstOrNull()?.name?.let { showBt("Headphones", it, 13f, true, true) }
            ad.closeProfileProxy(p, proxy)
        }
        override fun onServiceDisconnected(p: Int) {}
    }, BluetoothProfile.A2DP)
}

@Suppress("DEPRECATION")
internal fun MainActivity.toggleBt() {
    if (Build.VERSION.SDK_INT >= 31 && !has(Manifest.permission.BLUETOOTH_CONNECT)) {
        askPermissions()
        return
    }
    val ad = getSystemService(BluetoothManager::class.java)?.adapter ?: return
    tick()
    val wasOn = ad.state == BluetoothAdapter.STATE_ON || ad.state == BluetoothAdapter.STATE_TURNING_ON
    btPending = !wasOn
    btPendingUntil = System.currentTimeMillis() + 3000
    showBt("Bluetooth", if (wasOn) "Off" else "On", 26f, !wasOn, false)
    try {
        if (wasOn) ad.disable()
        else if (!ad.enable()) startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
    } catch (_: SecurityException) {}
    btRing.postDelayed({ refreshHeadphones() }, 1200)
}
