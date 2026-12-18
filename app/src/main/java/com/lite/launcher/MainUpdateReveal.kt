package com.lite.launcher

import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

// The animated reveal of the update banner.
// Extension functions on MainActivity; state lives in MainActivity.kt.

// Waits until the home screen is idle, then hands the animation to UpdateReveal.
internal fun MainActivity.startReveal(version: String) {
    if (revealing || bannerShown) return
    val busy = !started || floatOpen || drawerOpen || setup != null || rearrange || pendingRipple || returnWave.running
    if (busy) {
        if (++revealTries > 40) {
            revealTries = 0
            showBanner()
            prefs.edit().putString("updRevealed", version).apply()
            return
        }
        window.decorView.postDelayed({
            if (!bannerShown && !revealing && updInfo?.version == version) startReveal(version)
        }, 350)
        return
    }
    revealTries = 0
    revealing = true
    revealVersion = version
    val lp = updateBanner.layoutParams as LinearLayout.LayoutParams
    lp.height = 0
    lp.bottomMargin = 0
    updateBanner.visibility = View.GONE
    updateBanner.alpha = 0f
    val full = bannerFullHeight()
    val gap = dp(12)
    val panelTop = rectIn(panel)?.top ?: (resources.displayMetrics.heightPixels * 0.6f)
    val cx = (panel.paddingLeft + panel.width - panel.paddingRight) / 2f
    val cy = panelTop - gap - full / 2f
    updateBanner.pivotX = updateBanner.measuredWidth / 2f
    updateBanner.pivotY = full / 2f
    reveal = UpdateReveal(
        this, updateBanner, lp, clockView,
        shaken = listOf(homeLayer, strip),
        pushed = rippleList().filter { it !== strip },
        rectOf = { rectIn(it) }
    ) { popped ->
        if (popped) {
            bannerShown = true
            prefs.edit().putString("updRevealed", revealVersion).apply()
        }
        revealing = false
        reveal = null
    }.also { it.start(full, gap, cx, cy) }
}

internal fun MainActivity.cancelReveal() {
    reveal?.cancel()
}

internal fun MainActivity.applyUpdate(info: Updater.Info, cur: String, force: Boolean = false) {
    updInfo = info
    updSub.text = "v$cur  \u2192  v${info.version}  \u00B7  your settings stay"
    if (revealing) return
    if (force && bannerShown) {
        hideBanner()
        window.decorView.postDelayed({
            if (!bannerShown && !revealing && updInfo?.version == info.version) startReveal(info.version)
        }, 520)
        return
    }
    if (bannerShown) return
    if (force || prefs.getString("updRevealed", "") != info.version) startReveal(info.version) else showBanner()
}

internal fun MainActivity.showUpdateNotes() {
    val info = updInfo ?: return
    val raw = info.notes.ifBlank { Changelog.entries.firstOrNull { it.first == info.version }?.second?.joinToString("\n") { "- $it" } ?: "" }
    val text = raw.replace("\r", "").lines()
        .map { l -> l.trimEnd().removePrefix("### ").removePrefix("## ").removePrefix("# ").replaceFirst(Regex("^[-*] "), "\u2022  ") }
        .filter { !it.startsWith("**Full Changelog**") && !it.startsWith("Full Changelog") }
        .joinToString("\n")
        .trim()
    val col = column(TextView(this).apply {
        this.text = if (text.isBlank()) "No release notes yet." else text
        textSize = 14.5f
        setTextColor(Color.argb(210, 255, 255, 255))
        setLineSpacing(0f, 1.12f)
        setPadding(dp(2), dp(8), dp(2), dp(8))
    })
    showFloat(listOf("What's new in v${info.version}" to col), 520, { fadeViews(homeLayer, strip, out = true) }, { restoreAll() })
}

internal fun MainActivity.checkUpdate(force: Boolean = false) {
    val now = System.currentTimeMillis()
    val cur = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "0" } catch (_: Exception) { "0" }
    val remindOk = now >= prefs.getLong("updRemind", 0L)
    val cv = prefs.getString("updVer", null)
    val cu = prefs.getString("updUrl", null)
    if (!force && cv != null && cu != null && Updater.newer(cv, cur) && remindOk && prefs.getString("updSkip", "") != cv) {
        applyUpdate(Updater.Info(cv, cu, prefs.getLong("updSize", 0L), prefs.getString("updNotes", "") ?: ""), cur)
    }
    if (!force && now - updChecked < 2 * 60_000L) return
    updChecked = now
    Thread {
        val info = Updater.fetchLatest()
        runOnUiThread {
            if (info == null) {
                if (force) Toast.makeText(this, "Couldn't check for updates", Toast.LENGTH_SHORT).show()
                return@runOnUiThread
            }
            if (Updater.newer(info.version, cur)) {
                UpdateNotifier.found(this, info)
                if (force || (prefs.getLong("updRemind", 0L) <= System.currentTimeMillis() && prefs.getString("updSkip", "") != info.version)) {
                    applyUpdate(info, cur, force)
                }
            } else {
                prefs.edit().remove("updVer").remove("updUrl").remove("updNotes").apply()
                UpdateNotifier.clear(this)
                hideBanner()
                if (force) Toast.makeText(this, "You're up to date (v$cur)", Toast.LENGTH_SHORT).show()
            }
        }
    }.start()
}

