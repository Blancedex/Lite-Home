package com.lite.launcher

import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Process
import android.provider.AlarmClock
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

// App scanning and the full-screen app picker.
// Extension functions on MainActivity; state lives in MainActivity.kt.

// Queries standard launcher intents, LauncherApps (including secondary/cloned user profiles), and installed packages
// so apps hidden from standard launcher queries by OEM Settings remain accessible.
internal fun MainActivity.apps(): List<AppEntry> {
    val pm = packageManager
    val map = LinkedHashMap<String, AppEntry>()
    fun add(pk: String, lbl: String) {
        if (pk != packageName && pk !in map) {
            origLabels[pk] = lbl
            map[pk] = AppEntry(prefs.getString("ren_$pk", null)?.takeIf { it.isNotBlank() } ?: lbl, pk)
        }
    }
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    pm.queryIntentActivities(i, 0).forEach { add(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
    try {
        getSystemService(LauncherApps::class.java)?.getActivityList(null, Process.myUserHandle())?.forEach { la ->
            val pk = la.applicationInfo.packageName
            if (pk != packageName && pk !in map) {
                add(pk, la.label.toString())
            }
        }
    } catch (_: Exception) {}

    // Cloned and work-profile apps run under separate UserHandles; key them as "package@userSerial".
    profileReport = "Profiles: 1"
    try {
        val la = getSystemService(LauncherApps::class.java)
        val um = getSystemService(android.os.UserManager::class.java)
        val me = Process.myUserHandle()
        val others = la.profiles.filter { it != me }
        profileReport = "Profiles: ${1 + others.size}"
        for (u in others) {
            val serial = um.getSerialNumberForUser(u)
            var n = 0
            la.getActivityList(null, u).forEach { act ->
                val pk = act.applicationInfo.packageName
                if (pk != packageName) {
                    n++
                    val key = "$pk@$serial"
                    if (key !in map) {
                        origLabels[key] = act.label.toString() + " (clone)"
                        map[key] = AppEntry(prefs.getString("ren_$key", null)?.takeIf { it.isNotBlank() } ?: (act.label.toString() + " (clone)"), key)
                    }
                }
            }
            profileReport += ", user $serial: $n apps"
        }
    } catch (_: Exception) {}

    try {
        pm.getInstalledApplications(0).forEach { ai ->
            if (ai.packageName != packageName && ai.packageName !in map && pm.getLaunchIntentForPackage(ai.packageName) != null) {
                add(ai.packageName, pm.getApplicationLabel(ai).toString())
            }
        }
    } catch (_: Exception) {}
    return map.values.sortedBy { it.label.lowercase() }
}

internal fun MainActivity.scheduleScan(force: Boolean = false) {
    if (scanning) {
        if (force) appsDirty = true
        return
    }
    val stale = System.currentTimeMillis() - appsLoadedAt > 10 * 60 * 1000L
    if (!force && !appsDirty && !stale && allApps.isNotEmpty()) return
    scanning = true
    Thread {
        val t0 = android.os.SystemClock.elapsedRealtime()
        val list = try { apps() } catch (_: Exception) { null }
        val ms = android.os.SystemClock.elapsedRealtime() - t0
        runOnUiThread {
            scanning = false
            val retry = appsDirty
            if (list != null) {
                lastScanMs = ms
                appsLoadedAt = System.currentTimeMillis()
                appsDirty = false
                if (list.map { it.pkg to it.label } != allApps.map { it.pkg to it.label }) {
                    allApps = list
                    loadDrawerData()
                }
            }
            if (retry) scheduleScan(true)
        }
    }.start()
}

internal fun MainActivity.hiddenSet(): Set<String> = prefs.getStringSet("hidden", emptySet()) ?: emptySet()

internal fun MainActivity.labelOf(pkg: String): String = allApps.firstOrNull { it.pkg == pkg }?.label
    ?: try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg.substringBefore('@'), 0)).toString() } catch (_: Exception) { pkg }

