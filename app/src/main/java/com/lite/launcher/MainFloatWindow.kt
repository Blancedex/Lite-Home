package com.lite.launcher

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.AlarmClock
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar
import java.util.Locale

// The floating glass window and the clock settings window.
// Extension functions on MainActivity; state lives in MainActivity.kt.

// Set while a new floating window says what it hides.
private var floatCollect: MutableSet<View>? = null

internal fun MainActivity.fadeViews(vararg vs: View, out: Boolean) {
    val collect = floatCollect
    if (collect != null && out) {
        collect.addAll(vs)
        return
    }
    for (v in vs) {
        v.animate().cancel()
        if (!out) v.visibility = View.VISIBLE
        v.animate()
            .setStartDelay(0)
            .alpha(if (out) 0f else 1f)
            .setDuration(220)
            .withEndAction { if (out && floatOpen) v.visibility = View.INVISIBLE }
            .start()
    }
}

internal fun MainActivity.aboveDockMargin(): Int {
    val rl = IntArray(2)
    rootFl.getLocationInWindow(rl)
    var top = Int.MAX_VALUE
    for (slot in dockSlotViews) {
        val ic = slot.getChildAt(0) ?: continue
        val il = IntArray(2)
        ic.getLocationInWindow(il)
        top = minOf(top, il[1] - rl[1])
    }
    if (top == Int.MAX_VALUE) {
        val dl = IntArray(2)
        dock.getLocationInWindow(dl)
        top = dl[1] - rl[1]
    }
    return rootFl.height - top + dp(10)
}

internal fun MainActivity.updateFloatMargin() {
    val w = floatWin ?: return
    (w.layoutParams as FrameLayout.LayoutParams).bottomMargin = aboveDockMargin()
    w.requestLayout()
}

internal fun MainActivity.tick() {
    window.decorView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
}

internal fun MainActivity.restoreAll() {
    // Wait one turn: if another window opens right away, it decides what shows.
    rootFl.post {
        if (!floatOpen && !rearrange) fadeViews(homeLayer, bottomStack, panel, searchBar, strip, clockView, out = false)
    }
}

// Moves from whatever the last window hid to what this one hides, without flashing.
private fun MainActivity.hideForFloat(hide: Set<View>) {
    val home = listOf(homeLayer, bottomStack, panel, searchBar, clockView)
    if (home.none { it in hide }) {
        fadeViews(*hide.toTypedArray(), out = true)
        return
    }
    val homeGone = homeLayer.alpha < 0.05f
    for (v in home + strip) {
        val inHome = v !== homeLayer && v !== strip
        if (v in hide) {
            if (inHome && homeGone) {
                v.animate().cancel()
                v.alpha = 0f
                v.visibility = View.INVISIBLE
            } else {
                fadeViews(v, out = true)
            }
        } else if (!(inHome && homeLayer in hide) && v.visibility != View.GONE) {
            fadeViews(v, out = false)
        }
    }
}

internal fun MainActivity.healStripSoon() {
    val dv = window.decorView
    dv.removeCallbacks(healStripRun)
    dv.postDelayed(healStripRun, 700)
}

internal fun MainActivity.showFloat(
    tabs: List<Pair<String, View>>,
    contentH: Int,
    fadeOut: () -> Unit,
    fadeIn: () -> Unit,
    aboveDock: Boolean = false,
    doneLabel: String = "Done",
    onDone: (() -> Unit)? = null,
    ime: Boolean = false
) {
    if (floatOpen) return
    cancelRipple()
    setup?.floatOpened()
    floatOpen = true
    floatRestore = fadeIn
    floatIme = ime
    floatAbove = aboveDock
    tick()
    val views = tabs.map { (_, v) ->
        FadeScrollView(this).apply {
            autoFade = dpf(28f)
            isVerticalScrollBarEnabled = false
            isVerticalFadingEdgeEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFocusable = false
            defaultFocusHighlightEnabled = false
            addView(v)
        }
    }
    val content = FrameLayout(this).apply {
        views.forEach { addView(it, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) }
    }
    val innerW = resources.displayMetrics.widthPixels - dp(28) - dp(36)
    val need = tabs.maxOf { (_, v) ->
        v.measure(
            View.MeasureSpec.makeMeasureSpec(innerW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        v.measuredHeight
    }
    val fitH = minOf(dp(contentH), need + dp(6))
    val heads = tabs.map { (t, _) ->
        TextView(this).apply {
            text = t
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(8), dp(16), dp(8))
        }
    }
    fun select(i: Int) {
        heads.forEachIndexed { k, t ->
            if (tabs.size > 1) {
                t.background = GradientDrawable().apply {
                    cornerRadius = dpf(20f)
                    setColor(if (k == i) Color.WHITE else Color.argb(40, 255, 255, 255))
                }
                t.setTextColor(if (k == i) Color.BLACK else Color.WHITE)
            } else {
                t.setTextColor(Color.WHITE)
                t.typeface = Typeface.DEFAULT_BOLD
                t.textSize = 18f
                t.setPadding(dp(2), dp(8), dp(16), dp(8))
            }
        }
        views.forEachIndexed { k, v -> v.visibility = if (k == i) View.VISIBLE else View.GONE }
    }
    heads.forEachIndexed { k, t -> t.setOnClickListener { select(k) } }
    val done = TextView(this).apply {
        text = doneLabel
        textSize = 14f
        setTextColor(Color.WHITE)
        setPadding(dp(16), dp(8), dp(16), dp(8))
        setOnClickListener { onDone?.invoke(); closeFloat() }
    }
    val bar = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        heads.forEach { addView(it, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = dp(8) }) }
        addView(View(self), LinearLayout.LayoutParams(0, 1, 1f))
        addView(done)
    }
    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(16), dp(18), dp(14))
        background = GlassDrawable(dpf(28f), dpf(1f), true, 70, 20, true)
        defaultFocusHighlightEnabled = false
        isClickable = true
        addView(bar)
        addView(content, LinearLayout.LayoutParams(MATCH_PARENT, fitH).apply { topMargin = dp(10) })
        floatContent = content
        floatContentH = fitH
    }
    select(0)
    val bm = if (aboveDock) aboveDockMargin() else navB + dp(14)
    rootFl.addView(card, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM).apply {
        setMargins(dp(14), 0, dp(14), bm)
    })
    floatWin = card
    card.alpha = 0f
    card.animate().alpha(1f).setDuration(240).start()
    val hide = mutableSetOf<View>()
    floatCollect = hide
    fadeOut()
    floatCollect = null
    if (hide.isNotEmpty()) hideForFloat(hide)
}