internal fun MainActivity.scheduleUpdateJob() {
    try {
        val js = getSystemService(android.app.job.JobScheduler::class.java)
        js.cancel(77)
        if (js.getPendingJob(78) != null) return
        js.schedule(
            android.app.job.JobInfo.Builder(78, ComponentName(this, UpdateJob::class.java))
                .setPeriodic(2 * 3600_000L)
                .setRequiredNetworkType(android.app.job.JobInfo.NETWORK_TYPE_ANY)
                .build()
        )
    } catch (_: Exception) {}
}

internal fun MainActivity.changelogColumn(entries: List<Pair<String, List<String>>>): LinearLayout {
    val col = column()
    entries.forEach { (v, notes) ->
        col.addView(TextView(this).apply {
            text = "Version $v"
            textSize = 18f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(2), dp(8), 0, dp(6))
        })
        notes.forEach { n ->
            col.addView(TextView(this).apply {
                text = "\u2022  $n"
                textSize = 14.5f
                setTextColor(Color.argb(200, 255, 255, 255))
                setLineSpacing(0f, 1.1f)
                setPadding(dp(2), dp(3), dp(2), dp(5))
            })
        }
    }
    return col
}

internal fun MainActivity.showWhatsNewNow() {
    val cur = try { packageManager.getPackageInfo(packageName, 0).versionName ?: return } catch (_: Exception) { return }
    val e = Changelog.entries.filter { it.first == cur }.ifEmpty { Changelog.entries.take(1) }
    showFloat(listOf("What's new" to changelogColumn(e)), 520, { fadeViews(homeLayer, strip, out = true) }, { restoreAll() })
}

internal fun MainActivity.maybeShowWhatsNew() {
    if (setup != null) return
    val cur = try { packageManager.getPackageInfo(packageName, 0).versionName ?: return } catch (_: Exception) { return }
    val done = prefs.getBoolean("setupDone", false)
    val last = prefs.getString("lastSeenVer", null) ?: (if (done) "0.0" else null)
    if (last == null || !Updater.newer(cur, last)) {
        if (last == null) prefs.edit().putString("lastSeenVer", cur).apply()
        return
    }
    prefs.edit().putString("lastSeenVer", cur).apply()
    UpdateNotifier.clear(this)
    val shown = Changelog.entries.filter { it.first == cur }
    if (shown.isEmpty()) return
    window.decorView.postDelayed({
        if (!started || floatOpen || setup != null) return@postDelayed
        showFloat(listOf("What's new" to changelogColumn(shown)), 520, { fadeViews(homeLayer, strip, out = true) }, { restoreAll() })
    }, 1400)
}

internal fun MainActivity.startUpdate() {
    val info = updInfo ?: return
    if (updView != null) return
    if (!packageManager.canRequestPackageInstalls()) {
        Toast.makeText(this, "Allow Lite Home to install updates, then tap the banner again", Toast.LENGTH_LONG).show()
        try { startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))) } catch (_: Exception) {}
        return
    }
    val ring = TickRing(this).apply { smallText = "Downloading" }
    val head = TextView(this).apply {
        text = "Updating Lite Home"
        textSize = 22f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    val sub = TextView(this).apply {
        text = "to v${info.version}. Your settings stay as they are."
        textSize = 14f
        setTextColor(Color.argb(160, 255, 255, 255))
        gravity = Gravity.CENTER
    }
    val v = FrameLayout(this).apply {
        isClickable = true
        setBackgroundColor(Color.argb(240, 4, 4, 6))
        addView(ring, FrameLayout.LayoutParams(-1, dp(340), Gravity.CENTER))
        addView(head, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL).apply { topMargin = topB + dp(120) })
        addView(sub, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL).apply { topMargin = topB + dp(160) })
        alpha = 0f
        animate().setStartDelay(0).alpha(1f).setDuration(300).start()
    }
    rootFl.addView(v, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    updView = v
    fun close() {
        v.animate().setStartDelay(0).alpha(0f).setDuration(250).withEndAction { rootFl.removeView(v); updView = null }.start()
    }
    Thread {
        val f = Updater.download(this, info) { p -> runOnUiThread { ring.progress = p } }
        runOnUiThread {
            if (f == null) {
                Toast.makeText(this, "Download failed. Check your connection and try again.", Toast.LENGTH_LONG).show()
                close()
                return@runOnUiThread
            }
            ring.progress = 1f
            ring.spin = true
            ring.smallText = "Installing"
            sub.text = "Android will ask you to confirm."
            try {
                Updater.install(this, f)
            } catch (_: Exception) {
                Toast.makeText(this, "Couldn't start the install", Toast.LENGTH_LONG).show()
                close()
                return@runOnUiThread
            }
            v.postDelayed({ close() }, 6000)
        }
    }.start()
}
