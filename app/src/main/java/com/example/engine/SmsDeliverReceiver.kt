package com.example.engine

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.PayamBanApp
import com.example.R

/**
 * Required for Android ROLE_SMS eligibility.
 * Preserves incoming SMS (including OTPs) in the system Inbox and shows a notification
 * while PayamBan is temporarily set as the device's Default SMS App.
 */
class SmsDeliverReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return

        val grouped = LinkedHashMap<String, Pair<StringBuilder, Long>>()
        for (sms in messages) {
            val address = sms.displayOriginatingAddress ?: sms.originatingAddress ?: "ناشناس"
            val bodyPart = sms.messageBody ?: ""
            val timestamp = sms.timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
            val entry = grouped[address]
            if (entry == null) {
                grouped[address] = StringBuilder(bodyPart) to timestamp
            } else {
                entry.first.append(bodyPart)
            }
        }

        for ((sender, pair) in grouped) {
            val body = pair.first.toString()
            val timestamp = pair.second
            insertIntoInbox(context, sender, body, timestamp)
            showIncomingNotification(context, sender, body)
        }
    }

    private fun insertIntoInbox(
        context: Context,
        sender: String,
        body: String,
        timestampMillis: Long,
    ) {
        runCatching {
            val values = ContentValues().apply {
                put(Telephony.Sms.Inbox.ADDRESS, sender)
                put(Telephony.Sms.Inbox.BODY, body)
                put(Telephony.Sms.Inbox.DATE, timestampMillis)
                put(Telephony.Sms.Inbox.DATE_SENT, timestampMillis)
                put(Telephony.Sms.Inbox.READ, 0)
                put(Telephony.Sms.Inbox.SEEN, 0)
                put(Telephony.Sms.Inbox.TYPE, Telephony.Sms.MESSAGE_TYPE_INBOX)
            }
            context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
        }
    }

    private fun showIncomingNotification(
        context: Context,
        sender: String,
        body: String,
    ) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            sender.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, PayamBanApp.CHANNEL_INCOMING_SMS_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("پیامک جدید از $sender")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context)
                .notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
        }
    }
}
