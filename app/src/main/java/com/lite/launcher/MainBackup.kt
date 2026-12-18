package com.lite.launcher

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

// Backup and restore.
// Extension functions on MainActivity; state lives in MainActivity.kt.

internal fun MainActivity.backupMenu() {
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

internal fun MainActivity.prefsJson(): JSONObject {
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

internal fun MainActivity.writeBackup(uri: Uri) {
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

internal fun MainActivity.restoreBackup(uri: Uri) {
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
