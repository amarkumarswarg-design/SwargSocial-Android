package online.hiamar.swargsocial

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class SwargFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        getSharedPreferences("swarg_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("fcm_token", token)
            .apply()
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val type = data["type"] ?: ""

        when (type) {
            "incoming_call" -> {
                val caller = data["callerName"] ?: data["title"] ?: "Swarg Social Call"
                val callType = data["callType"] ?: "audio"
                val callId = data["callId"] ?: ""
                val username = data["callerUsername"] ?: ""
                val ssn = data["callerSsn"] ?: ""
                val avatar = data["callerAvatar"] ?: ""
                val verified = data["callerVerified"].equals("true", ignoreCase = true)
                val owner = data["callerOwner"].equals("true", ignoreCase = true)
                CallRingtoneService.startRinging(
                    applicationContext, caller, callType, callId,
                    username, ssn, avatar, verified, owner
                )
            }
            "call_ended" -> {
                CallRingtoneService.stopRinging(applicationContext)
            }
            else -> {
                val title = data["title"] ?: message.notification?.title ?: "Swarg Social"
                val body = data["body"] ?: message.notification?.body ?: "New message"
                showChatNotification(title, body)
            }
        }
    }

    private fun showChatNotification(title: String, body: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this, 200, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, SwargApplication.CHANNEL_MESSAGES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify((System.currentTimeMillis() % 100000).toInt(), notif)
    }
}
