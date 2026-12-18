package com.lite.launcher

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

// Drawer data: app list, groups, rows, menu rows.
// Extension functions on MainActivity; state lives in MainActivity.kt.

internal fun MainActivity.letterOf(label: String): String {
    val n = java.text.Normalizer.normalize(label.trim(), java.text.Normalizer.Form.NFD)
    val ch = n.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() ?: return "#"
    return if (ch in 'A'..'Z') ch.toString() else "#"
}

internal fun MainActivity.loadDrawerData() {
    allApps = allApps.map {
        AppEntry(prefs.getString("ren_${it.pkg}", null)?.takeIf { s -> s.isNotBlank() } ?: origLabels[it.pkg] ?: it.label, it.pkg)
    }.sortedBy { it.label.lowercase() }
    val hid = hiddenSet()
    drawerApps = allApps.filter { it.pkg !in hid }
    if (!prefs.getBoolean("seenInit", false)) {
        prefs.edit().putStringSet("seen", allApps.map { it.pkg }.toSet()).putBoolean("seenInit", true).apply()
        newApps = emptySet()
    } else {
        val seen = prefs.getStringSet("seen", emptySet()) ?: emptySet()
        newApps = drawerApps.map { it.pkg }.filter { it !in seen }.toSet()
    }
    groups = drawerApps.groupBy { letterOf(it.label) }.toSortedMap(compareBy<String> { if (it == "#") "\uFFFF" else it })
    keys = listOf("*") + groups.keys.filter { it != "#" } + listOf("°")
    if (keys != lastKeys) {
        lastKeys = keys
        strip.labels = keys
        layoutStrip()
    }
    listBuilt = false
    refreshDrawerList()
}

internal fun MainActivity.refreshDrawerList() {
    if (!stripReady) return
    listBuilt = false
    if (floatOpen && heldRow != null) {
        ((heldRow as? android.view.ViewGroup)?.getChildAt(0) as? ImageView)?.setImageBitmap(IconFactory.get(this, heldPkg))
        return
    }
    if (!drawerOpen) { schedulePrebuild(); return }
    if (contentMode != DrawerMode.APP_LIST) return
    val y = drawerScroll.scrollY
    buildList(if (searching) searchEdit.text.toString() else null)
    drawerScroll.post { drawerScroll.scrollTo(0, y) }
}

internal fun MainActivity.dockApps(): List<AppEntry> = (0 until 18).filter { it % 6 < dockN() && it / 6 < dockRows() }.mapNotNull { i ->
    val p = prefs.getString("dock$i", null) ?: return@mapNotNull null
    try {
        packageManager.getApplicationInfo(p.substringBefore('@'), 0)
        AppEntry(labelOf(p), p)
    } catch (_: Exception) {
        null
    }
}

internal fun MainActivity.menuEntries(): List<Pair<String, () -> Unit>> = listOf(
    "Icon style" to { iconStyle() },
    "Dock" to { dockSettings() },
    "Choose wallpaper" to { chooseWallpaper() }
)

internal fun MainActivity.shadowed(t: TextView) = t.apply { setShadowLayer(dpf(4f), 0f, 0f, 0xB0000000.toInt()) }

internal fun MainActivity.emptyNote(t: String) = TextView(this).apply {
    text = t
    textSize = 16f
    setTextColor(Color.argb(150, 255, 255, 255))
    setPadding(0, dp(24), 0, 0)
}

internal fun MainActivity.headerView(s: String) = shadowed(TextView(this)).apply {
    text = s
    textSize = 20f
    typeface = Typeface.DEFAULT_BOLD
    setTextColor(Color.WHITE)
    setPadding(0, dp(14), 0, dp(4))
}

internal fun MainActivity.appRow(a: AppEntry, async: Boolean): View = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL
    setPadding(0, dp(5), 0, dp(5))
    val iv = ImageView(self).apply { tag = a.pkg }
    if (async) IconFactory.load(self, a.pkg) { b -> if (iv.tag == a.pkg) iv.setImageBitmap(b) }
    else iv.setImageBitmap(IconFactory.get(self, a.pkg))
    addView(iv, LinearLayout.LayoutParams(dp(46), dp(46)))
    val isNew = a.pkg in newApps
    addView(shadowed(TextView(self)).apply {
        text = a.label
        textSize = 18f
        setTextColor(Color.WHITE)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        if (isNew) {
            compoundDrawablePadding = dp(10)
            setCompoundDrawablesRelativeWithIntrinsicBounds(
                null,
                null,
                GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE); setSize(dp(7), dp(7)) },
                null
            )
        }
    }, if (isNew) LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(18) } else LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(18) })
    setOnClickListener { closeDrawer(); launch(a.pkg) }
    setOnLongClickListener { appMenu(a, this); true }
}

internal fun MainActivity.menuRow(label: String, action: () -> Unit): View = shadowed(TextView(this)).apply {
    text = label
    textSize = 20f
    setTextColor(Color.WHITE)
    setPadding(0, dp(12), 0, dp(12))
    setOnClickListener { closeDrawer(); action() }
}

/** Builds the A-Z list when the phone is idle, so opening the drawer only has to show it. */
internal fun MainActivity.schedulePrebuild() {
    if (prebuildQueued || listBuilt || !drawerColReady) return
    prebuildQueued = true
    android.os.Looper.myQueue().addIdleHandler {
        prebuildQueued = false
        if (!listBuilt && !drawerOpen && !searching && !floatOpen && groups.isNotEmpty()) buildList(null)
        false
    }
}

internal fun MainActivity.buildList(filter: String?) {
    contentMode = DrawerMode.APP_LIST
    drawerCol.removeAllViews()
    heads.clear()
    if (filter.isNullOrEmpty()) {
        if (!searching) drawerCol.addView(topSpacer())
        for ((k, list) in groups) {
            val h = headerView(k)
            heads[k] = h
            drawerCol.addView(h)
            list.forEach { drawerCol.addView(appRow(it, true)) }
        }
        listBuilt = true
    } else {
        val q = filter.lowercase()
        val res = drawerApps.filter { it.label.lowercase().contains(q) }
        val calc = Calc.eval(filter)
        if (calc != null) drawerCol.addView(calcRow(calc))
        else if (res.isEmpty()) drawerCol.addView(emptyNote("No apps found"))
        res.forEach { drawerCol.addView(appRow(it, true)) }
        listBuilt = false
    }
}

internal fun MainActivity.copyText(t: String) {
    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("result", t))
    Toast.makeText(this, "Copied $t", Toast.LENGTH_SHORT).show()
}

internal fun MainActivity.calcRow(res: String): View = column(
    shadowed(TextView(this)).apply {
        text = "= $res"
        textSize = 30f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    },
    shadowed(TextView(this)).apply {
        text = "Tap to copy"
        textSize = 13f
        setTextColor(Color.argb(150, 255, 255, 255))
    }
).apply {
    setPadding(0, dp(10), 0, dp(14))
    setOnClickListener { copyText(res) }
}

internal fun MainActivity.topSpacer() = View(this).apply {
    layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, (resources.displayMetrics.heightPixels * 0.5f).toInt())
}

internal fun MainActivity.showMenu() {
    contentMode = DrawerMode.MENU
    listBuilt = false
    drawerCol.removeAllViews()
    heads.clear()
    drawerCol.addView(topSpacer())
    val h = headerView("Lite Home")
    heads["°"] = h
    drawerCol.addView(h)
    menuEntries().forEach { drawerCol.addView(menuRow(it.first, it.second)) }
}
