package online.hiamar.swargsocial

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat

class CallRingtoneService : Service() {

    companion object {
        const val ACTION_START_RING = "online.hiamar.swargsocial.START_RING"
        const val ACTION_STOP_RING = "online.hiamar.swargsocial.STOP_RING"
        const val EXTRA_CALLER_NAME = "caller_name"
        const val EXTRA_CALL_TYPE = "call_type"
        const val EXTRA_CALL_ID = "call_id"
        const val EXTRA_CALLER_USERNAME = "caller_username"
        const val EXTRA_CALLER_SSN = "caller_ssn"
        const val EXTRA_CALLER_AVATAR = "caller_avatar"
        const val EXTRA_CALLER_VERIFIED = "caller_verified"
        const val EXTRA_CALLER_OWNER = "caller_owner"
        const val CALL_NOTIFICATION_ID = 9001

        fun startRinging(
            context: Context,
            callerName: String,
            callType: String,
            callId: String,
            callerUsername: String = "",
            callerSsn: String = "",
            callerAvatar: String = "",
            callerVerified: Boolean = false,
            callerOwner: Boolean = false
        ) {
            val intent = Intent(context, CallRingtoneService::class.java).apply {
                action = ACTION_START_RING
                putExtra(EXTRA_CALLER_NAME, callerName)
                putExtra(EXTRA_CALL_TYPE, callType)
                putExtra(EXTRA_CALL_ID, callId)
                putExtra(EXTRA_CALLER_USERNAME, callerUsername)
                putExtra(EXTRA_CALLER_SSN, callerSsn)
                putExtra(EXTRA_CALLER_AVATAR, callerAvatar)
                putExtra(EXTRA_CALLER_VERIFIED, callerVerified)
                putExtra(EXTRA_CALLER_OWNER, callerOwner)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopRinging(context: Context) {
            val intent = Intent(context, CallRingtoneService::class.java).apply {
                action = ACTION_STOP_RING
            }
            context.startService(intent)
        }
    }

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private val timeoutHandler = Handler(Looper.getMainLooper())
    private val stopRunnable = Runnable { stopSelf() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_RING -> {
                stopSoundAndVibration()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START_RING -> {
                val callerName = intent.getStringExtra(EXTRA_CALLER_NAME) ?: "Swarg Social Call"
                val callType = intent.getStringExtra(EXTRA_CALL_TYPE) ?: "audio"
                val callId = intent.getStringExtra(EXTRA_CALL_ID) ?: ""
                val username = intent.getStringExtra(EXTRA_CALLER_USERNAME) ?: ""
                val ssn = intent.getStringExtra(EXTRA_CALLER_SSN) ?: ""
                val avatar = intent.getStringExtra(EXTRA_CALLER_AVATAR) ?: ""
                val verified = intent.getBooleanExtra(EXTRA_CALLER_VERIFIED, false)
                val owner = intent.getBooleanExtra(EXTRA_CALLER_OWNER, false)
                startForeground(
                    CALL_NOTIFICATION_ID,
                    buildCallNotification(callerName, callType, callId, username, ssn, avatar, verified, owner)
                )
                startSoundAndVibration()
                timeoutHandler.removeCallbacks(stopRunnable)
                timeoutHandler.postDelayed(stopRunnable, 35_000L)
            }
        }
        return START_NOT_STICKY
    }

    private fun buildCallNotification(
        callerName: String,
        callType: String,
        callId: String,
        username: String,
        ssn: String,
        avatar: String,
        verified: Boolean,
        owner: Boolean
    ): Notification {
        val fullScreenIntent = Intent(this, IncomingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CALLER_NAME, callerName)
            putExtra(EXTRA_CALL_TYPE, callType)
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_CALLER_USERNAME, username)
            putExtra(EXTRA_CALLER_SSN, ssn)
            putExtra(EXTRA_CALLER_AVATAR, avatar)
            putExtra(EXTRA_CALLER_VERIFIED, verified)
            putExtra(EXTRA_CALLER_OWNER, owner)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this, 100, fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val declineIntent = Intent(this, CallRingtoneService::class.java).apply {
            action = ACTION_STOP_RING
        }
        val declinePendingIntent = PendingIntent.getService(
            this, 101, declineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val answerIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("action", "answer_call")
            putExtra(EXTRA_CALL_ID, callId)
        }
        val answerPendingIntent = PendingIntent.getActivity(
            this, 102, answerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val titleBadges = buildString {
            append(callerName)
            if (verified) append(" ✓")
            if (owner) append(" 👑")
        }
        val baseLabel = if (callType.equals("video", ignoreCase = true)) "Incoming Video Call" else "Incoming Audio Call"
        val meta = listOfNotNull(
            username.takeIf { it.isNotBlank() }?.let { "@$it" },
            ssn.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
        val bodyText = if (meta.isNotBlank()) "$baseLabel · $meta" else baseLabel

        return NotificationCompat.Builder(this, SwargApplication.CHANNEL_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(titleBadges)
            .setContentText(bodyText)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .addAction(0, "Decline", declinePendingIntent)
            .addAction(0, "Answer", answerPendingIntent)
            .build()
    }

    private fun startSoundAndVibration() {
        stopSoundAndVibration()
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ringtone = RingtoneManager.getRingtone(applicationContext, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    isLooping = true
                }
                play()
            }
        } catch (_: Exception) {}

        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 700, 500, 700, 500)
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } catch (_: Exception) {}
    }

    private fun stopSoundAndVibration() {
        timeoutHandler.removeCallbacks(stopRunnable)
        try { ringtone?.stop() } catch (_: Exception) {}
        ringtone = null
        try { vibrator?.cancel() } catch (_: Exception) {}
        vibrator = null
    }

    override fun onDestroy() {
        stopSoundAndVibration()
        super.onDestroy()
    }
}
