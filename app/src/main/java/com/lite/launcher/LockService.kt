package com.lite.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/** Does one thing: locks the screen when the launcher asks (double-tap on empty home space). Reads nothing from the screen. */
class LockService : AccessibilityService() {
    companion object { @Volatile var instance: LockService? = null }

    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    fun lock() { performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) }
}