internal fun MainActivity.launch(key: String) {
    markSeen(key)
    lastLaunched = key
    if (key.contains('@')) {
        try {
            val la = getSystemService(LauncherApps::class.java)
            val um = getSystemService(android.os.UserManager::class.java)
            val u = um.getUserForSerialNumber(key.substringAfter('@').toLong())
            val base = key.substringBefore('@')
            la.getActivityList(base, u).firstOrNull()?.let { la.startMainActivity(it.componentName, u, null, null) }
        } catch (_: Exception) {
            Toast.makeText(this, "Couldn't open that app", Toast.LENGTH_SHORT).show()
        }
        return
    }
    val li = packageManager.getLaunchIntentForPackage(key)
    if (li != null) {
        try { startActivity(li); return } catch (_: Exception) {}
    }
    try {
        val la = getSystemService(LauncherApps::class.java)
        la.getActivityList(key, Process.myUserHandle()).firstOrNull()?.let { la.startMainActivity(it.componentName, Process.myUserHandle(), null, null) }
    } catch (_: Exception) {}
}

internal fun MainActivity.markSeen(pkg: String) {
    if (pkg !in newApps) return
    val st = HashSet(prefs.getStringSet("seen", emptySet()) ?: emptySet())
    st.add(pkg)
    prefs.edit().putStringSet("seen", st).apply()
    newApps = newApps - pkg
}

internal fun MainActivity.openClockApp() = tryStart(Intent(AlarmClock.ACTION_SHOW_ALARMS))

internal fun MainActivity.openCalendarApp() = tryStart(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR))

internal fun MainActivity.icon(pkg: String): Drawable? = try { packageManager.getApplicationIcon(pkg.substringBefore('@')) } catch (_: Exception) { null }

internal fun MainActivity.appPicker(title: String, hint: String?, multi: Boolean, chosen: Set<String>, done: (Set<String>) -> Unit) {
    val all = if (allApps.isEmpty()) apps() else allApps
    val sel = chosen.toMutableSet()
    val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    fun fill(q: String) {
        grid.removeAllViews()
        all.filter { it.label.contains(q, true) }.chunked(4).forEach { rowApps ->
            val r = LinearLayout(this)
            for (k in 0 until 4) {
                val a = rowApps.getOrNull(k)
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    setPadding(0, dp(8), 0, dp(8))
                    if (a != null) {
                        val ring = FrameLayout(self)
                        ring.addView(ImageView(self).apply { setImageBitmap(IconFactory.get(self, a.pkg)) }, FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER))
                        val badge = TextView(self).apply {
                            text = "\u2713"
                            textSize = 12f
                            setTextColor(Color.BLACK)
                            gravity = Gravity.CENTER
                            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) }
                        }
                        ring.addView(badge, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP or Gravity.END))
                        fun upd() {
                            val on = multi && a.pkg in sel
                            badge.visibility = if (on) View.VISIBLE else View.GONE
                            ring.background = if (on) GradientDrawable().apply {
                                cornerRadius = dp(16).toFloat()
                                setColor(Color.argb(40, 255, 255, 255))
                                setStroke(dp(2), Color.WHITE)
                            } else null
                        }
                        upd()
                        addView(ring, LinearLayout.LayoutParams(dp(64), dp(64)))
                        addView(TextView(self).apply {
                            text = a.label
                            textSize = 12f
                            setTextColor(Color.WHITE)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                            gravity = Gravity.CENTER
                        })
                        setOnClickListener {
                            if (multi) {
                                if (!sel.add(a.pkg)) sel.remove(a.pkg)
                                upd()
                            } else {
                                closeFloat()
                                done(setOf(a.pkg))
                            }
                        }
                    }
                }
                r.addView(cell, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            }
            grid.addView(r)
        }
    }
    val search = EditText(this).apply {
        this.hint = "Search apps"
        setHintTextColor(Color.argb(140, 255, 255, 255))
        setTextColor(Color.WHITE)
        setSingleLine()
        background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(Color.argb(40, 255, 255, 255)) }
        setPadding(dp(18), dp(12), dp(18), dp(12))
        addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = fill(s.toString())
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
    }
    val col = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        if (hint != null) addView(label(hint))
        addView(search, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(6); bottomMargin = dp(6) })
        addView(grid)
    }
    fill("")
    val h = ((resources.displayMetrics.heightPixels * 0.56f) / resources.displayMetrics.density).toInt()
    showFloat(
        listOf(title to col),
        h,
        { fadeViews(homeLayer, strip, out = true) },
        { restoreAll() },
        doneLabel = if (multi) "Save" else "Cancel",
        onDone = if (multi) ({ done(sel) }) else null,
        ime = true
    )
}
