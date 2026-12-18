package com.lite.launcher

import android.content.Intent
import android.graphics.Color
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

// The menu that opens when you hold an empty spot on the home screen.
// Extension functions on MainActivity; state lives in MainActivity.kt.

@Suppress("DEPRECATION")
internal fun MainActivity.homeMenu() {
    val showSearch = prefs.getBoolean("search", true)
    val shadowOn = prefs.getBoolean("stripShadow", true)
    val items = listOf<Triple<Int, String, () -> Unit>>(
        Triple(0, "Choose wallpaper") { chooseWallpaper() },
        Triple(1, "Default launcher") { openHomeSettings() },
        Triple(2, "Icon style") { iconStyle() },
        Triple(3, "Dock") { dockSettings() },
        Triple(4, if (showSearch) "Hide search bar" else "Show search bar") {
            prefs.edit().putBoolean("search", !showSearch).apply()
            searchBar.visibility = if (!showSearch) View.VISIBLE else View.GONE
        },
        Triple(5, if (shadowOn) "Letter shadows: on" else "Letter shadows: off") {
            prefs.edit().putBoolean("stripShadow", !shadowOn).apply()
            strip.shadows = !shadowOn
        },
        Triple(6, "Drawer feel") { drawerFeel() },
        Triple(13, if (prefs.getBoolean("retAnim", true)) "Return animation: on" else "Return animation: off") {
            prefs.edit().putBoolean("retAnim", !prefs.getBoolean("retAnim", true)).apply()
        },
        Triple(11, "Card faces") {
            showFloat(listOf("Card faces" to facesColumn(null) {}), 560, { fadeViews(homeLayer, strip, out = true) }, { restoreAll() })
        },
        Triple(7, "Hidden apps") { hiddenAppsPicker() },
        Triple(8, if (LockService.instance == null) "Double-tap to lock (set up)" else if (prefs.getBoolean("dtLock", true)) "Double-tap to lock: on" else "Double-tap to lock: off") {
            if (LockService.instance == null) {
                Toast.makeText(this, "Turn on \"Lite Home lock\" in Accessibility. If it is greyed out: Settings > Apps > Lite Home > \u22EE > Allow restricted settings", Toast.LENGTH_LONG).show()
                try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (_: Exception) {}
            } else {
                prefs.edit().putBoolean("dtLock", !prefs.getBoolean("dtLock", true)).apply()
            }
        },
        Triple(9, "Backup & restore") { backupMenu() },
        Triple(10, "Keep launcher alive") { prefs.edit().putBoolean("askedBatt", false).apply(); askBattery() },
        Triple(14, "What's new") { showWhatsNewNow() },
        Triple(15, "Check for updates") { checkUpdate(true) },
        Triple(14, "Run setup again") { startSetup() }
    )
    val tint = IconTheme.load(prefs).tintColor
    val col = column()
    items.forEach { (kind, t, act) ->
        col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(9), dp(4), dp(9))
            addView(MenuGlyph(self, kind, tint), LinearLayout.LayoutParams(dp(26), dp(26)).apply { marginEnd = dp(16) })
            addView(TextView(self).apply { text = t; textSize = 17f; setTextColor(Color.WHITE) })
            setOnClickListener { closeFloat(); act() }
        })
    }
    val ver = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (_: Exception) { "" }
    col.addView(TextView(this).apply {
        text = "Lite Home $ver"
        textSize = 12f
        setTextColor(Color.argb(120, 255, 255, 255))
        setPadding(dp(4), dp(10), 0, dp(4))
        setOnLongClickListener {
            Toast.makeText(
                self,
                "Home return: $lastStartMs ms in onStart, $lastFrameMs ms to first draw\nLast app scan: $lastScanMs ms (${allApps.size} apps, in the background)\n$profileReport",
                Toast.LENGTH_LONG
            ).show()
            true
        }
    })
    showFloat(
        listOf("Lite Home" to col),
        minOf(690, (resources.displayMetrics.heightPixels / resources.displayMetrics.density).toInt() - 230),
        { fadeViews(homeLayer, strip, out = true) },
        { restoreAll() }
    )
}

@Suppress("DEPRECATION")
internal fun MainActivity.chooseWallpaper() = startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 8)

internal fun MainActivity.applyFeel() {
    strip.bendGain = 0.4f + prefs.getInt("bendP", 35) * 0.032f
    strip.resist = (prefs.getInt("resistP", 5) - 1) / 99f
}

