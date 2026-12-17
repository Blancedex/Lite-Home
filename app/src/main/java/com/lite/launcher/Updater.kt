package com.lite.launcher

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Finds the newest GitHub release, downloads its APK and hands it to Android's installer. */
object Updater {
    const val REPO = "Blancedex/Lite-Home"
    class Info(val version: String, val url: String, val size: Long, val notes: String = "")

    private fun toast(ctx: Context, msg: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(ctx.applicationContext, msg, Toast.LENGTH_LONG).show()
        }
    }

    /** true when [remote] (like "0.25") is newer than [local] ("0.24") */
    fun newer(remote: String, local: String): Boolean {
        val a = remote.trim().removePrefix("v").split('.').map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val b = local.trim().removePrefix("v").split('.').map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) { val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }; if (x != y) return x > y }
        return false
    }

    /** blocking: call from a background thread. Null on any problem (offline, rate limit, no APK). */
    fun fetchLatest(): Info? = try {
        val c = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        c.setRequestProperty("Accept", "application/vnd.github+json"); c.setRequestProperty("User-Agent", "LiteHome")
        if (c.responseCode != 200) null else {
            val j = JSONObject(c.inputStream.bufferedReader().readText())
            val tag = j.getString("tag_name").removePrefix("v")
            val assets = j.getJSONArray("assets")
            var found: Info? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) { found = Info(tag, a.getString("browser_download_url"), a.optLong("size", 0L), j.optString("body", "")); break }
            }
            found
        }
    } catch (_: Exception) { null }

    /** blocking: downloads the APK into the cache, reporting 0..1. Null if it fails. */
    fun download(ctx: Context, info: Info, onProgress: (Float) -> Unit): File? = try {
        val out = File(ctx.cacheDir, "update.apk"); if (out.exists()) out.delete()
        val c = URL(info.url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000; c.readTimeout = 15000; c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "LiteHome")
        val total = if (c.contentLengthLong > 0) c.contentLengthLong else info.size
        c.inputStream.use { ins -> out.outputStream().use { os ->
            val buf = ByteArray(32 * 1024); var done = 0L; var n: Int
            while (ins.read(buf).also { n = it } > 0) { os.write(buf, 0, n); done += n; if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f)) }
        } }
        if (out.length() > 100_000) out else null
    } catch (_: Exception) { null }

    /** Hands the APK to the system installer. Android asks for one confirmation, then replaces the app and keeps its data. */
    fun install(ctx: Context, apk: File) {
        try {
            val pi = ctx.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setSize(apk.length())
            // ColorOS / Android 12+ can drop silent USER_ACTION_NOT_REQUIRED self-updates; always request user confirmation.
            if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
            val id = pi.createSession(params)
            pi.openSession(id).use { s ->
                apk.inputStream().use { ins -> s.openWrite("lite.apk", 0, apk.length()).use { os -> ins.copyTo(os); s.fsync(os) } }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val pending = PendingIntent.getBroadcast(
                    ctx,
                    id,
                    Intent(ctx, InstallReceiver::class.java).setPackage(ctx.packageName),
                    flags
                )
                toast(ctx, "Starting installer…")
                s.commit(pending.intentSender)
            }
        } catch (e: Exception) {
            toast(ctx, "Installer error: ${e.javaClass.simpleName}: ${e.message}")
        }
    }
}

class InstallReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(c: Context, i: Intent) {
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (confirm != null) {
                    try {
                        c.startActivity(confirm)
                    } catch (e: Exception) {
                        Toast.makeText(c, "Could not open installer: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
            PackageInstaller.STATUS_FAILURE,
            PackageInstaller.STATUS_FAILURE_ABORTED,
            PackageInstaller.STATUS_FAILURE_BLOCKED,
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
            PackageInstaller.STATUS_FAILURE_INVALID,
            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                val msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Install failed"
                Toast.makeText(c, "Update failed: $msg", Toast.LENGTH_LONG).show()
            }
        }
    }
}


/** The notification that tells you a new version is out, and the background job that looks for one every few hours. */
object UpdateNotifier {
    private const val CHANNEL = "updates"
    const val ID = 4242

    fun notify(ctx: Context, version: String) {
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java) ?: return
        nm.createNotificationChannel(android.app.NotificationChannel(CHANNEL, "Updates", android.app.NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = android.app.Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Lite Home v$version is ready")
            .setContentText("Open your home screen and tap Install now. Your settings stay.")
            .setContentIntent(open).setAutoCancel(true).build()
        try { nm.notify(ID, n) } catch (_: Exception) {}
    }

    fun clear(ctx: Context) { try { ctx.getSystemService(android.app.NotificationManager::class.java)?.cancel(ID) } catch (_: Exception) {} }

    /** remembers the release and posts the notification once per version */
    fun found(ctx: Context, info: Updater.Info) {
        val p = ctx.getSharedPreferences("home", Context.MODE_PRIVATE)
        p.edit().putString("updVer", info.version).putString("updUrl", info.url).putLong("updSize", info.size).putString("updNotes", info.notes).apply()
        if (p.getString("updNotified", "") != info.version && p.getString("updSkip", "") != info.version) {
            p.edit().putString("updNotified", info.version).apply(); notify(ctx, info.version)
        }
    }
}

class UpdateJob : android.app.job.JobService() {
    override fun onStartJob(params: android.app.job.JobParameters): Boolean {
        Thread {
            val info = Updater.fetchLatest()
            val cur = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "0" } catch (_: Exception) { "0" }
            if (info != null && Updater.newer(info.version, cur)) UpdateNotifier.found(this, info)
            jobFinished(params, false)
        }.start()
        return true
    }
    override fun onStopJob(params: android.app.job.JobParameters) = false
}
