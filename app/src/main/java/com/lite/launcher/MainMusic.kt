package com.lite.launcher

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.widget.Toast
import java.io.File

// Music card.
// Extension functions on MainActivity; state lives in MainActivity.kt.

internal fun MainActivity.listenerEnabled() =
    Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true

internal fun MainActivity.chooseMusicApps() = appPicker("Music apps", "Pick none to allow any player", true, prefs.getStringSet("musicApps", emptySet())!!) {
    prefs.edit().putStringSet("musicApps", it).apply()
    refreshMusic()
}

internal fun MainActivity.refreshMusic() {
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

internal fun MainActivity.bind(list: List<MediaController>?) {
    val allowed = prefs.getStringSet("musicApps", emptySet())!!
    ctrl?.unregisterCallback(mediaCb)
    ctrl = list?.firstOrNull { allowed.isEmpty() || it.packageName in allowed }
    ctrl?.registerCallback(mediaCb)
    renderMusic()
}

internal fun MainActivity.renderMusic() {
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

internal fun MainActivity.mediaKey(code: Int) {
    val am = getSystemService(AudioManager::class.java)
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
}

internal fun MainActivity.skip(forward: Boolean) {
    val c = ctrl
    if (c != null) {
        if (forward) c.transportControls.skipToNext() else c.transportControls.skipToPrevious()
    } else {
        mediaKey(if (forward) KeyEvent.KEYCODE_MEDIA_NEXT else KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }
}

internal fun MainActivity.onMusicCard() {
    if (!listenerEnabled() && prefs.getString("lastPkg", null) == null) {
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        Toast.makeText(this, "If it says the setting is unavailable: Settings > Apps > Lite Home > \u22EE > Allow restricted settings", Toast.LENGTH_LONG).show()
        return
    }
    (ctrl?.packageName ?: prefs.getString("lastPkg", null))?.let { launch(it) }
}

internal fun MainActivity.onMusicTap() {
    val c = ctrl
    if (c == null) {
        mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
        return
    }
    if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
}
