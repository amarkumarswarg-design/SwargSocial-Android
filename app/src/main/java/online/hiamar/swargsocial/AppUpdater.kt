package online.hiamar.swargsocial

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

object AppUpdater {

    private var checkedThisSession = false

    fun checkForUpdates(activity: AppCompatActivity, manual: Boolean = false) {
        val repo = BuildConfig.GITHUB_REPO
        if (repo.isBlank()) {
            if (manual) {
                Toast.makeText(activity, "Auto-updater will activate after GitHub Release build.", Toast.LENGTH_SHORT).show()
            }
            return
        }
        if (checkedThisSession && !manual) return
        checkedThisSession = true

        thread {
            try {
                val url = URL("https://api.github.com/repos/$repo/releases/latest")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "SwargSocial-Android")
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                if (conn.responseCode != 200) return@thread
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val tag = json.optString("tag_name", "").removePrefix("v").trim()
                val notes = json.optString("body", "New improvements and fixes are ready.")
                val assets = json.optJSONArray("assets")
                var apkUrl = ""
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        val name = a.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = a.optString("browser_download_url", "")
                            break
                        }
                    }
                }

                if (tag.isNotBlank() && apkUrl.isNotBlank() && isNewerVersion(tag, BuildConfig.VERSION_NAME)) {
                    Handler(Looper.getMainLooper()).post {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            showUpdateDialog(activity, tag, notes, apkUrl)
                        }
                    }
                } else if (manual) {
                    Handler(Looper.getMainLooper()).post {
                        Toast.makeText(activity, "You are on the latest Swarg Social (v${BuildConfig.VERSION_NAME})!", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (_: Exception) {}
        }
    }

    private fun isNewerVersion(remote: String, local: String): Boolean {
        val r = remote.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val l = local.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val max = maxOf(r.size, l.size)
        for (i in 0 until max) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    private fun showUpdateDialog(activity: AppCompatActivity, version: String, notes: String, apkUrl: String) {
        AlertDialog.Builder(activity)
            .setTitle("Swarg Social v$version Available")
            .setMessage(notes.take(400))
            .setPositiveButton("Update Now") { _, _ ->
                downloadAndInstallApk(activity, version, apkUrl)
            }
            .setNegativeButton("Later", null)
            .show()
    }

    private fun downloadAndInstallApk(activity: AppCompatActivity, version: String, apkUrl: String) {
        try {
            val fileName = "SwargSocial-v$version.apk"
            val outFile = File(activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
            if (outFile.exists()) outFile.delete()

            val dm = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val req = DownloadManager.Request(Uri.parse(apkUrl))
                .setTitle("Downloading Swarg Social v$version")
                .setDescription("Official update")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationUri(Uri.fromFile(outFile))

            val downloadId = dm.enqueue(req)
            Toast.makeText(activity, "Downloading update...", Toast.LENGTH_SHORT).show()

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) ?: -1L
                    if (id == downloadId) {
                        try { activity.unregisterReceiver(this) } catch (_: Exception) {}
                        installApkFile(activity, outFile)
                    }
                }
            }
            val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activity.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                activity.registerReceiver(receiver, filter)
            }
        } catch (e: Exception) {
            Toast.makeText(activity, "Update download failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    private fun installApkFile(activity: AppCompatActivity, apkFile: File) {
        try {
            val apkUri = FileProvider.getUriForFile(
                activity,
                "${activity.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(installIntent)
        } catch (e: Exception) {
            Toast.makeText(activity, "Please allow 'Install unknown apps' for Swarg Social.", Toast.LENGTH_LONG).show()
        }
    }
}
