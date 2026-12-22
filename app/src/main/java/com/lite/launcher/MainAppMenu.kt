package com.lite.launcher

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.Settings
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File

// The menu that opens when you hold an app.
// Extension functions on MainActivity; state lives in MainActivity.kt.

internal fun MainActivity.uninstall(key: String) {
    val pkg = key.substringBefore('@')
    val sys = try { (packageManager.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_SYSTEM) != 0 } catch (_: Exception) { false }
    if (sys) {
        Toast.makeText(this, "System apps can't be uninstalled", Toast.LENGTH_SHORT).show()
        return
    }
    try { startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))) } catch (_: Exception) {}
}

internal fun MainActivity.appOptions(pkg: String): LinearLayout {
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
    col.addView(chips(modes.map { it.label }, {
        val currentMode = IconRenderMode.fromId(prefs.getInt("im_$pkg", IconRenderMode.AUTO.id))
        modes.indexOf(currentMode).coerceAtLeast(0)
    }) { i ->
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

/** Fades every drawer entry except the held row, in step with the row's glide; the held row stays fully bright. */
internal fun MainActivity.fadeOthers(keep: View, out: Boolean) {
    keep.alpha = 1f
    drawerCol.alpha = 1f
    for (i in 0 until drawerCol.childCount) {
        val v = drawerCol.getChildAt(i)
        if (v === keep) continue
        v.animate().cancel()
        v.animate()
            .alpha(if (out) 0f else 1f)
            .setStartDelay(0L)
            .setDuration(if (out) 300L else 260L)
            .start()
    }
}

internal fun MainActivity.appMenu(a: AppEntry, row: View) {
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
        fadeOthers(row, out = true)
        row.animate().translationY(dy).setDuration(300).setInterpolator(DecelerateInterpolator(1.6f)).start()
    }, {
        heldRow = null
        row.animate().translationY(0f).setDuration(260).setInterpolator(DecelerateInterpolator(1.4f)).start()
        fadeViews(strip, out = false)
        fadeOthers(row, out = false)
        if (drawerOpen) showFab()
    })
}

internal fun MainActivity.dockAppMenu(slot: Int, pkg: String) {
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

internal fun MainActivity.setHidden(pkg: String, hide: Boolean) {
    val st = HashSet(hiddenSet())
    if (hide) st.add(pkg) else st.remove(pkg)
    prefs.edit().putStringSet("hidden", st).apply()
    loadDrawerData()
    Toast.makeText(this, if (hide) "Hidden. Bring it back from Hidden apps in the home menu" else "Back in the drawer", Toast.LENGTH_LONG).show()
}

internal fun MainActivity.hiddenAppsPicker() = appPicker("Hidden apps", "Ticked apps stay out of the drawer and search", true, hiddenSet().toSet()) {
    prefs.edit().putStringSet("hidden", HashSet(it)).apply()
    loadDrawerData()
}

internal fun MainActivity.renameApp(pkg: String) {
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

internal fun MainActivity.hideHome(hide: Boolean) {
    val vs = listOfNotNull(panel, if (prefs.getBoolean("search", true)) searchBar else null, strip, clockView).toTypedArray()
    fadeViews(*vs, out = hide)
    if (hide) window.decorView.postDelayed({ if (rearrange) vs.forEach { it.visibility = View.INVISIBLE } }, 260)
}
