package com.lite.launcher

import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

// Update check, install and banner.
// Extension functions on MainActivity; state lives in MainActivity.kt.

internal fun MainActivity.buildUpdateBanner(): View {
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
        addView(MenuGlyph(self, 15, Color.WHITE), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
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
            Toast.makeText(self, "I'll remind you tomorrow", Toast.LENGTH_SHORT).show()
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
            intArrayOf(Color.argb(236, 30, 30, 34), Color.argb(236, 14, 14, 18))
        ).apply {
            cornerRadius = dpf(28f)
            setStroke(dp(1), Color.argb(90, 255, 255, 255))
        }
        addView(LinearLayout(self).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(badge, LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(14) })
            addView(column(updTitle, updSub).apply { setPadding(0, 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        })
        addView(LinearLayout(self).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
            addView(see)
            addView(later)
            addView(install)
        })
        setOnLongClickListener {
            updInfo?.let { prefs.edit().putString("updSkip", it.version).apply() }
            hideBanner()
            Toast.makeText(self, "Skipping this version", Toast.LENGTH_SHORT).show()
            true
        }
        layoutParams = LinearLayout.LayoutParams(-1, 0).apply { bottomMargin = 0 }
    }
    return updateBanner
}

internal fun MainActivity.bannerFullHeight(): Int {
    updateBanner.measure(
        View.MeasureSpec.makeMeasureSpec(resources.displayMetrics.widthPixels - dp(16 + 16 + 26), View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
    )
    return updateBanner.measuredHeight
}

internal fun MainActivity.showBanner() {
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

internal fun MainActivity.hideBanner() {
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
