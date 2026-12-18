package com.lite.launcher

import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewTreeObserver
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout

// Drawer views: strip, search, open/close, blur.
// Extension functions on MainActivity; state lives in MainActivity.kt.

internal fun MainActivity.layoutStrip() {
    if (!stripReady || !panelReady) return
    val areaTop = topB + dp(130).toFloat()
    var areaBottom = 0f
    if (panel.height > 0) {
        val a = IntArray(2)
        val b = IntArray(2)
        panel.getLocationInWindow(a)
        (strip.parent as View).getLocationInWindow(b)
        areaBottom = (a[1] - b[1] + panel.height).toFloat()
    }
    // Right after a restart this can run before the home screen has its final size. A strip given an empty
    // region draws nothing and nothing would ask again, so try again shortly instead of giving up.
    if (areaBottom - areaTop < dp(100)) {
        if (stripRetries++ < 40) strip.postDelayed({ layoutStrip() }, 100)
        return
    }
    stripRetries = 0
    strip.setRegion(areaTop, areaBottom)
}

internal fun MainActivity.onInsetsForDrawer() {
    if (!fabReady) return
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

internal fun MainActivity.setHomeFx(f: Float) {
    scrim.alpha = (f * 0.6f).coerceAtMost(0.9f)
    scrim.visibility = if (f > 0.01f) View.VISIBLE else View.GONE
    if (Build.VERSION.SDK_INT >= 31) {
        val r = 22f * f
        val fx = if (r > 0.5f) RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP) else null
        homeLayer.setRenderEffect(fx)
    }
}

internal fun MainActivity.animateFx(to: Float) {
    fxAnim?.cancel()
    fxAnim = ValueAnimator.ofFloat(curFx, to).apply {
        duration = 160
        addUpdateListener { curFx = it.animatedValue as Float; setHomeFx(curFx) }
        start()
    }
}

internal fun MainActivity.showDrag(i: Int) {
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
internal fun MainActivity.alignAndShow(key: String) {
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

internal fun MainActivity.showFab() {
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

internal fun MainActivity.hideFab() {
    fab.animate().cancel()
    fab.visibility = View.GONE
}

internal fun MainActivity.closeDrawer() {
    if (!stripReady) return
    if (searching) closeSearch()
    drawerOpen = false
    drawerList.animate().cancel()
    drawerList.visibility = View.GONE
    dragBlock.animate().cancel()
    dragBlock.visibility = View.GONE
    hideFab()
    if (!(listBuilt && contentMode == DrawerMode.APP_LIST)) {
        drawerCol.removeAllViews()
        heads.clear()
        listBuilt = false
        contentMode = DrawerMode.APP_LIST
        schedulePrebuild()
    }
    animateFx(0f)
    healStripSoon()
}

internal fun MainActivity.morphPill(open: Boolean) {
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

internal fun MainActivity.startSearch() {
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

internal fun MainActivity.closeSearch() {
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
    healStripSoon()
}

@android.annotation.SuppressLint("ClickableViewAccessibility")
internal fun MainActivity.buildDrawer(root: FrameLayout) {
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
        addView(GlyphView(self, 8), LinearLayout.LayoutParams(dp(28), dp(28)))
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
        addView(GlyphView(self, 8, Color.BLACK), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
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
            if (allApps.isEmpty() || appsDirty) {
                appsDirty = true
                scheduleScan(true)
            }
            drawerList.animate().cancel()
            if (contentMode != DrawerMode.APP_LIST || !listBuilt) buildList(null)
            if (wasOpen) drawerList.animate().alpha(0f).setDuration(100).start()
            else {
                drawerList.alpha = 0f
                drawerList.visibility = View.VISIBLE
            }
            drawerList.requestLayout()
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
