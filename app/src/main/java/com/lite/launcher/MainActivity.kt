package com.lite.launcher

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.app.NotificationManager
import android.app.role.RoleManager
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.Process
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.AlarmClock
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.text.format.DateFormat
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class MainActivity : Activity() {
    private data class AppEntry(val label: String, val pkg: String)

    private enum class DrawerMode {
        APP_LIST,
        FAVORITES,
        MENU
    }

    private enum class CardFace(val id: Int, val title: String) {
        BATTERY(0, "Battery"),
        FLASHLIGHT(1, "Flashlight"),
        BLUETOOTH(2, "Bluetooth"),
        DND(3, "Do Not Disturb"),
        WIFI(4, "Wi-Fi"),
        CALCULATOR(5, "Calculator"),
        BATTERY_SAVER(6, "Battery saver"),
        LOCATION(7, "Location");

        companion object {
            fun fromId(id: Int): CardFace = entries.getOrElse(id) { BATTERY }
        }
    }

    private enum class IconRenderMode(val id: Int, val label: String) {
        AUTO(0, "Auto"),
        LAYER(4, "Layer"),
        GRAYSCALE(5, "Grayscale"),
        STOCK_GLYPH(6, "Stock glyph"),
        ORIGINAL(1, "Original"),
        LETTER(2, "Letter"),
        OWN_IMAGE(3, "Own image");

        companion object {
            fun fromId(id: Int): IconRenderMode = entries.find { it.id == id } ?: AUTO
        }
    }

    private enum class DateFormatOption(val pattern: String, val preview: String) {
        SHORT_DAY("d MMM  EEE", "21 Nov  Sat"),
        FULL_DAY("EEEE, d MMMM", "Saturday, 21 November"),
        NUMERIC("dd/MM/yyyy", "21/11/2026"),
        OFF("", "Off");

        companion object {
            fun fromIndex(index: Int): DateFormatOption = entries.getOrElse(index) { SHORT_DAY }
        }
    }

    private enum class ClockFont(val title: String, val assetName: String?) {
        CONDENSED("Condensed", null),
        BEBAS("Bebas", "bebas"),
        ANTON("Anton", "anton"),
        HEAVY("Heavy", "heavy"),
        SERIF("Serif", "serif"),
        MONO("Mono", "mono"),
        BUNGEE("Bungee", "bungee"),
        ELEGANT("Elegant", "elegant"),
        WIDE("Wide", "wide"),
        BLOCK("Block", "block");

        companion object {
            fun fromIndex(index: Int): ClockFont = entries.getOrElse(index) { CONDENSED }
        }
    }

    private lateinit var clockView: DepthClockView
    private lateinit var battRing: BatteryRing
    private lateinit var battLabel: TextView
    private lateinit var battValue: TextView
    private lateinit var hpValue: TextView
    private lateinit var musicTitle: TextView
    private lateinit var musicArtist: TextView
    private lateinit var musicArt: ImageView
    private lateinit var playGlyph: GlyphView
    private lateinit var dock: LinearLayout
    private lateinit var panel: LinearLayout
    private lateinit var searchBar: LinearLayout
    private lateinit var bottomStack: LinearLayout
    private val prefs by lazy { getSharedPreferences("home", MODE_PRIVATE) }
    private val listenerName by lazy { ComponentName(this, MediaListener::class.java) }
    private var ctrl: MediaController? = null
    private var pendingPkg = ""
    private lateinit var btRing: BtRing
    private lateinit var btLabel: TextView
    private var btGlyphBmp: Bitmap? = null
    private var btPending: Boolean? = null
    private var btPendingUntil = 0L
    private var searchDirty = false
    private lateinit var rootFl: FrameLayout
    private var floatWin: View? = null
    private var floatOpen = false
    private var floatRestore: (() -> Unit)? = null
    private var floatIme = false
    private var floatAbove = false
    private var floatContent: View? = null
    private var floatContentH = 0
    private var heldRow: View? = null
    private var heldPkg = ""
    private var hpGlyphBmp: Bitmap? = null
    private lateinit var homeLayer: FrameLayout
    private var lastBatt: Intent? = null
    private var navB = 0
    private val rightGutterDp = 26 // Reserved margin on the right edge for the A–Z drawer strip
    private lateinit var strip: DrawerStrip
    private lateinit var scrim: View
    private lateinit var searchDim: View
    private lateinit var dragBlock: LinearLayout
    private var blockTop = 0
    private var savedScroll = 0
    private var contentMode = DrawerMode.APP_LIST
    private var listBuilt = false
    private var wasOpen = false
    private lateinit var drawerList: FrameLayout
    private lateinit var drawerScroll: ScrollView
    private lateinit var drawerCol: LinearLayout
    private lateinit var fab: FrameLayout
    private lateinit var searchPill: LinearLayout
    private lateinit var searchEdit: EditText
    private var drawerOpen = false
    private var searching = false
    private var imeSeen = false
    private var imeB = 0
    private var topB = 0
    private var curFx = 0f
    private var fxAnim: ValueAnimator? = null
    private var groups: Map<String, List<AppEntry>> = emptyMap()
    private var keys: List<String> = emptyList()
    private var drawerApps: List<AppEntry> = emptyList()
    private val heads = HashMap<String, View>()
    private lateinit var flashRing: BtRing
    private lateinit var flashValue: TextView
    private lateinit var dndRing: BtRing
    private lateinit var dndValue: TextView
    private var torchOn = false
    private var torchId: String? = null
    private var allApps: List<AppEntry> = emptyList()
    private var newApps: Set<String> = emptySet()
    private lateinit var eq: EqView
    private var rearrange = false
    private var donePill: View? = null
    private val wiggles = ArrayList<ObjectAnimator>()
    private var autoRun: Runnable? = null

    // System serif/mono aliases map to a single fallback typeface on ColorOS, so custom clock fonts are loaded from assets/fonts.
    private fun loadBundledFont(file: String): Typeface = try {
        Typeface.createFromAsset(assets, "fonts/$file.ttf")
    } catch (_: Exception) {
        Typeface.DEFAULT_BOLD
    }

    private val clockTypefaces: Map<ClockFont, Typeface> by lazy {
        ClockFont.entries.associateWith { font ->
            if (font.assetName == null) Typeface.create("sans-serif-condensed", Typeface.BOLD)
            else loadBundledFont(font.assetName)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun dpf(v: Float) = v * resources.displayMetrics.density
    private fun h24() = prefs.getBoolean("h24", DateFormat.is24HourFormat(this))

    // ---------- view helpers ----------
    private fun value() = TextView(this).apply {
        setTextColor(Color.WHITE)
        textSize = 20f
        typeface = Typeface.DEFAULT_BOLD
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun label(s: String) = TextView(this).apply {
        text = s
        textSize = 13f
        setTextColor(Color.argb(180, 255, 255, 255))
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun card(v: LinearLayout) = v.apply {
        setPadding(dp(16), dp(14), dp(16), dp(14))
        val th = IconTheme.load(prefs)
        background = GlassDrawable(dpf(22f), dpf(1.6f), false, th.rim, th.shine, false)
    }

    private fun column(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        views.forEach { addView(it) }
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun <T : View> T.pressable(): T {
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            }
            false
        }
        return this
    }

    @Suppress("DEPRECATION")
    private fun View.hold(action: () -> Unit) {
        setOnLongClickListener {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING)
            action()
            true
        }
    }

    // ---------- bottom sheets ----------
    private fun sheet(dim: Boolean, content: View, lift: Int = 0): Dialog {
        val d = Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar)
        content.background = GradientDrawable().apply {
            setColor(Color.rgb(24, 24, 28))
            val r = dp(24).toFloat()
            val b = if (lift > 0) r else 0f
            cornerRadii = floatArrayOf(r, r, r, r, b, b, b, b)
        }
        content.setPadding(dp(20), dp(18), dp(20), if (lift > 0) dp(18) else dp(28))
        d.setContentView(content)
        d.window?.apply {
            setLayout(MATCH_PARENT, WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setWindowAnimations(R.style.SheetAnim)
            if (!dim) clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            val lp = attributes
            lp.y = lift
            attributes = lp
        }
        d.show()
        return d
    }

    private fun lift() = if (::bottomStack.isInitialized && panel.height > 0) bottomStack.height - panel.height else 0

    private fun menuSheet(labels: List<String>, onPick: (Int) -> Unit) {
        var d: Dialog? = null
        val col = column()
        labels.forEachIndexed { i, t ->
            col.addView(TextView(this).apply {
                text = t
                textSize = 17f
                setTextColor(Color.WHITE)
                setPadding(dp(8), dp(16), dp(8), dp(16))
                setOnClickListener { d?.dismiss(); onPick(i) }
            })
        }
        d = sheet(true, col)
    }

    private fun chips(opts: List<String>, current: () -> Int, onPick: (Int) -> Unit): View {
        val rowL = LinearLayout(this)
        val views = ArrayList<TextView>()
        fun paint() = views.forEachIndexed { i, v ->
            val on = i == current()
            v.setTextColor(if (on) Color.BLACK else Color.WHITE)
            v.background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(if (on) Color.WHITE else Color.argb(40, 255, 255, 255))
            }
        }
        opts.forEachIndexed { i, o ->
            val v = TextView(this).apply {
                text = o
                textSize = 14f
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setOnClickListener { onPick(i); paint() }
            }
            views += v
            rowL.addView(v, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                marginEnd = dp(8)
                topMargin = dp(6)
                bottomMargin = dp(10)
            })
        }
        paint()
        return FadeHScroll(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            autoFade = dpf(26f)
            addView(rowL)
        }
    }

    private fun slider(name: String, key: String, def: Int, max: Int, after: () -> Unit): View {
        val sb = SeekBar(this).apply {
            this.max = max
            progress = prefs.getInt(key, def)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                    prefs.edit().putInt(key, p).apply()
                    after()
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        return column(label(name), sb)
    }

    private fun setInt(key: String, v: Int, after: () -> Unit) {
        prefs.edit().putInt(key, v).apply()
        after()
    }

    // ---------- floating glass window ----------
    private fun fadeViews(vararg vs: View, out: Boolean) {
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

    private fun aboveDockMargin(): Int {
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

    private fun updateFloatMargin() {
        val w = floatWin ?: return
        (w.layoutParams as FrameLayout.LayoutParams).bottomMargin = aboveDockMargin()
        w.requestLayout()
    }

    private fun tick() {
        window.decorView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun restoreAll() {
        fadeViews(homeLayer, bottomStack, panel, searchBar, strip, clockView, out = false)
    }

    private fun showFloat(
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
            addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 1, 1f))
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
        fadeOut()
    }

    private fun closeFloat() {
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
    }

    private fun openClockWindow() {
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
            addView(TextView(this@MainActivity).apply {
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

    private lateinit var flipA: FlipCard
    private lateinit var flipB: FlipCard
    private lateinit var faceViews: Map<CardFace, View>
    private lateinit var wifiRing: BtRing
    private lateinit var wifiValue: TextView
    private lateinit var calcRing: BtRing
    private lateinit var calcValue: TextView
    private lateinit var saverRing: BtRing
    private lateinit var saverValue: TextView
    private lateinit var locRing: BtRing
    private lateinit var locValue: TextView

    private fun smallFace(lab: String, value: TextView, ring: BtRing, tap: () -> Unit): View {
        val rowL = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(value, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(ring, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(4) })
        }
        return card(LinearLayout(this).apply {
            addView(FrameLayout(this@MainActivity).apply {
                addView(label(lab).apply { textSize = 12f }, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
                addView(rowL, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
            }, LinearLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }).apply {
            setPadding(dp(14), dp(10), dp(8), dp(10))
            pressable().setOnClickListener { tap() }
        }
    }

    private fun openBattery() {
        try {
            startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
        } catch (_: Exception) {
            try { startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) } catch (_: Exception) {}
        }
    }

    private fun faceKey(card: Int, side: Int) = "face${if (card == 0) "A" else "B"}$side"
    private fun faceOf(card: Int, side: Int): CardFace = CardFace.fromId(prefs.getInt(faceKey(card, side), card * 2 + side))

    private fun applyFaces() {
        if (!::faceViews.isInitialized) return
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

    private fun facesColumn(card: Int?, onChange: () -> Unit): LinearLayout {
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

    private fun facesWindow(card: Int) {
        showFloat(
            listOf((if (card == 0) "Left card" else "Right card") to facesColumn(card) {}),
            380,
            { fadeViews(homeLayer, strip, out = true) },
            { restoreAll() }
        )
    }

    private fun showWifi() {
        if (!::wifiRing.isInitialized) return
        val on = try {
            (applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager).isWifiEnabled
        } catch (_: Exception) {
            false
        }
        wifiValue.text = if (on) "On" else "Off"
        wifiRing.setOn(on, on != wifiRing.isOn)
    }

    private fun showSaver() {
        if (!::saverRing.isInitialized) return
        val on = getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        saverValue.text = if (on) "On" else "Off"
        saverRing.setOn(on, on != saverRing.isOn)
    }

    private fun showLoc() {
        if (!::locRing.isInitialized) return
        val on = try {
            getSystemService(android.location.LocationManager::class.java)?.isLocationEnabled == true
        } catch (_: Exception) {
            false
        }
        locValue.text = if (on) "On" else "Off"
        locRing.setOn(on, on != locRing.isOn)
    }

    private val faceRx = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            showWifi()
            showSaver()
            showLoc()
        }
    }

    private fun applyClockTo(v: DepthClockView, gestures: Boolean) {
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

    private fun applyClock() {
        applyClockTo(clockView, true)
        setup?.refresh()
    }

    private fun setAlarm(h: Int, m: Int) {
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
    private fun buzzTime() {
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

    // ---------- hold empty space (plain text) ----------
    @Suppress("DEPRECATION")
    private fun homeMenu() {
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
            Triple(13, if (prefs.getBoolean("retAnim", true)) "Return animation: on" else "Return animation: off") { returnAnimWindow() },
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
                addView(MenuGlyph(this@MainActivity, kind, tint), LinearLayout.LayoutParams(dp(26), dp(26)).apply { marginEnd = dp(16) })
                addView(TextView(this@MainActivity).apply { text = t; textSize = 17f; setTextColor(Color.WHITE) })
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
                    this@MainActivity,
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
    private fun chooseWallpaper() = startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 8)

    private fun applyFeel() {
        strip.bendGain = 0.4f + prefs.getInt("bendP", 35) * 0.032f
        strip.resist = (prefs.getInt("resistP", 5) - 1) / 99f
    }

    private fun drawerFeel() {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(RulerView(this@MainActivity).apply {
                title = "Bend strength"
                value = prefs.getInt("bendP", 35)
                onChange = { v -> prefs.edit().putInt("bendP", v).apply(); applyFeel() }
            })
            addView(RulerView(this@MainActivity).apply {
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

    private fun openHomeSettings() {
        try {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (_: Exception) {
            try { startActivity(Intent(Settings.ACTION_SETTINGS)) } catch (_: Exception) {}
        }
    }

    private fun iconStyle() {
        val col = column()
        col.addView(label("Shape"))
        col.addView(chips(listOf("Circle", "Squircle", "Rounded"), { prefs.getInt("iconShape", 1) }) { setInt("iconShape", it) { themeChanged() } })
        col.addView(label("Plate"))
        col.addView(chips(listOf("Black", "Graphite", "Midnight"), { prefs.getInt("iconPlate", 0) }) { setInt("iconPlate", it) { themeChanged() } })
        col.addView(label("Logo color"))
        col.addView(chips(listOf("White", "Cream", "Grey"), { prefs.getInt("iconTint", 0) }) { setInt("iconTint", it) { themeChanged() } })
        showFloat(listOf("Icon style" to col), 270, { fadeViews(panel, searchBar, strip, clockView, out = true) }, { restoreAll() }, aboveDock = true)
    }

    private fun themeChanged() {
        renderDock()
        setup?.refresh()
        IconFactory.prewarm(this) { refreshDrawerList(); IconFactory.warm(this) }
    }

    private fun dockSettings() {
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

    // ---------- apps + full-screen picker ----------
    private var appsLoadedAt = 0L
    private var scanning = false
    private var profileReport = ""
    private var appsDirty = true
    private var lastScanMs = 0L
    private var lastStartMs = 0L
    private var lastFrameMs = 0L
    private var started = false
    private var lateRegistered = false
    private var lastKeys: List<String> = emptyList()
    private val origLabels = java.util.concurrent.ConcurrentHashMap<String, String>()

    // Queries standard launcher intents, LauncherApps (including secondary/cloned user profiles), and installed packages
    // so apps hidden from standard launcher queries by OEM Settings remain accessible.
    private fun apps(): List<AppEntry> {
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

    private fun scheduleScan(force: Boolean = false) {
        if (scanning) return
        val stale = System.currentTimeMillis() - appsLoadedAt > 10 * 60 * 1000L
        if (!force && !appsDirty && !stale && allApps.isNotEmpty()) return
        scanning = true
        Thread {
            val t0 = android.os.SystemClock.elapsedRealtime()
            val list = try { apps() } catch (_: Exception) { null }
            val ms = android.os.SystemClock.elapsedRealtime() - t0
            runOnUiThread {
                scanning = false
                if (list != null) {
                    lastScanMs = ms
                    appsLoadedAt = System.currentTimeMillis()
                    appsDirty = false
                    if (list.map { it.pkg to it.label } != allApps.map { it.pkg to it.label }) {
                        allApps = list
                        loadDrawerData()
                    }
                }
            }
        }.start()
    }

    private fun hiddenSet(): Set<String> = prefs.getStringSet("hidden", emptySet()) ?: emptySet()
    private fun labelOf(pkg: String): String = allApps.firstOrNull { it.pkg == pkg }?.label
        ?: try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg.substringBefore('@'), 0)).toString() } catch (_: Exception) { pkg }

    private fun launch(key: String) {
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

    private fun markSeen(pkg: String) {
        if (pkg !in newApps) return
        val st = HashSet(prefs.getStringSet("seen", emptySet()) ?: emptySet())
        st.add(pkg)
        prefs.edit().putStringSet("seen", st).apply()
        newApps = newApps - pkg
    }

    private fun openClockApp() = tryStart(Intent(AlarmClock.ACTION_SHOW_ALARMS))
    private fun openCalendarApp() = tryStart(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR))
    private fun icon(pkg: String): Drawable? = try { packageManager.getApplicationIcon(pkg.substringBefore('@')) } catch (_: Exception) { null }

    private fun appPicker(title: String, hint: String?, multi: Boolean, chosen: Set<String>, done: (Set<String>) -> Unit) {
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
                            val ring = FrameLayout(this@MainActivity)
                            ring.addView(ImageView(this@MainActivity).apply { setImageBitmap(IconFactory.get(this@MainActivity, a.pkg)) }, FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER))
                            val badge = TextView(this@MainActivity).apply {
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
                            addView(TextView(this@MainActivity).apply {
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

    // ---------- hold an app in the drawer ----------
    private fun uninstall(key: String) {
        val pkg = key.substringBefore('@')
        val sys = try { (packageManager.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_SYSTEM) != 0 } catch (_: Exception) { false }
        if (sys) {
            Toast.makeText(this, "System apps can't be uninstalled", Toast.LENGTH_SHORT).show()
            return
        }
        try { startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))) } catch (_: Exception) {}
    }

    private fun appOptions(pkg: String): LinearLayout {
        fun item(text: String, action: () -> Unit) = TextView(this).apply {
            this.text = text
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { closeFloat(); action() }
        }
        val col = column()
        col.addView(item("App info") {
            try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${pkg.substringBefore('@')}"))) } catch (_: Exception) {}
        })
        col.addView(item("Uninstall") { uninstall(pkg) })
        col.addView(item("Rename") { renameApp(pkg) })
        col.addView(item(if (pkg in hiddenSet()) "Show in drawer" else "Hide from drawer") { setHidden(pkg, pkg !in hiddenSet()) })
        col.addView(label("Icon"))
        if (IconFactory.needsReview(this, pkg)) col.addView(label("Auto couldn't make a clean logo for this app."))
        val modes = IconRenderMode.entries
        val currentMode = IconRenderMode.fromId(prefs.getInt("im_$pkg", IconRenderMode.AUTO.id))
        col.addView(chips(modes.map { it.label }, { modes.indexOf(currentMode).coerceAtLeast(0) }) { i ->
            val mode = modes[i]
            if (mode == IconRenderMode.OWN_IMAGE && !File(filesDir, "icon_$pkg.png").exists()) {
                closeFloat()
                pickImage(pkg)
            } else {
                setMode(pkg, mode.id)
            }
        })
        col.addView(label("Logo size"))
        val sizes = listOf(80, 90, 100, 110, 120)
        col.addView(chips(sizes.map { "$it%" }, { sizes.indexOf(prefs.getInt("ils_$pkg", 100)).let { if (it < 0) 2 else it } }) { i ->
            setInt("ils_$pkg", sizes[i]) { iconChanged() }
        })
        col.addView(item("Pick new image") { pickImage(pkg) })
        return col
    }

    private fun appMenu(a: AppEntry, row: View) {
        val pkg = a.pkg
        val col = appOptions(pkg)
        heldRow = row
        heldPkg = pkg
        val loc = IntArray(2)
        row.getLocationOnScreen(loc)
        val dy = resources.displayMetrics.heightPixels * 0.22f - loc[1]
        showFloat(listOf(a.label to col), 400, {
            hideFab()
            fadeViews(strip, out = true)
            for (i in 0 until drawerCol.childCount) {
                val c = drawerCol.getChildAt(i)
                if (c !== row) c.animate().alpha(0f).setDuration(220).start()
            }
            row.animate().translationY(dy).setDuration(300).setInterpolator(DecelerateInterpolator(1.6f)).start()
        }, {
            heldRow = null
            row.animate().translationY(0f).setDuration(260).setInterpolator(DecelerateInterpolator(1.4f)).start()
            fadeViews(strip, out = false)
            for (i in 0 until drawerCol.childCount) drawerCol.getChildAt(i).animate().alpha(1f).setDuration(220).start()
            if (drawerOpen) showFab()
        })
    }

    private fun dockAppMenu(slot: Int, pkg: String) {
        val col = appOptions(pkg)
        col.addView(TextView(this).apply {
            text = "Change app"
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { closeFloat(); pickDock(slot) }
        }, 0)
        val label = labelOf(pkg)
        showFloat(listOf(label to col), 400, { fadeViews(panel, searchBar, strip, clockView, out = true) }, { restoreAll() }, aboveDock = true)
    }

    private fun setHidden(pkg: String, hide: Boolean) {
        val st = HashSet(hiddenSet())
        if (hide) st.add(pkg) else st.remove(pkg)
        prefs.edit().putStringSet("hidden", st).apply()
        loadDrawerData()
        Toast.makeText(this, if (hide) "Hidden. Bring it back from Hidden apps in the home menu" else "Back in the drawer", Toast.LENGTH_LONG).show()
    }

    private fun hiddenAppsPicker() = appPicker("Hidden apps", "Ticked apps stay out of the drawer and search", true, hiddenSet().toSet()) {
        prefs.edit().putStringSet("hidden", HashSet(it)).apply()
        loadDrawerData()
    }

    private fun renameApp(pkg: String) {
        val edit = EditText(this).apply {
            hint = "App name"
            setHintTextColor(Color.argb(140, 255, 255, 255))
            setTextColor(Color.WHITE)
            textSize = 17f
            setSingleLine()
            background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(Color.argb(40, 255, 255, 255)) }
            setPadding(dp(18), dp(12), dp(18), dp(12))
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setText(labelOf(pkg))
            setSelection(text.length)
        }
        fun save() {
            val t = edit.text.toString().trim()
            val e = prefs.edit()
            if (t.isEmpty()) e.remove("ren_$pkg") else e.putString("ren_$pkg", t)
            e.apply()
            loadDrawerData()
        }
        val col = column(label("Name shown in the drawer and search"), edit)
        col.addView(TextView(this).apply {
            text = "Reset to the original name"
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(0, dp(12), 0, dp(4))
            setOnClickListener { prefs.edit().remove("ren_$pkg").apply(); closeFloat(); loadDrawerData() }
        })
        edit.setOnEditorActionListener { _, _, _ -> save(); closeFloat(); true }
        showFloat(listOf("Rename" to col), 170, {
            fadeViews(homeLayer, strip, out = true)
            if (drawerOpen) { drawerList.animate().alpha(0f).setDuration(220).start(); hideFab() }
        }, {
            restoreAll()
            if (drawerOpen) { drawerList.animate().alpha(1f).setDuration(220).start(); showFab() }
        }, doneLabel = "Save", onDone = { save() }, ime = true)
        edit.requestFocus()
        edit.postDelayed({ getSystemService(InputMethodManager::class.java).showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT) }, 260)
    }

    private fun hideHome(hide: Boolean) {
        val vs = listOfNotNull(panel, if (prefs.getBoolean("search", true)) searchBar else null, strip, clockView).toTypedArray()
        fadeViews(*vs, out = hide)
        if (hide) window.decorView.postDelayed({ if (rearrange) vs.forEach { it.visibility = View.INVISIBLE } }, 260)
    }

    // ---------- rearrange dock (wiggle mode) ----------
    private fun startRearrange() {
        if (rearrange) return
        cancelRipple()
        rearrange = true
        renderDock()
        hideHome(true)
        val pill = TextView(this).apply {
            text = "Done"
            textSize = 15f
            setTextColor(Color.BLACK)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(10), dp(28), dp(10))
            background = GradientDrawable().apply { cornerRadius = dpf(24f); setColor(Color.WHITE) }
            setOnClickListener { tick(); endRearrange() }
        }
        pill.alpha = 0f
        donePill = pill
        dock.post {
            if (!rearrange || donePill !== pill) return@post
            val dl = IntArray(2)
            dock.getLocationInWindow(dl)
            val rl = IntArray(2)
            rootFl.getLocationInWindow(rl)
            var top = dl[1] - rl[1]
            for (i in 0 until dock.childCount) {
                val ic = (dock.getChildAt(i) as? FrameLayout)?.getChildAt(0) ?: continue
                val il = IntArray(2)
                ic.getLocationInWindow(il)
                top = minOf(top, il[1] - rl[1])
            }
            rootFl.addView(pill, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = rootFl.height - top + dp(10)
            })
            pill.animate().alpha(1f).setDuration(200).start()
        }
    }

    private fun endRearrange() {
        if (!rearrange) return
        rearrange = false
        donePill?.let { pl -> if (pl.parent != null) pl.animate().alpha(0f).setDuration(150).withEndAction { rootFl.removeView(pl) }.start() }
        donePill = null
        hideHome(false)
        renderDock()
    }

    private val dockSlotViews = ArrayList<FrameLayout>()
    private var dockPager: DockPager? = null
    private var dockChanged: (() -> Unit)? = null
    private fun dockRows() = prefs.getInt("dockRows", 1).coerceIn(1, 3)
    private fun dockN() = prefs.getInt("dockN", 4).coerceIn(3, 6)

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun dragSlot(rowView: LinearLayout, base: Int, i: Int, n: Int): View.OnTouchListener {
        var startX = 0f
        var to = i
        return View.OnTouchListener { v, e ->
            val sw = rowView.width.toFloat() / n
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = e.rawX
                    to = i
                    v.parent.requestDisallowInterceptTouchEvent(true)
                    v.animate().scaleX(1.12f).scaleY(1.12f).setDuration(120).start()
                    v.translationZ = dp(8).toFloat()
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - startX).coerceIn(-i * sw, (n - 1 - i) * sw)
                    v.translationX = dx
                    to = ((i * sw + sw / 2 + dx) / sw).toInt().coerceIn(0, n - 1)
                    for (j in 0 until n) if (j != i) {
                        val tx = when {
                            i < to && j in (i + 1)..to -> -sw
                            i > to && j in to until i -> sw
                            else -> 0f
                        }
                        rowView.getChildAt(j).animate().translationX(tx).setDuration(160).start()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (e.actionMasked == MotionEvent.ACTION_CANCEL) to = i
                    v.animate().translationX((to - i) * sw).scaleX(1f).scaleY(1f).setDuration(160).withEndAction {
                        v.translationZ = 0f
                        if (to != i) {
                            val list = (0 until n).map { prefs.getString("dock${base + it}", null) }.toMutableList()
                            val x = list.removeAt(i)
                            list.add(to, x)
                            val ed = prefs.edit()
                            list.forEachIndexed { k, pk -> if (pk == null) ed.remove("dock${base + k}") else ed.putString("dock${base + k}", pk) }
                            ed.apply()
                            renderDock()
                        } else {
                            for (j in 0 until n) rowView.getChildAt(j)?.animate()?.translationX(0f)?.setDuration(120)?.start()
                        }
                    }.start()
                    if (to != i) tick()
                }
            }
            true
        }
    }

    private fun renderDock() {
        wiggles.forEach { it.cancel() }
        wiggles.clear()
        dockSlotViews.clear()
        dock.removeAllViews()
        dock.clipChildren = false
        dock.orientation = LinearLayout.VERTICAL
        val n = dockN()
        val rows = dockRows()
        val swipe = prefs.getInt("dockMode", 0) == 1 && rows > 1
        val wDp = resources.displayMetrics.widthPixels / resources.displayMetrics.density
        val px = dp(minOf(40 + prefs.getInt("dockS", 20), ((wDp - 24) / n).toInt() - 4))
        fun buildRow(r: Int): LinearLayout {
            val row = LinearLayout(this)
            row.clipChildren = false
            for (i in 0 until n) {
                val slotIdx = r * 6 + i
                val pkg = prefs.getString("dock$slotIdx", null)
                val ok = pkg != null && icon(pkg) != null
                val slot = FrameLayout(this)
                val v: View = if (ok) {
                    ImageView(this).apply { setImageBitmap(IconFactory.get(this@MainActivity, pkg!!)) }
                } else {
                    TextView(this).apply {
                        text = "+"
                        textSize = 26f
                        gravity = Gravity.CENTER
                        setTextColor(Color.argb(170, 255, 255, 255))
                        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(45, 255, 255, 255)) }
                    }
                }
                slot.addView(v, FrameLayout.LayoutParams(px, px, Gravity.CENTER))
                slot.tag = pkg
                dockSlotViews += slot
                if (rearrange) {
                    slot.setOnTouchListener(dragSlot(row, r * 6, i, n))
                    wiggles += ObjectAnimator.ofFloat(v, "rotation", -2.4f, 2.4f).apply {
                        duration = 120L + (i % 3) * 16L
                        repeatMode = ValueAnimator.REVERSE
                        repeatCount = ValueAnimator.INFINITE
                        interpolator = LinearInterpolator()
                        startDelay = i * 23L
                        start()
                    }
                } else {
                    slot.pressable().setOnClickListener { if (ok) launch(pkg!!) else pickDock(slotIdx) }
                    slot.hold { if (ok) dockAppMenu(slotIdx, pkg!!) else pickDock(slotIdx) }
                }
                row.addView(slot, LinearLayout.LayoutParams(0, px + dp(12), 1f))
            }
            return row
        }
        if (swipe) {
            val pager = DockPager(this).apply { locked = rearrange; setCount(rows) }
            val pw = resources.displayMetrics.widthPixels
            for (r in 0 until rows) pager.pages.addView(buildRow(r), LinearLayout.LayoutParams(pw, WRAP_CONTENT))
            val dots = DockPager.Dots(this).apply { this.n = rows }
            pager.dots = dots
            dock.addView(pager, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            dock.addView(dots, LinearLayout.LayoutParams(MATCH_PARENT, dp(14)))
            dockPager = pager
        } else {
            dockPager = null
            for (r in 0 until rows) dock.addView(buildRow(r), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        dockChanged?.invoke()
    }

    private fun pickDock(slot: Int) = appPicker("Dock app", null, false, emptySet()) {
        prefs.edit().putString("dock$slot", it.first()).apply()
        renderDock()
    }

    private fun setMode(pkg: String, m: Int) {
        prefs.edit().putInt("im_$pkg", m).apply()
        iconChanged()
    }

    private fun iconChanged() {
        renderDock()
        refreshDrawerList()
    }

    @Suppress("DEPRECATION")
    private fun pickImage(pkg: String) {
        pendingPkg = pkg
        startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 9)
    }

    // ---------- Google search bar ----------
    private fun tryStart(vararg intents: Intent) {
        for (i in intents) {
            try { startActivity(i); return } catch (_: Exception) {}
        }
    }

    private fun openSearch() = tryStart(
        Intent("com.google.android.googlequicksearchbox.TEXT_ASSIST").setPackage("com.google.android.googlequicksearchbox"),
        Intent(Intent.ACTION_MAIN).setClassName("com.google.android.googlequicksearchbox", "com.google.android.googlequicksearchbox.SearchActivity"),
        Intent(Intent.ACTION_WEB_SEARCH),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
    )

    private fun buildSearchBar(): LinearLayout {
        val th = IconTheme.load(prefs)
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), 0, dp(12), 0)
            background = GlassDrawable(dpf(34f), dpf(1.6f), true, th.rim, th.shine, false)
            addView(GlyphView(this@MainActivity, 6), LinearLayout.LayoutParams(dp(34), dp(34)))
            contentDescription = "Search Google"
            pressable()
            setOnClickListener { openSearch() }
            visibility = if (prefs.getBoolean("search", true)) View.VISIBLE else View.GONE
        }
    }

    private fun updateBottom() {
        dock.setPadding(dp(12), dp(8), dp(12), navB + dp(14))
    }

    // ---------- UI ----------
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }

        clockView = DepthClockView(this).apply {
            onHold = { onClock -> if (onClock) openClockWindow() else homeMenu() }
            onTap = { which -> if (!floatOpen && !drawerOpen) { if (which == 0) openClockApp() else openCalendarApp() } }
            onDoubleTap = { if (!floatOpen && !drawerOpen && prefs.getBoolean("dtLock", true)) LockService.instance?.lock() }
            onAlarm = { h, m -> setAlarm(h, m) }
            onBuzz = { buzzTime() }
        }
        battRing = BatteryRing(this).apply { contentDescription = "Battery" }
        battLabel = label("Battery")
        battValue = value().apply { textSize = 26f; text = "--%" }
        hpValue = value().apply { textSize = 26f; text = "..." }
        musicTitle = value().apply { textSize = 17f; text = "Nothing playing" }
        musicArtist = label("")
        musicArt = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            background = ColorDrawable(Color.argb(40, 255, 255, 255))
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(16).toFloat())
            }
        }
        playGlyph = GlyphView(this, 2, Color.BLACK)

        val gap = dp(8)
        val battCard = card(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(column(battLabel, battValue), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(battRing, LinearLayout.LayoutParams(dp(52), dp(52)))
        }).apply { pressable().setOnClickListener { openBattery() } }

        btRing = BtRing(this).apply { contentDescription = "Bluetooth" }
        btLabel = label("Bluetooth")
        hpValue.maxLines = 2
        hpValue.ellipsize = TextUtils.TruncateAt.END
        val hpRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(hpValue, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(btRing, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(4) })
        }
        val hpCard = card(LinearLayout(this).apply {
            addView(FrameLayout(this@MainActivity).apply {
                addView(btLabel, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
                addView(hpRow, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
            }, LinearLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }).apply { setPadding(dp(14), dp(10), dp(8), dp(10)); pressable().setOnClickListener { toggleBt() } }

        flashRing = BtRing(this).apply { kind = 1; contentDescription = "Flashlight" }
        flashValue = value().apply { textSize = 26f; text = "Off" }
        val flashCard = card(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(column(label("Flashlight"), flashValue), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(flashRing, LinearLayout.LayoutParams(dp(52), dp(52)))
        }).apply { pressable().setOnClickListener { toggleTorch() } }

        dndRing = BtRing(this).apply { kind = 2; contentDescription = "Do Not Disturb" }
        dndValue = value().apply { textSize = 26f; text = "Off" }
        val dndRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(dndValue, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(dndRing, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(4) })
        }
        val dndCard = card(LinearLayout(this).apply {
            addView(FrameLayout(this@MainActivity).apply {
                addView(label("Do Not Disturb").apply { textSize = 12f }, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
                addView(dndRow, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
            }, LinearLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }).apply { setPadding(dp(14), dp(10), dp(8), dp(10)); pressable().setOnClickListener { toggleDnd() } }

        val battFlip = FlipCard(this, battCard, flashCard) { prefs.edit().putInt("flipA", it).apply() }
        val hpFlip = FlipCard(this, hpCard, dndCard) { prefs.edit().putInt("flipB", it).apply() }
        battFlip.setFace(prefs.getInt("flipA", 0))
        hpFlip.setFace(prefs.getInt("flipB", 0))

        wifiRing = BtRing(this).apply { kind = 3; contentDescription = "Wi-Fi" }
        wifiValue = value().apply { textSize = 26f; text = "Off" }
        calcRing = BtRing(this).apply { kind = 4; contentDescription = "Calculator"; setOn(true, false) }
        calcValue = value().apply { textSize = 26f; text = "Open" }
        saverRing = BtRing(this).apply { kind = 5; contentDescription = "Battery saver" }
        saverValue = value().apply { textSize = 26f; text = "Off" }
        locRing = BtRing(this).apply { kind = 6; contentDescription = "Location" }
        locValue = value().apply { textSize = 26f; text = "Off" }

        val wifiCard = smallFace("Wi-Fi", wifiValue, wifiRing) {
            try { startActivity(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)) }
            catch (_: Exception) { try { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) } catch (_: Exception) {} }
        }
        val calcCard = smallFace("Calculator", calcValue, calcRing) {
            try { startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (_: Exception) { Toast.makeText(this, "No calculator app found", Toast.LENGTH_SHORT).show() }
        }
        val saverCard = smallFace("Battery saver", saverValue, saverRing) {
            try { startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) } catch (_: Exception) {}
        }
        val locCard = smallFace("Location", locValue, locRing) {
            try { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (_: Exception) {}
        }

        flipA = battFlip
        flipB = hpFlip
        faceViews = mapOf(
            CardFace.BATTERY to battCard,
            CardFace.FLASHLIGHT to flashCard,
            CardFace.BLUETOOTH to hpCard,
            CardFace.DND to dndCard,
            CardFace.WIFI to wifiCard,
            CardFace.CALCULATOR to calcCard,
            CardFace.BATTERY_SAVER to saverCard,
            CardFace.LOCATION to locCard
        )
        applyFaces()

        val battW = (resources.displayMetrics.widthPixels - dp(32) - gap) / 2
        val row = LinearLayout(this).apply {
            clipChildren = false
            addView(battFlip, LinearLayout.LayoutParams(battW, MATCH_PARENT).apply { marginEnd = gap })
            addView(hpFlip, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        }
        val prev = GlyphView(this, 0).pressable().apply { contentDescription = "Previous"; setOnClickListener { skip(false) } }
        val next = GlyphView(this, 1).pressable().apply { contentDescription = "Next"; setOnClickListener { skip(true) } }
        val play = playGlyph.pressable().apply {
            contentDescription = "Play or pause"
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) }
            setOnClickListener { onMusicTap() }
        }
        val controls = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(prev, LinearLayout.LayoutParams(dp(40), dp(40)))
            addView(play, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginStart = dp(14); marginEnd = dp(14) })
            addView(next, LinearLayout.LayoutParams(dp(40), dp(40)))
        }
        eq = EqView(this).apply { visibility = View.GONE }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(this@MainActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(musicTitle, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(eq, LinearLayout.LayoutParams(dp(22), dp(18)).apply { marginStart = dp(8) })
            })
            addView(musicArtist)
            addView(controls, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        }
        val music = card(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(musicArt, LinearLayout.LayoutParams(dp(92), dp(92)).apply { marginEnd = dp(14) })
            addView(textCol, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }).apply {
            pressable().setOnClickListener { onMusicCard() }
            hold { chooseMusicApps() }
        }
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(16), 0, dp(16 + rightGutterDp), 0)
            addView(row)
            addView(music, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = gap })
        }
        searchBar = buildSearchBar()
        dock = LinearLayout(this)
        bottomStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            addView(panel)
            addView(searchBar, LinearLayout.LayoutParams(MATCH_PARENT, dp(68)).apply { setMargins(dp(16), dp(10), dp(16), 0) })
            addView(dock)
        }

        homeLayer = FrameLayout(this).apply {
            clipChildren = false
            addView(clockView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(bottomStack, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        }
        val root = FrameLayout(this).apply {
            addView(homeLayer, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            @Suppress("DEPRECATION")
            setOnApplyWindowInsetsListener { _, ins ->
                clockView.topInset = ins.systemWindowInsetTop
                topB = ins.systemWindowInsetTop
                setup?.setInsets(topB, if (Build.VERSION.SDK_INT >= 30) ins.getInsets(WindowInsets.Type.systemBars()).bottom else ins.stableInsetBottom)
                navB = if (Build.VERSION.SDK_INT >= 30) ins.getInsets(WindowInsets.Type.systemBars()).bottom else ins.stableInsetBottom
                imeB = if (Build.VERSION.SDK_INT >= 30) ins.getInsets(WindowInsets.Type.ime()).bottom else (if (ins.systemWindowInsetBottom > navB) ins.systemWindowInsetBottom else 0)
                updateBottom()
                onInsetsForDrawer()
                ins
            }
        }
        buildDrawer(root)
        setContentView(root)
        migrateLegacyPreferences()
        torchId = findTorch()
        panel.addView(buildUpdateBanner(), 0)
        applyClock()
        renderDock()
        reloadWall()
        IconFactory.prewarm(this, 1500) { IconFactory.warm(this) }
        if (prefs.getBoolean("setupDone", false)) {
            if (!askPermissions()) maybeAskDefault()
        }
    }

    // One-time preference migrations from older scale ranges so existing user layouts stay consistent across updates.
    private fun migrateLegacyPreferences() {
        if (!prefs.getBoolean("feelV2", false)) {
            prefs.edit().putInt("bendP", prefs.getInt("bendP", 70) / 2).putBoolean("feelV2", true).apply()
        }
        if (!prefs.getBoolean("clockV3", false)) {
            val old = 0.4f + prefs.getInt("sizeP", 67) * 0.009f
            prefs.edit()
                .putInt("sizeP", Math.round(old / 0.03f).coerceIn(5, 100))
                .putInt("pxP", prefs.getInt("pxP", 50).coerceIn(5, 100))
                .putInt("pyP", prefs.getInt("pyP", 32).coerceIn(5, 100))
                .putBoolean("clockV3", true)
                .apply()
        }
        if (!prefs.getBoolean("clockV2", false)) {
            prefs.edit().putInt("pxP", 50).putInt("pyP", 32).putBoolean("clockV2", true).apply()
        }
    }

    // ---------- wallpaper ----------
    private fun loadWall(): Bitmap? {
        val f = File(filesDir, "wall.jpg")
        val id = resources.getIdentifier("wall_bg", "drawable", packageName)
        if (!f.exists() && id == 0) return null
        fun dec(o: BitmapFactory.Options) = if (f.exists()) BitmapFactory.decodeFile(f.path, o) else BitmapFactory.decodeResource(resources, id, o)
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        dec(o)
        var s = 1
        while (o.outWidth / (s * 2) >= resources.displayMetrics.widthPixels) s *= 2
        val b = dec(BitmapFactory.Options().apply { inSampleSize = s; inPreferredConfig = Bitmap.Config.RGB_565 }) ?: return null
        val dm = resources.displayMetrics
        val target = dm.widthPixels.toFloat() / dm.heightPixels
        val cw = minOf(b.width.toFloat(), b.height * target).toInt()
        val ch = minOf(b.height.toFloat(), b.width / target).toInt()
        return Bitmap.createBitmap(b, (b.width - cw) / 2, (b.height - ch) / 2, cw, ch)
    }

    private fun reloadWall() {
        Thread {
            val b = loadWall()
            runOnUiThread {
                wallBmp = b
                clockView.setImages(b)
                if (b != null) window.setBackgroundDrawable(WallDrawable(b))
            }
        }.start()
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (req == 7) {
            if (setup == null && prefs.getBoolean("setupDone", false)) askBattery() else setup?.reloadControls()
            return
        }
        if (res != RESULT_OK) return
        val uri = data?.data ?: return
        if (req == 10) { writeBackup(uri); return }
        if (req == 11) { restoreBackup(uri); return }
        if (req == 8) Thread {
            try {
                contentResolver.openInputStream(uri)?.use { i -> File(filesDir, "wall.jpg").outputStream().use { i.copyTo(it) } }
                runOnUiThread { reloadWall() }
            } catch (_: Exception) {}
        }.start()
        if (req == 9) {
            val pkg = pendingPkg
            Thread {
                try {
                    val b = contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 4 })
                    } ?: return@Thread
                    val side = minOf(b.width, b.height)
                    val sq = Bitmap.createBitmap(b, (b.width - side) / 2, (b.height - side) / 2, side, side)
                    val out = Bitmap.createScaledBitmap(sq, 256, 256, true)
                    File(filesDir, "icon_$pkg.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    runOnUiThread { setMode(pkg, IconRenderMode.OWN_IMAGE.id) }
                } catch (_: Exception) {}
            }.start()
        }
    }

    // ---------- app drawer ----------
    private fun letterOf(label: String): String {
        val n = java.text.Normalizer.normalize(label.trim(), java.text.Normalizer.Form.NFD)
        val ch = n.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() ?: return "#"
        return if (ch in 'A'..'Z') ch.toString() else "#"
    }

    private fun loadDrawerData() {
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

    private fun refreshDrawerList() {
        if (!::strip.isInitialized) return
        listBuilt = false
        if (floatOpen && heldRow != null) {
            ((heldRow as? android.view.ViewGroup)?.getChildAt(0) as? ImageView)?.setImageBitmap(IconFactory.get(this, heldPkg))
            return
        }
        if (!drawerOpen || contentMode != DrawerMode.APP_LIST) return
        val y = drawerScroll.scrollY
        buildList(if (searching) searchEdit.text.toString() else null)
        drawerScroll.post { drawerScroll.scrollTo(0, y) }
    }

    private fun layoutStrip() {
        if (!::strip.isInitialized || !::panel.isInitialized || panel.height == 0) return
        val a = IntArray(2)
        val b = IntArray(2)
        panel.getLocationInWindow(a)
        (strip.parent as View).getLocationInWindow(b)
        strip.setRegion(topB + dp(130).toFloat(), (a[1] - b[1] + panel.height).toFloat())
    }

    private fun onInsetsForDrawer() {
        if (!::fab.isInitialized) return
        (fab.layoutParams as FrameLayout.LayoutParams).bottomMargin = navB + dp(36)
        drawerScroll.setPadding(
            dp(45),
            topB + dp(28),
            dp(76),
            if (searching && searchDirty) dp(8) else (resources.displayMetrics.heightPixels * 0.76f).toInt()
        )
        if (searching) {
            drawerList.setPadding(0, 0, 0, maxOf(imeB, navB))
            if (imeB > 0) imeSeen = true else if (imeSeen) closeSearch()
        }
        if (floatOpen && floatIme) floatWin?.let {
            (it.layoutParams as FrameLayout.LayoutParams).bottomMargin = maxOf(imeB, navB) + dp(14)
            it.requestLayout()
            floatContent?.let { c ->
                val avail = resources.displayMetrics.heightPixels - maxOf(imeB, navB) - dp(14) - topB - dp(24) - dp(96)
                (c.layoutParams as LinearLayout.LayoutParams).height = minOf(floatContentH, avail).coerceAtLeast(dp(160))
                c.requestLayout()
            }
        }
        layoutStrip()
    }

    private fun setHomeFx(f: Float) {
        scrim.alpha = (f * 0.6f).coerceAtMost(0.9f)
        scrim.visibility = if (f > 0.01f) View.VISIBLE else View.GONE
        if (Build.VERSION.SDK_INT >= 31) {
            val r = 22f * f
            val fx = if (r > 0.5f) RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP) else null
            homeLayer.setRenderEffect(fx)
        }
    }

    private fun animateFx(to: Float) {
        fxAnim?.cancel()
        fxAnim = ValueAnimator.ofFloat(curFx, to).apply {
            duration = 160
            addUpdateListener { curFx = it.animatedValue as Float; setHomeFx(curFx) }
            start()
        }
    }

    private fun dockApps(): List<AppEntry> = (0 until 18).filter { it % 6 < dockN() && it / 6 < dockRows() }.mapNotNull { i ->
        val p = prefs.getString("dock$i", null) ?: return@mapNotNull null
        try {
            packageManager.getApplicationInfo(p.substringBefore('@'), 0)
            AppEntry(labelOf(p), p)
        } catch (_: Exception) {
            null
        }
    }

    private fun menuEntries(): List<Pair<String, () -> Unit>> = listOf(
        "Icon style" to { iconStyle() },
        "Dock" to { dockSettings() },
        "Choose wallpaper" to { chooseWallpaper() }
    )

    private fun shadowed(t: TextView) = t.apply { setShadowLayer(dpf(4f), 0f, 0f, 0xB0000000.toInt()) }

    private fun emptyNote(t: String) = TextView(this).apply {
        text = t
        textSize = 16f
        setTextColor(Color.argb(150, 255, 255, 255))
        setPadding(0, dp(24), 0, 0)
    }

    private fun headerView(s: String) = shadowed(TextView(this)).apply {
        text = s
        textSize = 20f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
        setPadding(0, dp(14), 0, dp(4))
    }

    private fun appRow(a: AppEntry, async: Boolean): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(5), 0, dp(5))
        val iv = ImageView(this@MainActivity).apply { tag = a.pkg }
        if (async) IconFactory.load(this@MainActivity, a.pkg) { b -> if (iv.tag == a.pkg) iv.setImageBitmap(b) }
        else iv.setImageBitmap(IconFactory.get(this@MainActivity, a.pkg))
        addView(iv, LinearLayout.LayoutParams(dp(46), dp(46)))
        val isNew = a.pkg in newApps
        addView(shadowed(TextView(this@MainActivity)).apply {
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

    private fun menuRow(label: String, action: () -> Unit): View = shadowed(TextView(this)).apply {
        text = label
        textSize = 20f
        setTextColor(Color.WHITE)
        setPadding(0, dp(12), 0, dp(12))
        setOnClickListener { closeDrawer(); action() }
    }

    private fun buildList(filter: String?) {
        contentMode = DrawerMode.APP_LIST
        drawerCol.removeAllViews()
        heads.clear()
        if (filter.isNullOrEmpty()) {
            if (!searching) drawerCol.addView(topSpacer())
            for ((k, list) in groups) {
                val h = headerView(k)
                heads[k] = h
                drawerCol.addView(h)
                list.forEach { drawerCol.addView(appRow(it, false)) }
            }
            listBuilt = true
        } else {
            val q = filter.lowercase()
            val res = drawerApps.filter { it.label.lowercase().contains(q) }
            val calc = Calc.eval(filter)
            if (calc != null) drawerCol.addView(calcRow(calc))
            else if (res.isEmpty()) drawerCol.addView(emptyNote("No apps found"))
            res.forEach { drawerCol.addView(appRow(it, false)) }
            listBuilt = false
        }
    }

    private fun copyText(t: String) {
        getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("result", t))
        Toast.makeText(this, "Copied $t", Toast.LENGTH_SHORT).show()
    }

    private fun calcRow(res: String): View = column(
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

    private fun topSpacer() = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, (resources.displayMetrics.heightPixels * 0.5f).toInt())
    }

    private fun showMenu() {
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

    private fun showDrag(i: Int) {
        val key = keys.getOrNull(i) ?: return
        dragBlock.removeAllViews()
        val rows: Int
        when (key) {
            "*" -> {
                dragBlock.addView(headerView("Favorites"))
                val l = dockApps()
                l.forEach { dragBlock.addView(appRow(it, false)) }
                if (l.isEmpty()) dragBlock.addView(emptyNote("Nothing in your dock yet"))
                rows = maxOf(l.size, 1)
            }
            "°" -> {
                dragBlock.addView(headerView("Lite Home"))
                val l = menuEntries()
                l.forEach { dragBlock.addView(menuRow(it.first) {}) }
                rows = l.size
            }
            else -> {
                dragBlock.addView(headerView(key))
                val l = groups[key].orEmpty()
                l.forEach { dragBlock.addView(appRow(it, false)) }
                rows = l.size
            }
        }
        val h = resources.displayMetrics.heightPixels
        val blockH = dp(44) + rows * dp(56)
        blockTop = minOf((h * 0.30f).toInt(), h - navB - dp(24) - blockH).coerceAtLeast(topB + dp(16))
        (dragBlock.layoutParams as FrameLayout.LayoutParams).topMargin = blockTop
        dragBlock.requestLayout()
    }

    // Scrolls the underlying drawer list so the selected section header matches the preview overlay position before cross-fading.
    private fun alignAndShow(key: String) {
        val h = heads[key]
        drawerList.animate().cancel()
        drawerList.visibility = View.VISIBLE
        val place = { if (h != null) drawerScroll.scrollTo(0, (drawerScroll.paddingTop + h.top - blockTop).coerceAtLeast(0)) }
        val fade = {
            drawerList.animate().alpha(1f).setDuration(140).withEndAction { dragBlock.visibility = View.GONE }.start()
        }
        if (h != null && h.height > 0 && !drawerList.isLayoutRequested) {
            place()
            fade()
            return
        }
        drawerList.alpha = 0f
        drawerCol.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                drawerCol.viewTreeObserver.removeOnPreDrawListener(this)
                place()
                fade()
                return true
            }
        })
        drawerList.requestLayout()
    }

    private fun showFab() {
        if (searching || contentMode != DrawerMode.APP_LIST) {
            fab.visibility = View.GONE
            return
        }
        fab.animate().cancel()
        fab.alpha = 0f
        fab.scaleX = 0.85f
        fab.scaleY = 0.85f
        fab.visibility = View.VISIBLE
        fab.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(120).setDuration(200).start()
    }

    private fun hideFab() {
        fab.animate().cancel()
        fab.visibility = View.GONE
    }

    private fun closeDrawer() {
        if (!::strip.isInitialized) return
        if (searching) closeSearch()
        drawerOpen = false
        drawerList.animate().cancel()
        drawerList.visibility = View.GONE
        dragBlock.animate().cancel()
        dragBlock.visibility = View.GONE
        hideFab()
        drawerCol.removeAllViews()
        heads.clear()
        listBuilt = false
        contentMode = DrawerMode.APP_LIST
        animateFx(0f)
    }

    private var pillAnim: ValueAnimator? = null

    private fun morphPill(open: Boolean) {
        pillAnim?.cancel()
        val lp = searchPill.layoutParams as FrameLayout.LayoutParams
        val pw = (drawerList.width - dp(32)).coerceAtLeast(dp(120))
        val w0 = dp(56)
        val h0 = dp(56)
        val e0 = dp(40)
        val b0 = dp(36)
        val w1 = pw
        val h1 = dp(52)
        val e1 = dp(16)
        val b1 = dp(12)
        searchPill.visibility = View.VISIBLE
        searchPill.alpha = 1f
        pillAnim = ValueAnimator.ofFloat(if (open) 0f else 1f, if (open) 1f else 0f).apply {
            duration = if (open) 300 else 240
            interpolator = DecelerateInterpolator(1.4f)
            addUpdateListener {
                val f = it.animatedValue as Float
                lp.width = (w0 + (w1 - w0) * f).toInt()
                lp.height = (h0 + (h1 - h0) * f).toInt()
                lp.marginEnd = (e0 + (e1 - e0) * f).toInt()
                lp.bottomMargin = (b0 + (b1 - b0) * f).toInt()
                searchPill.layoutParams = lp
                val c = ((f - 0.55f) / 0.45f).coerceIn(0f, 1f)
                for (i in 0 until searchPill.childCount) searchPill.getChildAt(i).alpha = c
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) {
                    if (!open && !searching) searchPill.visibility = View.GONE
                }
            })
            start()
        }
    }

    private fun startSearch() {
        searching = true
        imeSeen = false
        searchDirty = false
        hideFab()
        strip.animate().cancel()
        strip.animate().alpha(0f).setDuration(150).withEndAction { if (searching) strip.visibility = View.INVISIBLE }.start()
        searchDim.visibility = View.VISIBLE
        searchDim.animate().alpha(0.3f).setDuration(220).start()
        morphPill(true)
        (drawerScroll.layoutParams as FrameLayout.LayoutParams).bottomMargin = dp(76)
        drawerScroll.requestLayout()
        drawerList.setPadding(0, 0, 0, maxOf(imeB, navB))
        searchEdit.setText("")
        searchEdit.requestFocus()
        searchEdit.postDelayed({
            if (searching) getSystemService(InputMethodManager::class.java).showSoftInput(searchEdit, InputMethodManager.SHOW_IMPLICIT)
        }, 140)
    }

    private fun closeSearch() {
        if (!searching) return
        searching = false
        imeSeen = false
        autoRun?.let { searchEdit.removeCallbacks(it) }
        autoRun = null
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(searchEdit.windowToken, 0)
        searchEdit.setText("")
        morphPill(false)
        searchDim.animate().alpha(0f).setDuration(160).withEndAction { if (!searching) searchDim.visibility = View.GONE }.start()
        strip.visibility = View.VISIBLE
        strip.animate().alpha(1f).setDuration(200).start()
        (drawerScroll.layoutParams as FrameLayout.LayoutParams).bottomMargin = 0
        drawerScroll.requestLayout()
        drawerList.setPadding(0, 0, 0, 0)
        if (searchDirty) {
            drawerScroll.setPadding(dp(45), topB + dp(28), dp(76), (resources.displayMetrics.heightPixels * 0.76f).toInt())
            if (drawerOpen) {
                buildList(null)
                drawerScroll.post { drawerScroll.scrollTo(0, savedScroll) }
            }
        }
        searchDirty = false
        if (drawerOpen) showFab()
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun buildDrawer(root: FrameLayout) {
        rootFl = root
        val th = IconTheme.load(prefs)
        scrim = View(this).apply { setBackgroundColor(Color.BLACK); alpha = 0f; visibility = View.GONE }
        drawerCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        drawerScroll = FadeScrollView(this).apply {
            fadeTop = dpf(40f)
            fadeBottom = dpf(56f)
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            setPadding(dp(45), dp(60), dp(76), (resources.displayMetrics.heightPixels * 0.76f).toInt())
            addView(drawerCol)
        }
        var downY = 0f
        drawerScroll.setOnTouchListener { _, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) downY = e.y
            if (e.actionMasked == MotionEvent.ACTION_UP && e.y - downY > dp(160) && drawerScroll.scrollY == 0 && !searching) closeDrawer()
            false
        }
        searchEdit = EditText(this).apply {
            hint = "Search apps"
            setHintTextColor(Color.argb(130, 255, 255, 255))
            setTextColor(Color.WHITE)
            textSize = 17f
            background = null
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(dp(8), 0, dp(8), 0)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    if (!searching) return
                    val q = s?.toString().orEmpty()
                    if (q.isEmpty() && !searchDirty) return
                    if (!searchDirty) {
                        searchDirty = true
                        savedScroll = drawerScroll.scrollY
                        drawerScroll.setPadding(dp(45), topB + dp(28), dp(76), dp(8))
                    }
                    buildList(q)
                    drawerScroll.scrollTo(0, 0)
                    autoRun?.let { removeCallbacks(it) }
                    autoRun = null
                    val ql = q.trim().lowercase()
                    if (prefs.getBoolean("autoOne", false) && ql.length >= 2 && Calc.eval(q) == null) {
                        val one = drawerApps.filter { it.label.lowercase().contains(ql) }
                        if (one.size == 1) {
                            val r = Runnable {
                                autoRun = null
                                if (searching && searchEdit.text.toString().trim().lowercase() == ql) {
                                    closeDrawer()
                                    launch(one[0].pkg)
                                }
                            }
                            autoRun = r
                            postDelayed(r, 700)
                        }
                    }
                }
            })
            setOnEditorActionListener { _, _, _ ->
                val q = text.toString().trim().lowercase()
                val calc = Calc.eval(text.toString())
                val m = if (q.isEmpty() || calc != null) null else drawerApps.firstOrNull { it.label.lowercase().contains(q) }
                if (calc != null) copyText(calc)
                else if (m != null) { closeDrawer(); launch(m.pkg) }
                true
            }
        }
        searchPill = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), 0, dp(14), 0)
            visibility = View.GONE
            background = GlassDrawable(dpf(26f), dpf(1.6f), true, th.rim, th.shine, false)
            addView(GlyphView(this@MainActivity, 8), LinearLayout.LayoutParams(dp(28), dp(28)))
            addView(searchEdit, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        }
        searchDim = View(this).apply { setBackgroundColor(Color.BLACK); alpha = 0f; visibility = View.GONE }
        dragBlock = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        drawerList = FrameLayout(this).apply {
            visibility = View.GONE
            isClickable = true
            addView(drawerScroll, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(searchDim, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(searchPill, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(40), dp(36)) })
        }
        fab = FrameLayout(this).apply {
            visibility = View.GONE
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(240, 238, 238, 238)) }
            addView(GlyphView(this@MainActivity, 8, Color.BLACK), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            contentDescription = "Search apps"
            setOnClickListener { startSearch() }
        }
        strip = DrawerStrip(this).apply {
            contentDescription = "App letters"
            onStart = {
                wasOpen = drawerOpen
                if (searching) closeSearch()
                hideFab()
                cancelRipple()
                drawerOpen = true
                drawerList.animate().cancel()
                if (contentMode != DrawerMode.APP_LIST || !listBuilt) buildList(null)
                if (wasOpen) drawerList.animate().alpha(0f).setDuration(100).start()
                else {
                    drawerList.alpha = 0f
                    drawerList.visibility = View.VISIBLE
                }
                dragBlock.animate().cancel()
                dragBlock.alpha = 1f
                dragBlock.visibility = View.VISIBLE
                animateFx(1f)
            }
            onFocus = { showDrag(it) }
            onEnd = { i ->
                val key = keys.getOrNull(i)
                when {
                    key == null -> if (wasOpen) {
                        dragBlock.visibility = View.GONE
                        drawerList.animate().alpha(1f).setDuration(120).start()
                        showFab()
                    } else {
                        closeDrawer()
                    }
                    key == "*" -> closeDrawer()
                    key == "°" -> {
                        showMenu()
                        alignAndShow("°")
                    }
                    else -> {
                        if (contentMode != DrawerMode.APP_LIST || !listBuilt) buildList(null)
                        alignAndShow(key)
                        showFab()
                    }
                }
            }
        }
        strip.shadows = prefs.getBoolean("stripShadow", true)
        strip.haptics = prefs.getBoolean("stripHaptic", true)
        applyFeel()
        root.addView(scrim, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        root.addView(drawerList, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        root.addView(dragBlock, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
            topMargin = (resources.displayMetrics.heightPixels * 0.30f).toInt()
            marginStart = dp(45)
            marginEnd = dp(80)
        })
        root.addView(fab, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.BOTTOM or Gravity.END).apply {
            marginEnd = dp(40)
            bottomMargin = dp(36)
        })
        root.addView(strip, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        bottomStack.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            layoutStrip()
            if (floatOpen && floatAbove) updateFloatMargin()
        }
    }

    // ---------- default launcher + keep alive ----------
    private fun maybeAskDefault() {
        if (prefs.getBoolean("askedDefault", false)) return
        prefs.edit().putBoolean("askedDefault", true).apply()
        if (!setDefault()) askBattery()
    }

    private fun setDefault(): Boolean {
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                Toast.makeText(this, "Already your default launcher", Toast.LENGTH_SHORT).show()
                return false
            }
            if (rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                try {
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), 7)
                    return true
                } catch (_: Exception) {}
            }
        }
        try {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
        return true
    }

    @android.annotation.SuppressLint("BatteryLife")
    private fun askBattery() {
        if (prefs.getBoolean("askedBatt", false)) return
        prefs.edit().putBoolean("askedBatt", true).apply()
        if (getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)) {
            Toast.makeText(this, "Already kept alive", Toast.LENGTH_SHORT).show()
            return
        }
        try { startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) } catch (_: Exception) {}
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        if (setup != null) {
            setup?.goBackOrIgnore()
        } else if (floatOpen) {
            closeFloat()
        } else if (searching) {
            closeSearch()
        } else if (drawerOpen) {
            closeDrawer()
        }
    }

    // ---------- lifecycle ----------
    private val tickRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) = clockView.invalidate() }
    private val pkgRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { appsDirty = true; scheduleScan(true); renderDock() } }
    private val pwrRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { lastBatt?.let { showBattery(it) } } }
    private val btRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) = refreshHeadphones() }
    private val battRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { i?.let { showBattery(it) } } }
    private val dndRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) = showDnd() }
    private val torchCb = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchId) {
                torchOn = enabled
                showTorch()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val t0 = android.os.SystemClock.elapsedRealtime()
        started = true
        registerReceiver(tickRx, IntentFilter().apply { addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIMEZONE_CHANGED) })
        clockView.invalidate()
        renderMusic()
        scheduleScan()
        prepareRipple()
        if (!prefs.getBoolean("setupDone", false) && setup == null) startSetup(true)
        if (permPending != null) {
            if (permPending?.invoke() == false) restrictedHint = true
            permPending = null
        }
        setup?.reloadControls()
        checkUpdate()
        window.decorView.removeCallbacks(updLoop)
        window.decorView.postDelayed(updLoop, 15 * 60_000L)
        scheduleUpdateJob()
        maybeShowWhatsNew()
        lastStartMs = android.os.SystemClock.elapsedRealtime() - t0
        val dv = window.decorView
        dv.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                dv.viewTreeObserver.removeOnPreDrawListener(this)
                lastFrameMs = android.os.SystemClock.elapsedRealtime() - t0
                return true
            }
        })
        // Defer non-critical broadcast receivers until the first frame has drawn so home return stays instantaneous.
        dv.post { if (started && !lateRegistered) { lateRegistered = true; registerLate() } }
    }

    // ---------- first-run setup ----------
    private var setup: SetupFlow? = null

    private fun pillBtn(text: String, action: () -> Unit) = TextView(this).apply {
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

    private fun dockIcons(): List<Bitmap> {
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

    private fun rectIn(v: View?): RectF? {
        if (v == null || v.width == 0) return null
        val vl = IntArray(2)
        v.getLocationInWindow(vl)
        val rl = IntArray(2)
        rootFl.getLocationInWindow(rl)
        return RectF((vl[0] - rl[0]).toFloat(), (vl[1] - rl[1]).toFloat(), (vl[0] - rl[0] + v.width).toFloat(), (vl[1] - rl[1] + v.height).toFloat())
    }

    private fun startSetup(resume: Boolean = false) {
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

    private fun endSetup() {
        val f = setup ?: return
        dockChanged = null
        setup = null
        rootFl.removeView(f)
        prefs.edit().putBoolean("setupDone", true).remove("setupIdx").apply()
    }

    private fun revealHome() {
        rippleItems = rippleList()
        placeForRipple(rippleItems, PointF(resources.displayMetrics.widthPixels / 2f, resources.displayMetrics.heightPixels * 0.95f))
        runRipple(true)
    }

    private fun isDefaultHome() = Build.VERSION.SDK_INT >= 29 && getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true
    private fun hasMusicAccess() = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true
    private fun hasDndAccess() = getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true
    private fun ignoresBattery() = getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) == true
    private fun hasNearby() = Build.VERSION.SDK_INT < 31 || has(Manifest.permission.BLUETOOTH_CONNECT)

    private var permPending: (() -> Boolean)? = null
    private var restrictedHint = false

    private fun surpriseMe() {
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

    private fun setupSlides(): List<SetupFlow.Slide> {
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
                            cellBox.addView(ImageView(this).apply { setImageBitmap(IconFactory.get(this@MainActivity, pk!!)) }, FrameLayout.LayoutParams(sz, sz, Gravity.CENTER))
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
                rul("Delay", "retDelay", 10) {},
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
                addView(MenuGlyph(this@MainActivity, 12, Color.WHITE), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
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

    // ---------- updates ----------
    private var wallBmp: Bitmap? = null
    private var updInfo: Updater.Info? = null
    private var updChecked = 0L
    private var updView: View? = null
    private lateinit var updateBanner: LinearLayout
    private lateinit var updTitle: TextView
    private lateinit var updSub: TextView

    private fun buildUpdateBanner(): View {
        updTitle = TextView(this).apply {
            text = "Update available"
            textSize = 18f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        updSub = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.argb(170, 255, 255, 255))
        }
        val badge = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(34, 255, 255, 255))
                setStroke(dp(1), Color.argb(110, 255, 255, 255))
            }
            addView(MenuGlyph(this@MainActivity, 15, Color.WHITE), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        }
        val see = TextView(this).apply {
            text = "What's new"
            textSize = 14f
            setTextColor(Color.argb(210, 255, 255, 255))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setOnClickListener { tick(); showUpdateNotes() }
        }
        val later = TextView(this).apply {
            text = "Later"
            textSize = 14f
            setTextColor(Color.argb(190, 255, 255, 255))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setOnClickListener {
                tick()
                updInfo?.let { prefs.edit().putLong("updRemind", System.currentTimeMillis() + 24 * 3600_000L).apply() }
                hideBanner()
                Toast.makeText(this@MainActivity, "I'll remind you tomorrow", Toast.LENGTH_SHORT).show()
            }
        }
        val install = TextView(this).apply {
            text = "Install now"
            textSize = 14f
            setTextColor(Color.BLACK)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(10), dp(20), dp(10))
            background = GradientDrawable().apply { cornerRadius = dpf(22f); setColor(Color.WHITE) }
            setOnClickListener { tick(); startUpdate() }
        }
        updateBanner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(18), dp(16), dp(14), dp(10))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.argb(70, 255, 255, 255), Color.argb(26, 255, 255, 255))
            ).apply {
                cornerRadius = dpf(28f)
                setStroke(dp(1), Color.argb(90, 255, 255, 255))
            }
            addView(LinearLayout(this@MainActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(badge, LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(14) })
                addView(column(updTitle, updSub).apply { setPadding(0, 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
            })
            addView(LinearLayout(this@MainActivity).apply {
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, 0)
                addView(see)
                addView(later)
                addView(install)
            })
            setOnLongClickListener {
                updInfo?.let { prefs.edit().putString("updSkip", it.version).apply() }
                hideBanner()
                Toast.makeText(this@MainActivity, "Skipping this version", Toast.LENGTH_SHORT).show()
                true
            }
            layoutParams = LinearLayout.LayoutParams(-1, 0).apply { bottomMargin = 0 }
        }
        return updateBanner
    }

    private var bannerShown = false
    private var bannerAnim: ValueAnimator? = null
    private val updLoop = object : Runnable {
        override fun run() {
            if (started) {
                checkUpdate()
                window.decorView.postDelayed(this, 15 * 60_000L)
            }
        }
    }

    private fun bannerFullHeight(): Int {
        updateBanner.measure(
            View.MeasureSpec.makeMeasureSpec(resources.displayMetrics.widthPixels - dp(16 + 16 + 26), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        return updateBanner.measuredHeight
    }

    private fun showBanner() {
        if (bannerShown) return
        bannerShown = true
        val lp = updateBanner.layoutParams as LinearLayout.LayoutParams
        lp.height = 0
        lp.bottomMargin = 0
        updateBanner.visibility = View.VISIBLE
        updateBanner.alpha = 0f
        updateBanner.scaleX = 1f
        updateBanner.scaleY = 1f
        val full = bannerFullHeight()
        val gap = dp(12)
        bannerAnim?.cancel()
        bannerAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 320
            interpolator = DecelerateInterpolator(1.4f)
            addUpdateListener {
                val f = it.animatedValue as Float
                lp.height = (full * f).toInt()
                lp.bottomMargin = (gap * f).toInt()
                updateBanner.alpha = f
                updateBanner.layoutParams = lp
            }
            start()
        }
    }

    private fun hideBanner() {
        if (!bannerShown) return
        bannerShown = false
        val lp = updateBanner.layoutParams as LinearLayout.LayoutParams
        val h0 = lp.height
        val m0 = lp.bottomMargin
        updateBanner.scaleX = 1f
        updateBanner.scaleY = 1f
        bannerAnim?.cancel()
        bannerAnim = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 380
            interpolator = android.view.animation.AccelerateDecelerateInterpolator()
            addUpdateListener {
                val f = it.animatedValue as Float
                lp.height = (h0 * f).toInt()
                lp.bottomMargin = (m0 * f).toInt()
                updateBanner.alpha = f
                updateBanner.layoutParams = lp
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) {
                    if (!bannerShown) updateBanner.visibility = View.GONE
                }
            })
            start()
        }
    }

    // ---------- update reveal ----------
    private var revealing = false
    private var revealAnim: ValueAnimator? = null
    private var revealTries = 0
    private var revealPopped = false
    private var revealVersion = ""
    private val warp by lazy { WarpFx(homeLayer) }

    // Synthesizes a 180 Hz -> 900 Hz exponential sweep followed by a 1.5 kHz pop on a background PCM AudioTrack.
    private fun playWhine(ms: Int) {
        Thread {
            try {
                val sr = 22050
                val whine = sr * ms / 1000
                val pop = sr * 140 / 1000
                val buf = ShortArray(whine + pop)
                var ph = 0.0
                for (i in 0 until whine) {
                    val p = i / whine.toDouble()
                    val f = 180.0 * Math.pow(5.0, p)
                    ph += 2.0 * Math.PI * f / sr
                    val env = Math.min(1.0, p * 14.0) * (0.25 + 0.75 * p)
                    buf[i] = (Math.sin(ph) * env * 8000.0).toInt().toShort()
                }
                for (i in 0 until pop) {
                    val t = i / sr.toDouble()
                    buf[whine + i] = (Math.sin(2.0 * Math.PI * 1500.0 * t) * Math.exp(-t * 32.0) * 11000.0).toInt().toShort()
                }
                val at = android.media.AudioTrack.Builder()
                    .setAudioAttributes(
                        android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        android.media.AudioFormat.Builder()
                            .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(buf.size * 2)
                    .setTransferMode(android.media.AudioTrack.MODE_STATIC)
                    .build()
                at.write(buf, 0, buf.size)
                at.play()
                Thread.sleep(ms + 400L)
                at.release()
            } catch (_: Throwable) {}
        }.start()
    }

    @Suppress("DEPRECATION")
    private fun buzzBuildUp() {
        try {
            val v = getSystemService(Vibrator::class.java) ?: return
            val n = 12
            val timings = LongArray(n * 2) { if (it % 2 == 0) 32L else 68L }
            val amps = IntArray(n * 2) { if (it % 2 == 0) 40 + 215 * (it / 2) / (n - 1) else 0 }
            v.vibrate(VibrationEffect.createWaveform(timings, amps, -1))
        } catch (_: Throwable) {}
    }

    private fun startReveal(version: String) {
        if (revealing || bannerShown) return
        val busy = !started || floatOpen || drawerOpen || setup != null || rearrange || pendingRipple || rippleAnims.any { it.isStarted }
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
        revealPopped = false
        revealVersion = version
        val dm = resources.displayMetrics
        val lp = updateBanner.layoutParams as LinearLayout.LayoutParams
        lp.height = 0
        lp.bottomMargin = 0
        updateBanner.visibility = View.GONE
        updateBanner.alpha = 0f
        val full = bannerFullHeight()
        val gap = dp(12)
        val panelTop = rectIn(panel)?.top ?: (dm.heightPixels * 0.6f)
        val cx = (panel.paddingLeft + panel.width - panel.paddingRight) / 2f
        val cy = panelTop - gap - full / 2f
        updateBanner.pivotX = updateBanner.measuredWidth / 2f
        updateBanner.pivotY = full / 2f
        val items = rippleList()
        val maxR = Math.hypot(dm.widthPixels.toDouble(), dm.heightPixels.toDouble()).toFloat()
        var dists: FloatArray? = null
        val tA = 1200f
        val tB = 280f
        val tC = 780f
        playWhine(tA.toInt())
        buzzBuildUp()
        val anim = ValueAnimator.ofFloat(0f, tA + tB + tC).apply {
            duration = (tA + tB + tC).toLong()
            interpolator = LinearInterpolator()
            addUpdateListener { ua ->
                val t = ua.animatedValue as Float
                if (t < tA) {
                    val p = t / tA
                    val amp = dpf(1.2f + 8f * p * p)
                    val dx = (Math.sin(t * 0.11) * amp).toFloat()
                    val dy = (Math.cos(t * 0.15) * amp * 0.6f).toFloat()
                    homeLayer.translationX = dx
                    homeLayer.translationY = dy
                    strip.translationX = dx
                    strip.translationY = dy
                } else if (t < tA + tB) {
                    if (!revealPopped) {
                        revealPopped = true
                        homeLayer.translationX = 0f
                        homeLayer.translationY = 0f
                        strip.translationX = 0f
                        strip.translationY = 0f
                        lp.height = full
                        lp.bottomMargin = gap
                        updateBanner.visibility = View.VISIBLE
                        updateBanner.scaleX = 0.6f
                        updateBanner.scaleY = 0.6f
                        updateBanner.alpha = 0f
                        updateBanner.layoutParams = lp
                        window.decorView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }
                    val f = (t - tA) / tB
                    val sc = 0.6f + 0.4f * android.view.animation.OvershootInterpolator(1.3f).getInterpolation(f)
                    updateBanner.scaleX = sc
                    updateBanner.scaleY = sc
                    updateBanner.alpha = Math.min(1f, f * 3f)
                    warp.set(cx, cy, dpf(240f), dpf(16f) * Math.sin(Math.PI * f).toFloat(), 0f, 1f, 0f)
                } else {
                    if (dists == null) {
                        dists = FloatArray(items.size) { i ->
                            rectIn(items[i])?.let { r -> Math.hypot((r.centerX() - cx).toDouble(), (r.centerY() - cy).toDouble()).toFloat() } ?: 0f
                        }
                    }
                    updateBanner.scaleX = 1f
                    updateBanner.scaleY = 1f
                    updateBanner.alpha = 1f
                    val g = (t - tA - tB) / tC
                    val e = 1f - (1f - g) * (1f - g)
                    val rr = e * maxR * 0.9f
                    val rw = dpf(70f)
                    val amp = dpf(20f) * Math.pow((1f - g).toDouble(), 1.5).toFloat()
                    if (warp.supported) {
                        warp.set(cx, cy, 0f, 0f, rr, rw, amp)
                    } else {
                        dists?.let { ds ->
                            items.forEachIndexed { i, v ->
                                val x = (ds[i] - rr) / rw
                                val k = (0.05f * Math.exp((-x * x).toDouble()) * (1f - g)).toFloat()
                                v.scaleX = 1f + k
                                v.scaleY = 1f + k
                            }
                        }
                    }
                }
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: android.animation.Animator) {
                    homeLayer.translationX = 0f
                    homeLayer.translationY = 0f
                    strip.translationX = 0f
                    strip.translationY = 0f
                    warp.clear()
                    items.forEach { it.scaleX = 1f; it.scaleY = 1f }
                    updateBanner.scaleX = 1f
                    updateBanner.scaleY = 1f
                    if (revealPopped) {
                        updateBanner.alpha = 1f
                        bannerShown = true
                        prefs.edit().putString("updRevealed", revealVersion).apply()
                    } else {
                        lp.height = 0
                        lp.bottomMargin = 0
                        updateBanner.visibility = View.GONE
                    }
                    revealing = false
                    revealAnim = null
                }
            })
        }
        revealAnim = anim
        anim.start()
    }

    private fun cancelReveal() {
        revealAnim?.cancel()
    }

    private fun applyUpdate(info: Updater.Info, cur: String, force: Boolean = false) {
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

    private fun showUpdateNotes() {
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

    private fun checkUpdate(force: Boolean = false) {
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

    private fun scheduleUpdateJob() {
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

    private fun changelogColumn(entries: List<Pair<String, List<String>>>): LinearLayout {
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

    private fun showWhatsNewNow() {
        val cur = try { packageManager.getPackageInfo(packageName, 0).versionName ?: return } catch (_: Exception) { return }
        val e = Changelog.entries.filter { it.first == cur }.ifEmpty { Changelog.entries.take(1) }
        showFloat(listOf("What's new" to changelogColumn(e)), 520, { fadeViews(homeLayer, strip, out = true) }, { restoreAll() })
    }

    private fun maybeShowWhatsNew() {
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

    private fun startUpdate() {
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

    // ---------- return-to-home ripple ----------
    private var rippleItems: List<View> = emptyList()
    private val rippleAnims = ArrayList<android.animation.Animator>()
    private var pendingRipple = false
    private var rippleFallback: Runnable? = null
    private var lastLaunched: String? = null

    private fun rippleList(): List<View> {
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

    private fun rippleOrigin(): PointF {
        val key = lastLaunched
        if (key != null) {
            dockSlotViews.firstOrNull { it.tag == key }?.let { sl ->
                rectIn(sl)?.let { return PointF(it.centerX(), it.centerY()) }
            }
        }
        return rectIn(dock)?.let { PointF(it.centerX(), it.centerY()) }
            ?: PointF(resources.displayMetrics.widthPixels / 2f, resources.displayMetrics.heightPixels * 0.93f)
    }

    private val rippleFrom = 0.9f

    private fun placeForRipple(items: List<View>, o: PointF) {
        items.forEach { v ->
            v.pivotX = v.width / 2f
            v.pivotY = v.height / 2f
            v.scaleX = rippleFrom
            v.scaleY = rippleFrom
            v.alpha = 0f
        }
        clockView.zoomPx = -1f
        clockView.zoomPy = -1f
        clockView.zoom = rippleFrom
        clockView.digitAlpha = 0f
    }

    private fun prepareRipple() {
        cancelRipple()
        if (!prefs.getBoolean("retAnim", true) || rearrange || setup != null) return
        rippleItems = rippleList()
        placeForRipple(rippleItems, rippleOrigin())
        pendingRipple = true
        val fb = Runnable { if (pendingRipple) runRipple() }
        rippleFallback = fb
        window.decorView.postDelayed(fb, 700)
    }

    private fun finishRipple() {
        rippleItems.forEach {
            it.alpha = 1f
            it.scaleX = 1f
            it.scaleY = 1f
            it.translationX = 0f
            it.translationY = 0f
        }
        clockView.digitAlpha = 1f
        clockView.zoom = 1f
        clockView.zoomPx = -1f
        clockView.zoomPy = -1f
    }

    private fun runRipple(fast: Boolean = false) {
        pendingRipple = false
        rippleFallback?.let { window.decorView.removeCallbacks(it) }
        rippleFallback = null
        val base = if (fast) 100L else prefs.getInt("retDelay", 10) * 10L
        val o = rippleOrigin()
        val maxD = Math.hypot(resources.displayMetrics.widthPixels.toDouble(), resources.displayMetrics.heightPixels.toDouble()).toFloat()
        val spring = android.view.animation.OvershootInterpolator(1.1f)
        rippleItems.forEach { v ->
            val r = rectIn(v)
            val dist = if (r == null) 0f else Math.hypot((r.centerX() - o.x).toDouble(), (r.centerY() - o.y).toDouble()).toFloat()
            val delay = base + (dist / maxD * 250f).toLong()
            val an = ObjectAnimator.ofPropertyValuesHolder(
                v,
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, rippleFrom, 1f),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, rippleFrom, 1f)
            )
            an.startDelay = delay
            an.duration = 480L
            an.interpolator = spring
            val al = ObjectAnimator.ofFloat(v, View.ALPHA, 0f, 1f).apply {
                startDelay = delay
                duration = 180L
            }
            rippleAnims += an
            rippleAnims += al
            an.start()
            al.start()
        }
        val cr = rectIn(clockView)
        val cdist = if (cr == null) 0f else Math.hypot((cr.centerX() - o.x).toDouble(), (cr.centerY() - o.y).toDouble()).toFloat()
        val ca = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = base + (cdist / maxD * 250f).toLong()
            duration = 480
            interpolator = spring
            addUpdateListener {
                val f = it.animatedValue as Float
                clockView.zoom = rippleFrom + (1f - rippleFrom) * f
                clockView.digitAlpha = Math.min(1f, f * 3f)
            }
        }
        rippleAnims += ca
        ca.start()
    }

    private fun cancelRipple() {
        cancelReveal()
        rippleFallback?.let { window.decorView.removeCallbacks(it) }
        rippleFallback = null
        rippleAnims.forEach { it.cancel() }
        rippleAnims.clear()
        finishRipple()
        pendingRipple = false
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && pendingRipple) runRipple()
        if (hasFocus && started) checkUpdate()
    }

    private fun returnAnimWindow() {
        val col = column()
        col.addView(label("Fade in when coming back home"))
        col.addView(chips(listOf("On", "Off"), { if (prefs.getBoolean("retAnim", true)) 0 else 1 }) { prefs.edit().putBoolean("retAnim", it == 0).apply() })
        col.addView(RulerView(this).apply { title = "Delay"; value = prefs.getInt("retDelay", 20); onChange = { v -> prefs.edit().putInt("retDelay", v).apply() } })
        col.addView(TextView(this).apply {
            text = "Delay after the home screen shows, in tens of milliseconds. Raise it if the fade finishes before the app has slid away."
            textSize = 12f
            setTextColor(Color.argb(150, 255, 255, 255))
            setPadding(dp(2), 0, dp(2), dp(6))
        })
        showFloat(listOf("Return animation" to col), 330, { fadeViews(homeLayer, strip, out = true) }, { restoreAll() })
    }

    private fun registerLate() {
        registerReceiver(btRx, IntentFilter(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED).apply { addAction(BluetoothAdapter.ACTION_STATE_CHANGED) })
        registerReceiver(battRx, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { showBattery(it) }
        registerReceiver(pwrRx, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        registerReceiver(pkgRx, IntentFilter().apply { addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addDataScheme("package") })
        registerReceiver(dndRx, IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED))
        try { getSystemService(CameraManager::class.java)?.registerTorchCallback(torchCb, null) } catch (_: Exception) {}
        registerReceiver(faceRx, IntentFilter().apply {
            addAction(android.net.wifi.WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(android.location.LocationManager.MODE_CHANGED_ACTION)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        })
        showDnd()
        showWifi()
        showSaver()
        showLoc()
        refreshHeadphones()
        refreshMusic()
    }

    override fun onStop() {
        super.onStop()
        started = false
        cancelRipple()
        endRearrange()
        closeDrawer()
        closeFloat()
        try { unregisterReceiver(tickRx) } catch (_: Exception) {}
        if (lateRegistered) {
            lateRegistered = false
            for (r in arrayOf(btRx, battRx, pkgRx, pwrRx, dndRx, faceRx)) {
                try { unregisterReceiver(r) } catch (_: Exception) {}
            }
            try { getSystemService(CameraManager::class.java)?.unregisterTorchCallback(torchCb) } catch (_: Exception) {}
        }
        ctrl?.unregisterCallback(mediaCb)
        ctrl = null
        try { getSystemService(MediaSessionManager::class.java).removeOnActiveSessionsChangedListener(sessionsCb) } catch (_: Exception) {}
    }

    override fun onNewIntent(i: Intent?) {
        super.onNewIntent(i)
        endRearrange()
        closeDrawer()
        closeFloat()
        clockView.invalidate()
    }

    // ---------- battery ----------
    private fun showBattery(i: Intent) {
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

    // ---------- permissions ----------
    private fun has(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun askPermissions(): Boolean {
        if (Build.VERSION.SDK_INT >= 31 && !has(Manifest.permission.BLUETOOTH_CONNECT)) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1)
            return true
        }
        return false
    }

    override fun onRequestPermissionsResult(r: Int, p: Array<out String>, g: IntArray) {
        refreshHeadphones()
        if (setup == null && prefs.getBoolean("setupDone", false)) maybeAskDefault() else setup?.reloadControls()
    }

    // ---------- flashlight card ----------
    private fun findTorch(): String? {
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

    private fun showTorch() {
        flashValue.text = if (torchOn) "On" else "Off"
        flashRing.setOn(torchOn, torchOn != flashRing.isOn)
    }

    private fun toggleTorch() {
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

    // ---------- Do Not Disturb card ----------
    private fun dndOn(): Boolean {
        val f = getSystemService(NotificationManager::class.java)?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        return f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    private fun showDnd(on: Boolean = dndOn()) {
        if (!::dndRing.isInitialized) return
        dndValue.text = if (on) "On" else "Off"
        dndRing.setOn(on, on != dndRing.isOn)
    }

    private fun toggleDnd() {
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

    // ---------- backup and restore ----------
    private val skipKeys = setOf("askedBatt", "askedDefault", "lastTitle", "lastArtist", "lastPkg", "seen", "seenInit", "setupDone", "setupIdx")

    private fun backupMenu() {
        fun item(t: String, a: () -> Unit) = TextView(this).apply {
            text = t
            textSize = 17f
            setTextColor(Color.WHITE)
            setPadding(dp(4), dp(12), dp(4), dp(12))
            setOnClickListener { closeFloat(); a() }
        }
        val col = column(
            TextView(this).apply {
                text = "A backup holds your layout, clock, dock, icon style, hidden apps, names, wallpaper and your own icon images."
                textSize = 13f
                setTextColor(Color.argb(180, 255, 255, 255))
                setPadding(dp(4), 0, dp(4), dp(8))
            },
            item("Save backup file") {
                startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE, "LiteHome-backup.zip"), 10)
            },
            item("Restore from backup file") {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 11)
            }
        )
        showFloat(listOf("Backup & restore" to col), 210, { fadeViews(homeLayer, strip, out = true) }, { restoreAll() })
    }

    private fun prefsJson(): JSONObject {
        val o = JSONObject()
        for ((k, v) in prefs.all) {
            if (k in skipKeys) continue
            val e = JSONObject()
            when (v) {
                is Boolean -> { e.put("t", "b"); e.put("v", v) }
                is Int -> { e.put("t", "i"); e.put("v", v) }
                is Long -> { e.put("t", "l"); e.put("v", v) }
                is Float -> { e.put("t", "f"); e.put("v", v.toDouble()) }
                is String -> { e.put("t", "s"); e.put("v", v) }
                is Set<*> -> { e.put("t", "ss"); e.put("v", JSONArray(v.map { it.toString() })) }
                else -> continue
            }
            o.put(k, e)
        }
        return o
    }

    private fun writeBackup(uri: Uri) {
        Thread {
            val ok = try {
                contentResolver.openOutputStream(uri)?.use { os ->
                    ZipOutputStream(os).use { z ->
                        z.putNextEntry(ZipEntry("prefs.json"))
                        z.write(prefsJson().toString().toByteArray())
                        z.closeEntry()
                        val w = File(filesDir, "wall.jpg")
                        if (w.exists()) {
                            z.putNextEntry(ZipEntry("wall.jpg"))
                            w.inputStream().use { it.copyTo(z) }
                            z.closeEntry()
                        }
                        filesDir.listFiles { f -> f.name.startsWith("icon_") && f.name.endsWith(".png") }?.forEach { f ->
                            z.putNextEntry(ZipEntry("icons/" + f.name))
                            f.inputStream().use { it.copyTo(z) }
                            z.closeEntry()
                        }
                    }
                } != null
            } catch (_: Exception) {
                false
            }
            runOnUiThread { Toast.makeText(this, if (ok) "Backup saved" else "Couldn't save the backup", Toast.LENGTH_SHORT).show() }
        }.start()
    }

    private fun restoreBackup(uri: Uri) {
        Thread {
            var json: JSONObject? = null
            val ok = try {
                contentResolver.openInputStream(uri)?.use { ins ->
                    ZipInputStream(ins).use { z ->
                        var e = z.nextEntry
                        while (e != null) {
                            val n = File(e.name).name
                            when {
                                e.name == "prefs.json" -> json = JSONObject(String(z.readBytes()))
                                e.name == "wall.jpg" -> File(filesDir, "wall.jpg").outputStream().use { z.copyTo(it) }
                                e.name.startsWith("icons/") && n.startsWith("icon_") && n.endsWith(".png") ->
                                    File(filesDir, n).outputStream().use { z.copyTo(it) }
                            }
                            z.closeEntry()
                            e = z.nextEntry
                        }
                    }
                }
                json != null
            } catch (_: Exception) {
                false
            }
            if (ok) {
                val o = json!!
                val ed = prefs.edit()
                for (k in prefs.all.keys.toList()) if (k !in skipKeys) ed.remove(k)
                for (k in o.keys()) {
                    if (k in skipKeys) continue
                    val e = o.getJSONObject(k)
                    when (e.getString("t")) {
                        "b" -> ed.putBoolean(k, e.getBoolean("v"))
                        "i" -> ed.putInt(k, e.getInt("v"))
                        "l" -> ed.putLong(k, e.getLong("v"))
                        "f" -> ed.putFloat(k, e.getDouble("v").toFloat())
                        "s" -> ed.putString(k, e.getString("v"))
                        "ss" -> {
                            val a = e.getJSONArray("v")
                            ed.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet())
                        }
                    }
                }
                ed.putBoolean("setupDone", true).remove("setupIdx").putBoolean("askedDefault", true)
                ed.commit()
            }
            runOnUiThread {
                if (ok) {
                    Toast.makeText(this, "Backup restored", Toast.LENGTH_SHORT).show()
                    recreate()
                } else {
                    Toast.makeText(this, "That isn't a Lite Home backup", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    // ---------- Bluetooth card ----------
    private fun showBt(label: String, text: String, size: Float, on: Boolean, headphones: Boolean) {
        btLabel.text = label
        hpValue.text = text
        hpValue.textSize = size
        if (btGlyphBmp == null) btGlyphBmp = Lawn.byName(this, "bluetooth")
        if (hpGlyphBmp == null) hpGlyphBmp = Lawn.byName(this, "headphones")
        btRing.setGlyph(if (headphones) hpGlyphBmp else null)
        btRing.setOn(on, on != btRing.isOn)
    }

    private fun refreshHeadphones() {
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
    private fun toggleBt() {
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

    // ---------- music ----------
    private val mediaCb = object : MediaController.Callback() {
        override fun onMetadataChanged(m: MediaMetadata?) = renderMusic()
        override fun onPlaybackStateChanged(s: PlaybackState?) = renderMusic()
    }
    private val sessionsCb = MediaSessionManager.OnActiveSessionsChangedListener { bind(it) }

    private fun listenerEnabled() =
        Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true

    private fun chooseMusicApps() = appPicker("Music apps", "Pick none to allow any player", true, prefs.getStringSet("musicApps", emptySet())!!) {
        prefs.edit().putStringSet("musicApps", it).apply()
        refreshMusic()
    }

    private fun refreshMusic() {
        if (!listenerEnabled()) {
            if (prefs.getString("lastTitle", null) == null) {
                musicTitle.text = "Enable music card"
                musicArtist.text = "Tap to allow notification access"
            }
            return
        }
        try {
            val m = getSystemService(MediaSessionManager::class.java)
            m.addOnActiveSessionsChangedListener(sessionsCb, listenerName)
            bind(m.getActiveSessions(listenerName))
        } catch (_: SecurityException) {}
    }

    private fun bind(list: List<MediaController>?) {
        val allowed = prefs.getStringSet("musicApps", emptySet())!!
        ctrl?.unregisterCallback(mediaCb)
        ctrl = list?.firstOrNull { allowed.isEmpty() || it.packageName in allowed }
        ctrl?.registerCallback(mediaCb)
        renderMusic()
    }

    private fun renderMusic() {
        val md = ctrl?.metadata
        val t = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
        val artFile = File(filesDir, "last_art.png")
        if (t != null) {
            val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
            val art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            if (prefs.getString("lastTitle", null) != t || !artFile.exists()) {
                prefs.edit().putString("lastTitle", t).putString("lastArtist", artist).putString("lastPkg", ctrl?.packageName).apply()
                if (art != null) {
                    Thread {
                        try {
                            Bitmap.createScaledBitmap(art, 256, maxOf(1, 256 * art.height / art.width), true).let { b ->
                                artFile.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                            }
                        } catch (_: Exception) {}
                    }.start()
                } else {
                    artFile.delete()
                }
            }
            musicTitle.text = t
            musicArtist.text = artist
            if (art != null) musicArt.setImageBitmap(art) else musicArt.setImageDrawable(ctrl?.packageName?.let { icon(it) })
        } else {
            musicTitle.text = prefs.getString("lastTitle", null) ?: "Nothing playing"
            musicArtist.text = prefs.getString("lastArtist", "") ?: ""
            val last = if (artFile.exists()) BitmapFactory.decodeFile(artFile.path) else null
            if (last != null) musicArt.setImageBitmap(last) else musicArt.setImageDrawable(prefs.getString("lastPkg", null)?.let { icon(it) })
        }
        val playing = ctrl?.playbackState?.state == PlaybackState.STATE_PLAYING
        playGlyph.setKind(if (playing) 3 else 2)
        eq.visibility = if (t != null || prefs.getString("lastTitle", null) != null) View.VISIBLE else View.GONE
        eq.playing = playing
    }

    private fun mediaKey(code: Int) {
        val am = getSystemService(AudioManager::class.java)
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun skip(forward: Boolean) {
        val c = ctrl
        if (c != null) {
            if (forward) c.transportControls.skipToNext() else c.transportControls.skipToPrevious()
        } else {
            mediaKey(if (forward) KeyEvent.KEYCODE_MEDIA_NEXT else KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        }
    }

    private fun onMusicCard() {
        if (!listenerEnabled() && prefs.getString("lastPkg", null) == null) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            Toast.makeText(this, "If it says the setting is unavailable: Settings > Apps > Lite Home > \u22EE > Allow restricted settings", Toast.LENGTH_LONG).show()
            return
        }
        (ctrl?.packageName ?: prefs.getString("lastPkg", null))?.let { launch(it) }
    }

    private fun onMusicTap() {
        val c = ctrl
        if (c == null) {
            mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
            return
        }
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
    }
}
