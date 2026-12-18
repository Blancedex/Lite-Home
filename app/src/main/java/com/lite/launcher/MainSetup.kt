package com.lite.launcher

import android.Manifest
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar

// First-run setup flow.
// Extension functions on MainActivity; state lives in MainActivity.kt.

internal fun MainActivity.pillBtn(text: String, action: () -> Unit) = TextView(this).apply {
    this.text = text
    textSize = 15f
    setTextColor(Color.WHITE)
    gravity = Gravity.CENTER
    setPadding(dp(20), dp(13), dp(20), dp(13))
    background = GradientDrawable().apply {
        cornerRadius = dpf(28f)
        setColor(Color.argb(34, 255, 255, 255))
        setStroke(dp(1), Color.argb(70, 255, 255, 255))
    }
    setOnClickListener { tick(); action() }
    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
}

internal fun MainActivity.dockIcons(): List<Bitmap> {
    val out = ArrayList<Bitmap>()
    for (i in 0 until 6) {
        val pk = prefs.getString("dock$i", null) ?: continue
        try { out.add(IconFactory.get(this, pk)) } catch (_: Exception) {}
    }
    if (out.size < 6) {
        for (a in drawerApps) {
            if (out.size >= 6) break
            try { out.add(IconFactory.get(this, a.pkg)) } catch (_: Exception) {}
        }
    }
    return out
}

internal fun MainActivity.rectIn(v: View?): RectF? {
    if (v == null || v.width == 0) return null
    val vl = IntArray(2)
    v.getLocationInWindow(vl)
    val rl = IntArray(2)
    rootFl.getLocationInWindow(rl)
    return RectF((vl[0] - rl[0]).toFloat(), (vl[1] - rl[1]).toFloat(), (vl[0] - rl[0] + v.width).toFloat(), (vl[1] - rl[1] + v.height).toFloat())
}

internal fun MainActivity.startSetup(resume: Boolean = false) {
    if (setup != null || floatOpen || drawerOpen || rearrange) return
    cancelRipple()
    if (!resume) prefs.edit().putInt("setupIdx", 0).apply()
    val f = SetupFlow(
        this,
        setupSlides(),
        topB,
        navB,
        if (resume) prefs.getInt("setupIdx", 0) else 0,
        !resume,
        { pv -> applyClockTo(pv, false) },
        { dockIcons() },
        { intArrayOf(prefs.getInt("bendP", 35), prefs.getInt("resistP", 5), prefs.getInt("dockS", 20), prefs.getInt("dockN", 4)) },
        { i -> prefs.edit().putInt("setupIdx", i).apply() },
        { revealHome() },
        { endSetup() }
    )
    rootFl.addView(f, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    setup = f
}

internal fun MainActivity.endSetup() {
    val f = setup ?: return
    dockChanged = null
    setup = null
    rootFl.removeView(f)
    prefs.edit().putBoolean("setupDone", true).remove("setupIdx").apply()
}

internal fun MainActivity.revealHome() {
    rippleItems = rippleList()
    returnWave.prepare(rippleItems)
    runRipple(PointF(resources.displayMetrics.widthPixels / 2f, resources.displayMetrics.heightPixels * 0.95f))
}

internal fun MainActivity.isDefaultHome() = Build.VERSION.SDK_INT >= 29 && getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true

internal fun MainActivity.hasMusicAccess() = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true

internal fun MainActivity.hasDndAccess() = getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true

internal fun MainActivity.ignoresBattery() = getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) == true

internal fun MainActivity.hasNearby() = Build.VERSION.SDK_INT < 31 || has(Manifest.permission.BLUETOOTH_CONNECT)

internal fun MainActivity.surpriseMe() {
    val r = java.util.Random()
    val e = prefs.edit()
    e.putInt("style", r.nextInt(3))
        .putInt("face", r.nextInt(ClockFont.entries.size))
        .putInt("sizeP", 26 + r.nextInt(22))
        .putInt("pxP", 38 + r.nextInt(25))
        .putInt("pyP", 24 + r.nextInt(18))
        .putInt("date", r.nextInt(DateFormatOption.entries.size))
    e.putInt("iconShape", r.nextInt(3))
        .putInt("iconPlate", r.nextInt(3))
        .putInt("iconTint", r.nextInt(3))
    e.putInt("dockN", 4 + r.nextInt(3))
        .putInt("dockS", 8 + r.nextInt(28))
        .putInt("dockRows", 1 + r.nextInt(2))
        .putInt("dockMode", r.nextInt(2))
    val facesShuffled = CardFace.entries.shuffled(r)
    e.putInt(faceKey(0, 0), facesShuffled[0].id)
        .putInt(faceKey(0, 1), facesShuffled[1].id)
        .putInt(faceKey(1, 0), facesShuffled[2].id)
        .putInt(faceKey(1, 1), facesShuffled[3].id)
    e.apply()
    themeChanged()
    applyClock()
    renderDock()
    applyFaces()
    Toast.makeText(this, "Surprise!", Toast.LENGTH_SHORT).show()
    setup?.jumpToEnd()
}

