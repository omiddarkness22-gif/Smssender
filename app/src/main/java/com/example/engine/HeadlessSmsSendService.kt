package com.example.engine

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.TelephonyManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Required by Android framework for Default SMS App (ROLE_SMS) eligibility.
 * Handles quick-reply SMS requests sent via RESPOND_VIA_MESSAGE.
 */
class HeadlessSmsSendService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == TelephonyManager.ACTION_RESPOND_VIA_MESSAGE) {
            val recipient = intent.data?.schemeSpecificPart
                ?.substringBefore('?')
                ?.trim()
                .orEmpty()
            val message = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            if (recipient.isNotBlank() && message.isNotBlank()) {
                serviceScope.launch {
                    runCatching {
                        DirectSmsSender.sendSmsAndAwaitResult(
                            context = applicationContext,
                            phoneNumber = recipient,
                            messageBody = message,
                        )
                    }
                    stopSelf(startId)
                }
                return START_NOT_STICKY
            }
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