internal fun MainActivity.drawerFeel() {
    val col = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(RulerView(self).apply {
            title = "Bend strength"
            value = prefs.getInt("bendP", 35)
            onChange = { v -> prefs.edit().putInt("bendP", v).apply(); applyFeel() }
        })
        addView(RulerView(self).apply {
            title = "Resistance"
            value = prefs.getInt("resistP", 5)
            onChange = { v -> prefs.edit().putInt("resistP", v).apply(); applyFeel() }
        })
        addView(label("Tick on each letter"))
        addView(chips(listOf("On", "Off"), { if (prefs.getBoolean("stripHaptic", true)) 0 else 1 }) {
            prefs.edit().putBoolean("stripHaptic", it == 0).apply()
            strip.haptics = it == 0
        })
        addView(label("Open the app when only one matches"))
        addView(chips(listOf("On", "Off"), { if (prefs.getBoolean("autoOne", false)) 0 else 1 }) {
            prefs.edit().putBoolean("autoOne", it == 0).apply()
        })
    }
    showFloat(listOf("Drawer feel" to col), 380, { fadeViews(homeLayer, out = true) }, { restoreAll() })
}

internal fun MainActivity.openHomeSettings() {
    try {
        startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
    } catch (_: Exception) {
        try { startActivity(Intent(Settings.ACTION_SETTINGS)) } catch (_: Exception) {}
    }
}

internal fun MainActivity.iconStyle() {
    val col = column()
    col.addView(label("Shape"))
    col.addView(chips(listOf("Circle", "Squircle", "Rounded"), { prefs.getInt("iconShape", 1) }) { setInt("iconShape", it) { themeChanged() } })
    col.addView(label("Plate"))
    col.addView(chips(listOf("Black", "Graphite", "Midnight"), { prefs.getInt("iconPlate", 0) }) { setInt("iconPlate", it) { themeChanged() } })
    col.addView(label("Logo color"))
    col.addView(chips(listOf("White", "Cream", "Grey"), { prefs.getInt("iconTint", 0) }) { setInt("iconTint", it) { themeChanged() } })
    showFloat(listOf("Icon style" to col), 270, { fadeViews(panel, searchBar, strip, clockView, out = true) }, { restoreAll() }, aboveDock = true)
}

internal fun MainActivity.themeChanged() {
    renderDock()
    setup?.refresh()
    IconFactory.prewarm(this) { refreshDrawerList(); IconFactory.warm(this) }
}

internal fun MainActivity.dockSettings() {
    val col = column()
    col.addView(RulerView(this).apply {
        title = "Icon size"
        value = Math.round(prefs.getInt("dockS", 20) * 99f / 40f) + 1
        onChange = { v -> prefs.edit().putInt("dockS", Math.round((v - 1) * 40f / 99f)).apply(); renderDock() }
    })
    col.addView(label("Number of icons"))
    col.addView(chips(listOf("3", "4", "5", "6"), { prefs.getInt("dockN", 4) - 3 }) { setInt("dockN", it + 3) { renderDock() } })
    col.addView(label("Rows"))
    col.addView(chips(listOf("1", "2", "3"), { dockRows() - 1 }) { setInt("dockRows", it + 1) { renderDock() } })
    col.addView(label("Rows are"))
    col.addView(chips(listOf("Stacked", "Swipable"), { prefs.getInt("dockMode", 0) }) { setInt("dockMode", it) { renderDock() } })
    col.addView(TextView(this).apply {
        text = "Rearrange dock"
        textSize = 15f
        setTextColor(Color.WHITE)
        setPadding(0, dp(10), 0, dp(4))
        setOnClickListener { closeFloat(); startRearrange() }
    })
    col.addView(TextView(this).apply {
        text = "Reset dock"
        textSize = 15f
        setTextColor(Color.WHITE)
        setPadding(0, dp(10), 0, dp(4))
        setOnClickListener {
            prefs.edit().putInt("dockS", 20).putInt("dockN", 4).putInt("dockRows", 1).putInt("dockMode", 0).apply()
            renderDock()
            closeFloat()
        }
    })
    showFloat(listOf("Dock" to col), 300, { fadeViews(panel, searchBar, strip, clockView, out = true) }, { restoreAll() }, aboveDock = true)
}