internal fun MainActivity.setupSlides(): List<SetupFlow.Slide> {
    fun rul(title: String, key: String, def: Int, after: () -> Unit) = RulerView(this).apply {
        this.title = title
        value = prefs.getInt(key, def)
        onChange = { v -> prefs.edit().putInt(key, v).apply(); after() }
    }
    fun onoff(t: String, key: String, def: Boolean, after: (Boolean) -> Unit): View = column(
        label(t),
        chips(listOf("On", "Off"), { if (prefs.getBoolean(key, def)) 0 else 1 }) { prefs.edit().putBoolean(key, it == 0).apply(); after(it == 0) }
    )
    val list = ArrayList<SetupFlow.Slide>()
    list += SetupFlow.Slide("WELCOME", "Let's build\nyour home.", "About a minute. Every choice here can be changed later from the menu.", 6f, 0) {
        column(
            pillBtn("Surprise me") { surpriseMe() },
            pillBtn("Restore a backup instead") { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 11) }
        )
    }
    list += SetupFlow.Slide("CLOCK  1 / 5", "Pick your\nclock.", "Three layouts. Tap to try one, the preview changes live.", 14f, 1, visualH = 0.34f) {
        column(label("Style"), chips(listOf("Stacked", "Inline", "Joined"), { prefs.getInt("style", 0) }) { setInt("style", it) { applyClock() } })
    }
    list += SetupFlow.Slide("CLOCK  2 / 5", "Choose a\nfont.", "Ten of them, bundled with the app.", 14f, 1, visualH = 0.34f) {
        column(label("Font"), chips(ClockFont.entries.map { it.title }, { prefs.getInt("face", 0) }) { setInt("face", it) { applyClock() } })
    }
    list += SetupFlow.Slide("CLOCK  3 / 5", "Make it\nbig.", "Bigger than the screen is on purpose. Slide to size and place it.", 16f, 1, compact = true, visualH = 0.22f) {
        column(rul("Size", "sizeP", 33) { applyClock() }, rul("Left / right", "pxP", 50) { applyClock() }, rul("Up / down", "pyP", 32) { applyClock() })
    }
    list += SetupFlow.Slide("CLOCK  4 / 5", "Time and\ndate.", "12 or 24 hour, and how the date reads.", 14f, 1, visualH = 0.30f) {
        column(
            label("Hour format"),
            chips(listOf("12 hour", "24 hour"), { if (h24()) 1 else 0 }) { prefs.edit().putBoolean("h24", it == 1).apply(); applyClock() },
            label("Date"),
            chips(DateFormatOption.entries.map { it.preview }, { prefs.getInt("date", 0) }) { setInt("date", it) { applyClock() } }
        )
    }
    list += SetupFlow.Slide("CLOCK  5 / 5", "Touch\nthe clock.", "Tap the time for Clock and the date for Calendar. Extras, all optional:", 16f, 1, compact = true, visualH = 0.22f) {
        column(
            onoff("Drag the digits to set an alarm", "alarmDrag", false) { applyClock() },
            onoff("Two fingers buzz the time", "buzzTime", false) { applyClock() },
            onoff("Double-tap empty space to lock", "dtLock", false) { on ->
                if (on && LockService.instance == null) {
                    Toast.makeText(this, "Turn on \"Lite Home lock\" in Accessibility", Toast.LENGTH_LONG).show()
                    try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (_: Exception) {}
                }
            }
        )
    }
    list += SetupFlow.Slide("ICONS", "Shape your\nicons.", "Shape, plate and the colour of the logo. Your dock updates behind this screen.", 15f, 2, compact = true) {
        column(
            label("Shape"),
            chips(listOf("Circle", "Squircle", "Rounded"), { prefs.getInt("iconShape", 1) }) { setInt("iconShape", it) { themeChanged() } },
            label("Plate"),
            chips(listOf("Black", "Graphite", "Midnight"), { prefs.getInt("iconPlate", 0) }) { setInt("iconPlate", it) { themeChanged() } },
            label("Logo color"),
            chips(listOf("White", "Cream", "Grey"), { prefs.getInt("iconTint", 0) }) { setInt("iconTint", it) { themeChanged() } }
        )
    }
    list += SetupFlow.Slide("DOCK", "Your\ndock.", "Size, rows, and which apps live there. Up to eighteen.", 16f, 3, compact = true) {
        fun section(t: String) = TextView(this).apply {
            text = t.uppercase()
            textSize = 11f
            letterSpacing = 0.2f
            setTextColor(Color.argb(120, 255, 255, 255))
            setPadding(dp(2), dp(22), 0, dp(2))
        }
        val slotsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun rebuildSlots() {
            slotsBox.removeAllViews()
            val n = dockN()
            val rows = dockRows()
            for (r in 0 until rows) {
                if (rows > 1) {
                    slotsBox.addView(TextView(this).apply {
                        text = "Row ${r + 1}"
                        textSize = 12f
                        setTextColor(Color.argb(140, 255, 255, 255))
                        setPadding(dp(2), dp(10), 0, dp(4))
                    })
                }
                val line = LinearLayout(this)
                for (i in 0 until n) {
                    val idx = r * 6 + i
                    val pk = prefs.getString("dock$idx", null)
                    val ok = pk != null && icon(pk) != null
                    val cellBox = FrameLayout(this).apply { setOnClickListener { tick(); pickDock(idx) } }
                    val sz = minOf(dp(58), (resources.displayMetrics.widthPixels - dp(52)) / n - dp(6))
                    if (ok) {
                        cellBox.addView(ImageView(this).apply { setImageBitmap(IconFactory.get(self, pk!!)) }, FrameLayout.LayoutParams(sz, sz, Gravity.CENTER))
                    } else {
                        cellBox.addView(TextView(this).apply {
                            text = "+"
                            textSize = 22f
                            gravity = Gravity.CENTER
                            setTextColor(Color.argb(190, 255, 255, 255))
                            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(34, 255, 255, 255)); setStroke(dp(1), Color.argb(70, 255, 255, 255)) }
                        }, FrameLayout.LayoutParams(sz, sz, Gravity.CENTER))
                    }
                    line.addView(cellBox, LinearLayout.LayoutParams(0, dp(68), 1f))
                }
                slotsBox.addView(line)
            }
        }
        dockChanged = { rebuildSlots() }
        rebuildSlots()
        column(
            section("Size"),
            rul("Icon size", "dockS", 20) {}.also { r ->
                r.value = Math.round(prefs.getInt("dockS", 20) * 99f / 40f) + 1
                r.onChange = { v -> prefs.edit().putInt("dockS", Math.round((v - 1) * 40f / 99f)).apply(); renderDock(); setup?.refresh() }
            },
            section("Layout"),
            label("Icons per row"),
            chips(listOf("3", "4", "5", "6"), { dockN() - 3 }) { setInt("dockN", it + 3) { renderDock(); setup?.refresh() } },
            label("Rows"),
            chips(listOf("1", "2", "3"), { dockRows() - 1 }) { setInt("dockRows", it + 1) { renderDock(); setup?.refresh() } },
            label("Extra rows are"),
            chips(listOf("Stacked", "Swipable"), { prefs.getInt("dockMode", 0) }) { setInt("dockMode", it) { renderDock() } },
            section("Apps"),
            TextView(this).apply {
                text = "Tap a slot to choose its app."
                textSize = 12.5f
                setTextColor(Color.argb(150, 255, 255, 255))
                setPadding(dp(2), dp(2), 0, dp(6))
            },
            slotsBox
        )
    }
    list += SetupFlow.Slide("HOME", "The home\nscreen.", "Your wallpaper, the search bar and the letter strip.", 15f, 9, compact = true) {
        column(
            pillBtn("Choose a wallpaper") { chooseWallpaper() },
            label("Search bar"),
            chips(listOf("Show", "Hide"), { if (prefs.getBoolean("search", true)) 0 else 1 }) {
                prefs.edit().putBoolean("search", it == 0).apply()
                searchBar.visibility = if (it == 0) View.VISIBLE else View.GONE
            },
            onoff("Letter shadows", "stripShadow", true) { strip.shadows = it }
        )
    }
    list += SetupFlow.Slide("CARDS", "Cards that\nflip.", "Swipe a card to flip it. Choose what goes on every side, each card only once.", 16f, 4, compact = true) {
        column(
            facesColumn(null) {},
            onoff("Return ripple when you come back home", "retAnim", true) {},
            pillBtn("Choose music apps") { chooseMusicApps() }
        )
    }
    list += SetupFlow.Slide("DRAWER", "A to Z,\nfast.", "Slide along the letters on the right. Set how it bends and how it ticks.", 16f, 5, compact = true, visualH = 0.21f) {
        column(
            rul("Bend strength", "bendP", 35) { applyFeel(); setup?.refresh() },
            rul("Resistance", "resistP", 5) { applyFeel(); setup?.refresh() },
            onoff("Tick on each letter", "stripHaptic", true) { strip.haptics = it },
            onoff("Open the app when only one matches", "autoOne", false) {},
            pillBtn("Hide some apps") { hiddenAppsPicker() }
        )
    }
    list += SetupFlow.Slide("PERMISSIONS", "A few\nswitches.", "Each one is optional and opens Android's own settings.", 16f, 7, compact = true, dynamic = true) {
        val frame = FrameLayout(this)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(50), 0, 0) }
        fun permPill(text: String, granted: () -> Boolean, action: () -> Unit) = pillBtn(text) { permPending = granted; action() }
        if (!isDefaultHome()) col.addView(permPill("Set as default launcher", { isDefaultHome() }) { setDefault() })
        if (!hasNearby()) col.addView(permPill("Allow nearby devices (Bluetooth card)", { hasNearby() }) { askPermissions() })
        if (!hasMusicAccess()) col.addView(permPill("Allow music access", { hasMusicAccess() }) { try { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (_: Exception) {} })
        if (!hasDndAccess()) col.addView(permPill("Allow Do Not Disturb access", { hasDndAccess() }) { try { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) } catch (_: Exception) {} })
        if (!ignoresBattery()) col.addView(permPill("Keep running in the background", { ignoresBattery() }) { askBattery() })
        if (col.childCount == 0) {
            col.addView(TextView(this).apply {
                text = "Everything is allowed. Nice."
                textSize = 16f
                setTextColor(Color.argb(190, 255, 255, 255))
                setPadding(0, dp(18), 0, 0)
            })
        }
        frame.addView(col, FrameLayout.LayoutParams(-1, -2))
        if (restrictedHint) {
            frame.addView(View(this).apply {
                rotation = 45f
                background = GradientDrawable().apply { setColor(Color.WHITE) }
            }, FrameLayout.LayoutParams(dp(14), dp(14), Gravity.TOP or Gravity.END).apply { topMargin = dp(46); marginEnd = dp(15) })
            frame.addView(TextView(this).apply {
                text = "A switch won't turn on? Tap the gear, then the three dots, then Allow restricted settings."
                textSize = 13f
                setTextColor(Color.BLACK)
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = GradientDrawable().apply { cornerRadius = dpf(16f); setColor(Color.WHITE) }
                setOnClickListener { restrictedHint = false; setup?.reloadControls() }
            }, FrameLayout.LayoutParams(dp(236), -2, Gravity.TOP or Gravity.END).apply { topMargin = dp(52) })
        }
        frame.addView(FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(30, 255, 255, 255))
                setStroke(dp(1), Color.argb(90, 255, 255, 255))
            }
            addView(MenuGlyph(self, 12, Color.WHITE), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
            setOnClickListener {
                restrictedHint = false
                tick()
                try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (_: Exception) {}
            }
        }, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.TOP or Gravity.END))
        frame
    }
    list += SetupFlow.Slide("BACKUP", "Back it\nup.", "Updates keep your settings, but a backup costs ten seconds and saves a lot of tapping if something goes wrong. You can restore it from the menu any time.", 14f, 6, nextLabel = "Build my home") {
        column(pillBtn("Save a backup now") {
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE, "LiteHome-backup.zip"), 10)
        })
    }
    list += SetupFlow.Slide("ALL SET", "Building\nyour home", "", 4.4f, 8, finale = true)
    return list
}
