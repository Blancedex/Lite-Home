package com.lite.launcher

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

class MainActivity : Activity() {
    // Helper so extension functions in other files can write `self` where they used `this@MainActivity`.
    internal val self: MainActivity get() = this
    internal val bottomStackReady: Boolean get() = ::bottomStack.isInitialized
    internal val dndRingReady: Boolean get() = ::dndRing.isInitialized
    internal val drawerColReady: Boolean get() = ::drawerCol.isInitialized
    internal val fabReady: Boolean get() = ::fab.isInitialized
    internal val faceViewsReady: Boolean get() = ::faceViews.isInitialized
    internal val panelReady: Boolean get() = ::panel.isInitialized
    internal val stripReady: Boolean get() = ::strip.isInitialized

    internal lateinit var clockView: DepthClockView
    internal lateinit var battRing: BatteryRing
    internal lateinit var battLabel: TextView
    internal lateinit var battValue: TextView
    internal lateinit var hpValue: TextView
    internal lateinit var musicTitle: TextView
    internal lateinit var musicArtist: TextView
    internal lateinit var musicArt: ImageView
    internal lateinit var playGlyph: GlyphView
    internal lateinit var dock: LinearLayout
    internal lateinit var panel: LinearLayout
    internal lateinit var searchBar: LinearLayout
    internal lateinit var bottomStack: LinearLayout
    internal val prefs by lazy { getSharedPreferences("home", MODE_PRIVATE) }
    internal val listenerName by lazy { ComponentName(this, MediaListener::class.java) }
    internal var ctrl: MediaController? = null
    internal var pendingPkg = ""
    internal lateinit var btRing: BtRing
    internal lateinit var btLabel: TextView
    internal var btGlyphBmp: Bitmap? = null
    internal var btPending: Boolean? = null
    internal var btPendingUntil = 0L
    internal var searchDirty = false
    internal lateinit var rootFl: FrameLayout
    internal var floatWin: View? = null
    internal var floatOpen = false
    internal var floatRestore: (() -> Unit)? = null
    internal var floatIme = false
    internal var floatAbove = false
    internal var floatContent: View? = null
    internal var floatContentH = 0
    internal var heldRow: View? = null
    internal var heldPkg = ""
    internal var hpGlyphBmp: Bitmap? = null
    internal lateinit var homeLayer: FrameLayout
    internal var lastBatt: Intent? = null
    internal var navB = 0
    internal val rightGutterDp = 26 // Reserved margin on the right edge for the A–Z drawer strip
    internal lateinit var strip: DrawerStrip
    internal lateinit var scrim: View
    internal lateinit var searchDim: View
    internal lateinit var dragBlock: LinearLayout
    internal var blockTop = 0
    internal var savedScroll = 0
    internal var contentMode = DrawerMode.APP_LIST
    internal var listBuilt = false
    internal var wasOpen = false
    internal lateinit var drawerList: FrameLayout
    internal lateinit var drawerScroll: ScrollView
    internal lateinit var drawerCol: LinearLayout
    internal lateinit var fab: FrameLayout
    internal lateinit var searchPill: LinearLayout
    internal lateinit var searchEdit: EditText
    internal var drawerOpen = false
    internal var searching = false
    internal var imeSeen = false
    internal var imeB = 0
    internal var topB = 0
    internal var curFx = 0f
    internal var fxAnim: ValueAnimator? = null
    internal var groups: Map<String, List<AppEntry>> = emptyMap()
    internal var keys: List<String> = emptyList()
    internal var drawerApps: List<AppEntry> = emptyList()
    internal val heads = HashMap<String, View>()
    internal lateinit var flashRing: BtRing
    internal lateinit var flashValue: TextView
    internal lateinit var dndRing: BtRing
    internal lateinit var dndValue: TextView
    internal var torchOn = false
    internal var torchId: String? = null
    internal var allApps: List<AppEntry> = emptyList()
    internal var newApps: Set<String> = emptySet()
    internal lateinit var eq: EqView
    internal var rearrange = false
    internal var donePill: View? = null
    internal val wiggles = ArrayList<ObjectAnimator>()
    internal var autoRun: Runnable? = null
    internal val clockTypefaces: Map<ClockFont, Typeface> by lazy {
        ClockFont.entries.associateWith { font ->
            if (font.assetName == null) Typeface.create("sans-serif-condensed", Typeface.BOLD)
            else loadBundledFont(font.assetName)
        }
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    internal fun <T : View> T.pressable(): T {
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
    internal fun View.hold(action: () -> Unit) {
        setOnLongClickListener {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING)
            action()
            true
        }
    }
    // Safety net: several animations fade the A-Z strip out and back in. If two of them overlap, the strip can be left
    // hidden until a menu is opened and closed. When the home screen has been idle for a moment, put it back.
    internal val healStripRun = Runnable {
        if (!::strip.isInitialized || !started) return@Runnable
        val idle = !floatOpen && !searching && !rearrange && setup == null && !pendingRipple &&
            !returnWave.running && !revealing && !drawerOpen
        if (idle && (strip.visibility != View.VISIBLE || strip.alpha < 1f)) {
            strip.animate().cancel()
            strip.visibility = View.VISIBLE
            strip.alpha = 1f
        }
    }
    internal lateinit var flipA: FlipCard
    internal lateinit var flipB: FlipCard
    internal lateinit var faceViews: Map<CardFace, View>
    internal var appsLoadedAt = 0L
    internal var scanning = false
    internal var profileReport = ""
    internal var appsDirty = true
    internal var lastScanMs = 0L
    internal var lastStartMs = 0L
    internal var lastFrameMs = 0L
    internal var started = false
    internal var lateRegistered = false
    internal var lastKeys: List<String> = emptyList()
    internal val origLabels = java.util.concurrent.ConcurrentHashMap<String, String>()
    internal val dockSlotViews = ArrayList<FrameLayout>()
    internal var dockPager: DockPager? = null
    internal var dockChanged: (() -> Unit)? = null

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
        val pkgFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(pkgRx, pkgFilter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(pkgRx, pkgFilter)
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

        flipA = battFlip
        flipB = hpFlip
        faceViews = mapOf(
            CardFace.BATTERY to battCard,
            CardFace.FLASHLIGHT to flashCard,
            CardFace.BLUETOOTH to hpCard,
            CardFace.DND to dndCard
        )
        CardFace.sanitize(prefs) { c, sd -> faceKey(c, sd) }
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
        scheduleScan(true)
        if (prefs.getBoolean("setupDone", false)) {
            if (!askPermissions()) maybeAskDefault()
        }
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
    internal var stripRetries = 0
    internal var prebuildQueued = false
    internal var pillAnim: ValueAnimator? = null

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
    internal val tickRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) = clockView.invalidate() }
    internal val pkgRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { appsDirty = true; scheduleScan(true); renderDock() } }
    internal val pwrRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { lastBatt?.let { showBattery(it) } } }
    internal val btRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) = refreshHeadphones() }
    internal val battRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { i?.let { showBattery(it) } } }
    internal val dndRx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) = showDnd() }
    internal val torchCb = object : CameraManager.TorchCallback() {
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
    internal var setup: SetupFlow? = null
    internal var permPending: (() -> Boolean)? = null
    internal var restrictedHint = false
    internal var wallBmp: Bitmap? = null
    internal var updInfo: Updater.Info? = null
    internal var updChecked = 0L
    internal var updView: View? = null
    internal lateinit var updateBanner: LinearLayout
    internal lateinit var updTitle: TextView
    internal lateinit var updSub: TextView
    internal var bannerShown = false
    internal var bannerAnim: ValueAnimator? = null
    internal val updLoop = object : Runnable {
        override fun run() {
            if (started) {
                checkUpdate()
                window.decorView.postDelayed(this, 15 * 60_000L)
            }
        }
    }
    internal var revealing = false
    internal var revealTries = 0
    internal var revealVersion = ""
    internal var reveal: UpdateReveal? = null
    internal var rippleItems: List<View> = emptyList()
    internal val returnWave by lazy { ReturnWave(this, clockView) { rectIn(it) } }
    internal var pendingRipple = false
    internal var rippleFallback: Runnable? = null
    internal var lastLaunched: String? = null

    @Suppress("DEPRECATION")
    
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && pendingRipple) runRipple()
        if (hasFocus && started) { checkUpdate(); healStripSoon() }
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
            for (r in arrayOf(btRx, battRx, pwrRx, dndRx)) {
                try { unregisterReceiver(r) } catch (_: Exception) {}
            }
            try { getSystemService(CameraManager::class.java)?.unregisterTorchCallback(torchCb) } catch (_: Exception) {}
        }
        ctrl?.unregisterCallback(mediaCb)
        ctrl = null
        try { getSystemService(MediaSessionManager::class.java).removeOnActiveSessionsChangedListener(sessionsCb) } catch (_: Exception) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(pkgRx) } catch (_: Exception) {}
    }

    override fun onNewIntent(i: Intent?) {
        super.onNewIntent(i)
                val status = i?.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, -999) ?: -999
        if (status == android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = i?.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    startActivity(confirm)
                } catch (e: Exception) {
                    Toast.makeText(this, "Could not open installer: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            return
        } else if (status != -999 && status != android.content.pm.PackageInstaller.STATUS_SUCCESS) {
            val msg = i?.getStringExtra(android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Install failed ($status)"
            Toast.makeText(this, "Update failed: $msg", Toast.LENGTH_LONG).show()
            return
        }
        
        endRearrange()
        closeDrawer()
        closeFloat()
        clockView.invalidate()
    }

    override fun onRequestPermissionsResult(r: Int, p: Array<out String>, g: IntArray) {
        refreshHeadphones()
        if (setup == null && prefs.getBoolean("setupDone", false)) maybeAskDefault() else setup?.reloadControls()
    }
    internal val skipKeys = setOf("askedBatt", "askedDefault", "lastTitle", "lastArtist", "lastPkg", "seen", "seenInit", "setupDone", "setupIdx")
    internal val mediaCb = object : MediaController.Callback() {
        override fun onMetadataChanged(m: MediaMetadata?) = renderMusic()
        override fun onPlaybackStateChanged(s: PlaybackState?) = renderMusic()
    }
    internal val sessionsCb = MediaSessionManager.OnActiveSessionsChangedListener { bind(it) }
}
