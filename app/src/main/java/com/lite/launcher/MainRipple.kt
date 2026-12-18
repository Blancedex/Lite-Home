package com.lite.launcher

import android.app.NotificationManager
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PointF
import android.hardware.camera2.CameraManager
import android.os.PowerManager
import android.view.View
import android.widget.LinearLayout

// The wave that plays when you come back to the home screen.
// Extension functions on MainActivity; state lives in MainActivity.kt.

internal fun MainActivity.rippleList(): List<View> {
    val l = ArrayList<View>()
    for (i in 0 until panel.childCount) {
        val c = panel.getChildAt(i)
        if (c.visibility == View.GONE) continue
        if (c is LinearLayout && c.childCount > 1 && c.getChildAt(0) is FlipCard) {
            for (k in 0 until c.childCount) l.add(c.getChildAt(k))
        } else {
            l.add(c)
        }
    }
    if (prefs.getBoolean("search", true)) l.add(searchBar)
    l.addAll(dockSlotViews)
    l.add(strip)
    return l
}

internal fun MainActivity.rippleOrigin(): PointF {
    val key = lastLaunched
    if (key != null) {
        dockSlotViews.firstOrNull { it.tag == key }?.let { sl ->
            rectIn(sl)?.let { return PointF(it.centerX(), it.centerY()) }
        }
    }
    return rectIn(dock)?.let { PointF(it.centerX(), it.centerY()) }
        ?: PointF(resources.displayMetrics.widthPixels / 2f, resources.displayMetrics.heightPixels * 0.93f)
}

// The wave itself lives in ReturnWave; these hooks decide when it hides, starts and stops.
internal fun MainActivity.prepareRipple() {
    cancelRipple()
    if (!prefs.getBoolean("retAnim", true) || rearrange || setup != null) return
    rippleItems = rippleList()
    returnWave.prepare(rippleItems)
    pendingRipple = true
    val fb = Runnable { if (pendingRipple) runRipple() }
    rippleFallback = fb
    window.decorView.postDelayed(fb, 250)
}

internal fun MainActivity.runRipple(origin: PointF = rippleOrigin()) {
    pendingRipple = false
    rippleFallback?.let { window.decorView.removeCallbacks(it) }
    rippleFallback = null
    returnWave.run(origin)
}

internal fun MainActivity.cancelRipple() {
    cancelReveal()
    rippleFallback?.let { window.decorView.removeCallbacks(it) }
    rippleFallback = null
    returnWave.cancel()
    pendingRipple = false
}

internal fun MainActivity.registerLate() {
    registerReceiver(btRx, IntentFilter(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED).apply { addAction(BluetoothAdapter.ACTION_STATE_CHANGED) })
    registerReceiver(battRx, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { showBattery(it) }
    registerReceiver(pwrRx, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
    registerReceiver(dndRx, IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED))
    try { getSystemService(CameraManager::class.java)?.registerTorchCallback(torchCb, null) } catch (_: Exception) {}
    showDnd()
    refreshHeadphones()
    refreshMusic()
}
