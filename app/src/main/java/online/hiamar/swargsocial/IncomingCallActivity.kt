package online.hiamar.swargsocial

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.net.HttpURLConnection
import java.net.URL

class IncomingCallActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            km.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }

        setContentView(R.layout.activity_incoming_call)

        val callerName = intent.getStringExtra(CallRingtoneService.EXTRA_CALLER_NAME) ?: "Swarg Social"
        val callType = intent.getStringExtra(CallRingtoneService.EXTRA_CALL_TYPE) ?: "audio"
        val callId = intent.getStringExtra(CallRingtoneService.EXTRA_CALL_ID) ?: ""
        val username = intent.getStringExtra(CallRingtoneService.EXTRA_CALLER_USERNAME) ?: ""
        val ssn = intent.getStringExtra(CallRingtoneService.EXTRA_CALLER_SSN) ?: ""
        val avatarUrl = intent.getStringExtra(CallRingtoneService.EXTRA_CALLER_AVATAR) ?: ""
        val verified = intent.getBooleanExtra(CallRingtoneService.EXTRA_CALLER_VERIFIED, false)
        val owner = intent.getBooleanExtra(CallRingtoneService.EXTRA_CALLER_OWNER, false)

        val displayTitle = buildString {
            append(callerName)
            if (verified) append(" ✓")
            if (owner) append(" 👑")
        }
        findViewById<TextView>(R.id.tvCallerName).text = displayTitle

        val metaTv = findViewById<TextView>(R.id.tvCallerMeta)
        val metaText = listOfNotNull(
            username.takeIf { it.isNotBlank() }?.let { "@$it" },
            ssn.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
        if (metaText.isNotBlank()) {
            metaTv.text = metaText
            metaTv.visibility = View.VISIBLE
        } else {
            metaTv.visibility = View.GONE
        }

        findViewById<TextView>(R.id.tvCallType).text =
            if (callType.equals("video", ignoreCase = true)) "Swarg Social · Incoming Video Call"
            else "Swarg Social · Incoming Audio Call"

        val avatarView = findViewById<ImageView>(R.id.ivCallerAvatar)
        if (avatarUrl.startsWith("https://") || avatarUrl.startsWith("http://")) {
            loadCircularAvatar(avatarUrl, avatarView)
        }

        findViewById<Button>(R.id.btnAnswer).setOnClickListener {
            CallRingtoneService.stopRinging(this)
            val openApp = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("action", "answer_call")
                putExtra(CallRingtoneService.EXTRA_CALL_ID, callId)
            }
            startActivity(openApp)
            finish()
        }

        findViewById<Button>(R.id.btnDecline).setOnClickListener {
            CallRingtoneService.stopRinging(this)
            finish()
        }
    }

    private fun loadCircularAvatar(urlStr: String, target: ImageView) {
        Thread {
            try {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                conn.connect()
                if (conn.responseCode in 200..299) {
                    val bmp = BitmapFactory.decodeStream(conn.inputStream)
                    if (bmp != null) {
                        val size = minOf(bmp.width, bmp.height)
                        val sq = Bitmap.createBitmap(
                            bmp,
                            (bmp.width - size) / 2,
                            (bmp.height - size) / 2,
                            size,
                            size
                        )
                        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(out)
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            shader = BitmapShader(sq, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                        }
                        val r = size / 2f
                        canvas.drawCircle(r, r, r, paint)
                        runOnUiThread {
                            if (!isFinishing && !isDestroyed) {
                                target.setImageBitmap(out)
                            }
                        }
                    }
                }
                conn.disconnect()
            } catch (_: Exception) {}
        }.start()
    }
}
