package com.lite.launcher

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

// Wallpaper loading.
// Extension functions on MainActivity; state lives in MainActivity.kt.

internal fun MainActivity.loadWall(): Bitmap? {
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

internal fun MainActivity.reloadWall() {
    Thread {
        val b = loadWall()
        runOnUiThread {
            wallBmp = b
            clockView.setImages(b)
            if (b != null) window.setBackgroundDrawable(WallDrawable(b))
        }
    }.start()
}