internal fun MainActivity.closeFloat() {
    if (!floatOpen) return
    floatOpen = false
    setup?.floatClosed()
    val w = floatWin
    val hadIme = floatIme
    floatWin = null
    floatIme = false
    floatAbove = false
    floatContent = null
    if (hadIme) getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(rootFl.windowToken, 0)
    w?.animate()?.alpha(0f)?.setDuration(200)?.withEndAction { rootFl.removeView(w) }?.start()
    floatRestore?.invoke()
    floatRestore = null
    healStripSoon()
}

internal fun MainActivity.openClockWindow() {
    val rulers = HashMap<String, RulerView>()
    fun ruler(title: String, key: String, def: Int) = RulerView(this).apply {
        this.title = title
        value = prefs.getInt(key, def)
        onChange = { v -> prefs.edit().putInt(key, v).apply(); applyClock() }
        rulers[key] = this
    }
    val posTab = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(ruler("Size", "sizeP", 33))
        addView(ruler("Left / right", "pxP", 50))
        addView(ruler("Up / down", "pyP", 32))
        addView(TextView(self).apply {
            text = "Reset size and position"
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(dp(2), dp(8), 0, dp(2))
            setOnClickListener {
                prefs.edit().putInt("sizeP", 33).putInt("pxP", 50).putInt("pyP", 32).apply()
                applyClock()
                rulers["sizeP"]?.value = 33
                rulers["pxP"]?.value = 50
                rulers["pyP"]?.value = 32
            }
        })
    }
    val styleCol = column()
    styleCol.addView(label("Style"))
    styleCol.addView(chips(listOf("Stacked", "Inline", "Joined"), { prefs.getInt("style", 0) }) { setInt("style", it) { applyClock() } })
    styleCol.addView(label("Font"))
    styleCol.addView(chips(ClockFont.entries.map { it.title }, { prefs.getInt("face", 0) }) { setInt("face", it) { applyClock() } })
    styleCol.addView(label("Date"))
    styleCol.addView(chips(DateFormatOption.entries.map { it.preview }, { prefs.getInt("date", 0) }) { setInt("date", it) { applyClock() } })
    styleCol.addView(label("Hour format"))
    styleCol.addView(chips(listOf("12 hour", "24 hour"), { if (h24()) 1 else 0 }) { prefs.edit().putBoolean("h24", it == 1).apply(); applyClock() })

    fun note(t: String) = TextView(this).apply {
        text = t
        textSize = 12f
        setTextColor(Color.argb(150, 255, 255, 255))
        setPadding(dp(2), 0, dp(2), dp(6))
    }
    val touchCol = column()
    touchCol.addView(label("Drag the digits to set an alarm"))
    touchCol.addView(chips(listOf("On", "Off"), { if (prefs.getBoolean("alarmDrag", false)) 0 else 1 }) { prefs.edit().putBoolean("alarmDrag", it == 0).apply(); applyClock() })
    touchCol.addView(note("Drag the hours or the minutes up and down, let go to set it."))
    touchCol.addView(label("Two fingers on the clock buzz the time"))
    touchCol.addView(chips(listOf("On", "Off"), { if (prefs.getBoolean("buzzTime", false)) 0 else 1 }) { prefs.edit().putBoolean("buzzTime", it == 0).apply(); applyClock() })
    touchCol.addView(note("Each digit is that many short buzzes, a zero is one long buzz."))
    showFloat(listOf("Position" to posTab, "Style" to styleCol, "Touch" to touchCol), 372, { fadeViews(bottomStack, strip, out = true) }, { restoreAll() })
}

