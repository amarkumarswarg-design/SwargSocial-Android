package online.hiamar.swargsocial

import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

object AppUpdater {

    private var checkedThisSession = false

    fun checkForUpdates(activity: AppCompatActivity, manual: Boolean = false) {
        val repo = BuildConfig.GITHUB_REPO
        if (repo.isBlank()) {
            if (manual) {
                Toast.makeText(activity, "Swarg Social v${BuildConfig.VERSION_NAME} is up to date.", Toast.LENGTH_SHORT).show()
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
                val releasePageUrl = json.optString("html_url", "https://github.com/$repo/releases/latest")

                if (tag.isNotBlank() && isNewerVersion(tag, BuildConfig.VERSION_NAME)) {
                    Handler(Looper.getMainLooper()).post {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            showUpdateDialog(activity, tag, notes, releasePageUrl)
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

    private fun showUpdateDialog(activity: AppCompatActivity, version: String, notes: String, releaseUrl: String) {
        AlertDialog.Builder(activity)
            .setTitle("Swarg Social v$version Available")
            .setMessage(notes.take(400))
            .setPositiveButton("Update Now") { _, _ ->
                try {
                    activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(releaseUrl)))
                } catch (_: Exception) {
                    Toast.makeText(activity, "Could not open update page.", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Later", null)
            .show()
    }
}
