package online.hiamar.swargsocial

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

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

        findViewById<TextView>(R.id.tvCallerName).text = callerName
        findViewById<TextView>(R.id.tvCallType).text =
            if (callType.equals("video", ignoreCase = true)) "Swarg Social · Incoming Video Call"
            else "Swarg Social · Incoming Audio Call"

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
}