internal fun MainActivity.openBattery() {
    try {
        startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
    } catch (_: Exception) {
        try { startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) } catch (_: Exception) {}
    }
}

internal fun MainActivity.faceKey(card: Int, side: Int) = "face${if (card == 0) "A" else "B"}$side"

internal fun MainActivity.faceOf(card: Int, side: Int): CardFace = CardFace.fromId(prefs.getInt(faceKey(card, side), card * 2 + side))

internal fun MainActivity.applyFaces() {
    if (!faceViewsReady) return
    val aFront = faceViews.getValue(faceOf(0, 0))
    val aBack = faceViews.getValue(faceOf(0, 1))
    val bFront = faceViews.getValue(faceOf(1, 0))
    val bBack = faceViews.getValue(faceOf(1, 1))
    flipA.setFaces(aFront, aBack)
    flipB.setFaces(bFront, bBack)
    for (c in 0..1) {
        for (sd in 0..1) {
            faceViews.getValue(faceOf(c, sd)).hold { facesWindow(c) }
        }
    }
}

internal fun MainActivity.facesColumn(card: Int?, onChange: () -> Unit): LinearLayout {
    val col = column()
    fun render() {
        col.removeAllViews()
        val used = (0..1).flatMap { c -> (0..1).map { sd -> faceOf(c, sd) } }.toSet()
        val cards = if (card == null) listOf(0, 1) else listOf(card)
        for (c in cards) {
            for (sd in 0..1) {
                val currentFace = faceOf(c, sd)
                val availableFaces = CardFace.entries.filter { it == currentFace || it !in used }
                val prefix = if (card == null) (if (c == 0) "Left card, " else "Right card, ") else ""
                col.addView(label(prefix + (if (sd == 0) "front" else "back")))
                col.addView(chips(availableFaces.map { it.title }, { availableFaces.indexOf(currentFace).coerceAtLeast(0) }) { sel ->
                    prefs.edit().putInt(faceKey(c, sd), availableFaces[sel].id).apply()
                    applyFaces()
                    render()
                    onChange()
                })
            }
        }
    }
    render()
    return col
}

internal fun MainActivity.facesWindow(card: Int) {
    showFloat(
        listOf((if (card == 0) "Left card" else "Right card") to facesColumn(card) {}),
        380,
        { fadeViews(homeLayer, strip, out = true) },
        { restoreAll() }
    )
}

internal fun MainActivity.applyClockTo(v: DepthClockView, gestures: Boolean) {
    if (gestures) {
        v.alarmDrag = prefs.getBoolean("alarmDrag", false)
        v.buzzTime = prefs.getBoolean("buzzTime", false)
    }
    val dateOption = DateFormatOption.fromIndex(prefs.getInt("date", 0))
    val font = ClockFont.fromIndex(prefs.getInt("face", 0))
    v.config(
        prefs.getInt("style", 0),
        prefs.getInt("sizeP", 33) * 0.03f,
        h24(),
        dateOption.pattern,
        clockTypefaces.getValue(font),
        prefs.getInt("pxP", 50) / 100f,
        prefs.getInt("pyP", 32) / 100f
    )
}

internal fun MainActivity.applyClock() {
    applyClockTo(clockView, true)
    setup?.refresh()
}

internal fun MainActivity.setAlarm(h: Int, m: Int) {
    val label = if (h24()) {
        String.format(Locale.US, "%02d:%02d", h, m)
    } else {
        String.format(Locale.US, "%d:%02d %s", if (h % 12 == 0) 12 else h % 12, m, if (h < 12) "AM" else "PM")
    }
    val i = Intent(AlarmClock.ACTION_SET_ALARM)
        .putExtra(AlarmClock.EXTRA_HOUR, h)
        .putExtra(AlarmClock.EXTRA_MINUTES, m)
        .putExtra(AlarmClock.EXTRA_MESSAGE, "Lite Home")
        .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
    try {
        startActivity(i)
        Toast.makeText(this, "Alarm set for $label", Toast.LENGTH_SHORT).show()
    } catch (_: Exception) {
        Toast.makeText(this, "Couldn't set the alarm", Toast.LENGTH_SHORT).show()
    }
}

@Suppress("DEPRECATION")
internal fun MainActivity.buzzTime() {
    val v = getSystemService(Vibrator::class.java) ?: return
    val c = Calendar.getInstance()
    var hr = c.get(Calendar.HOUR_OF_DAY)
    if (!h24()) {
        hr %= 12
        if (hr == 0) hr = 12
    }
    val hs = hr.toString()
    val digits = (hs + String.format(Locale.US, "%02d", c.get(Calendar.MINUTE))).map { it - '0' }
    val t = ArrayList<Long>()
    t.add(0L)
    digits.forEachIndexed { i, dg ->
        if (i > 0) t[t.size - 1] = t[t.size - 1] + (if (i == hs.length) 900L else 520L)
        if (dg == 0) {
            t.add(450L)
            t.add(160L)
        } else {
            repeat(dg) {
                t.add(90L)
                t.add(160L)
            }
        }
    }
    v.vibrate(VibrationEffect.createWaveform(t.toLongArray(), -1))
}
