package com.lite.launcher

import android.content.Intent
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

// The Google search bar.
// Extension functions on MainActivity; state lives in MainActivity.kt.

internal fun MainActivity.tryStart(vararg intents: Intent) {
    for (i in intents) {
        try { startActivity(i); return } catch (_: Exception) {}
    }
}

internal fun MainActivity.openSearch() = tryStart(
    Intent("com.google.android.googlequicksearchbox.TEXT_ASSIST").setPackage("com.google.android.googlequicksearchbox"),
    Intent(Intent.ACTION_MAIN).setClassName("com.google.android.googlequicksearchbox", "com.google.android.googlequicksearchbox.SearchActivity"),
    Intent(Intent.ACTION_WEB_SEARCH),
    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
)

internal fun MainActivity.buildSearchBar(): LinearLayout {
    val th = IconTheme.load(prefs)
    return LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(22), 0, dp(12), 0)
        background = GlassDrawable(dpf(34f), dpf(1.6f), true, th.rim, th.shine, false)
        addView(GlyphView(self, 6), LinearLayout.LayoutParams(dp(34), dp(34)))
        contentDescription = "Search Google"
        pressable()
        setOnClickListener { openSearch() }
        visibility = if (prefs.getBoolean("search", true)) View.VISIBLE else View.GONE
    }
}

internal fun MainActivity.updateBottom() {
    dock.setPadding(dp(12), dp(8), dp(12), navB + dp(14))
}
