package com.example.engine

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger

sealed interface DirectSmsResult {
    data object Sent : DirectSmsResult
    data object PermissionDenied : DirectSmsResult
    data class Failed(val reason: String) : DirectSmsResult
}

object DirectSmsSender {

    private val requestCodeCounter = AtomicInteger(50_000)

    fun hasSmsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun sendSmsAndAwaitResult(
        context: Context,
        phoneNumber: String,
        messageBody: String,
        subscriptionId: Int? = null,
        timeoutMillis: Long = 25_000L,
    ): DirectSmsResult {
        if (!hasSmsPermission(context)) {
            return DirectSmsResult.PermissionDenied
        }

        val smsManager = resolveSmsManager(context, subscriptionId)
            ?: return DirectSmsResult.Failed("سرویس پیامک برای سیم‌کارت انتخاب‌شده در دسترس نیست.")

        val parts = runCatching { smsManager.divideMessage(messageBody) }.getOrNull()
        if (parts.isNullOrEmpty()) {
            return DirectSmsResult.Failed("متن پیامک قابل ارسال نیست.")
        }

        val totalParts = parts.size
        val uniqueBatchId = requestCodeCounter.incrementAndGet()
        val action = "${context.packageName}.SMS_SENT_$uniqueBatchId"

        val deferredResult = CompletableDeferred<DirectSmsResult>()
        val completedParts = AtomicInteger(0)
        var firstFailureReason: String? = null

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val code = resultCode
                if (code != Activity.RESULT_OK && firstFailureReason == null) {
                    firstFailureReason = mapSmsErrorCode(code)
                }
                val done = completedParts.incrementAndGet()
                if (done >= totalParts && !deferredResult.isCompleted) {
                    val failure = firstFailureReason
                    deferredResult.complete(
                        if (failure == null) DirectSmsResult.Sent else DirectSmsResult.Failed(failure),
                    )
                }
            }
        }

        val filter = IntentFilter(action)
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        try {
            val sentIntents = ArrayList<PendingIntent>(totalParts)
            for (partIndex in 0 until totalParts) {
                val sentIntent = Intent(action).apply {
                    setPackage(context.packageName)
                    putExtra("part_index", partIndex)
                }
                val piFlags = PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    uniqueBatchId * 100 + partIndex,
                    sentIntent,
                    piFlags,
                )
                sentIntents.add(pendingIntent)
            }

            val sendStartedAtMillis = System.currentTimeMillis()
            if (totalParts == 1) {
                smsManager.sendTextMessage(phoneNumber, null, parts[0], sentIntents[0], null)
            } else {
                smsManager.sendMultipartTextMessage(phoneNumber, null, parts, sentIntents, null)
            }

            val result = withTimeoutOrNull(timeoutMillis) {
                deferredResult.await()
            }
            if (DefaultSmsRoleHelper.isDefaultSmsApp(context)) {
                cleanupSentEntryIfInserted(context, messageBody, sendStartedAtMillis)
            }
            return result ?: DirectSmsResult.Failed("پاسخ وضعیت ارسال از شبکه مخابراتی دریافت نشد.")
        } catch (_: SecurityException) {
            return DirectSmsResult.PermissionDenied
        } catch (e: IllegalArgumentException) {
            return DirectSmsResult.Failed(e.localizedMessage ?: "شماره یا متن پیامک نامعتبر است.")
        } catch (t: Throwable) {
            return DirectSmsResult.Failed(t.localizedMessage ?: "خطا در ارسال پیامک.")
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    private fun cleanupSentEntryIfInserted(
        context: Context,
        messageBody: String,
        sendStartedAtMillis: Long,
    ) {
        runCatching {
            val minTimestamp = (sendStartedAtMillis - 5_000L).toString()
            val selection = "${Telephony.Sms.BODY} = ? AND ${Telephony.Sms.DATE} >= ? AND " +
                "${Telephony.Sms.TYPE} IN (${Telephony.Sms.MESSAGE_TYPE_SENT}, ${Telephony.Sms.MESSAGE_TYPE_OUTBOX})"
            context.contentResolver.delete(
                Telephony.Sms.CONTENT_URI,
                selection,
                arrayOf(messageBody, minTimestamp),
            )
        }
    }

    private fun resolveSmsManager(context: Context, subscriptionId: Int?): SmsManager? {
        if (subscriptionId != null && subscriptionId > 0) {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)?.createForSubscriptionId(subscriptionId)
                    ?: @Suppress("DEPRECATION") SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
            }
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
                ?: @Suppress("DEPRECATION") SmsManager.getDefault()
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
    }

    private fun mapSmsErrorCode(code: Int): String {
        return when (code) {
            SmsManager.RESULT_ERROR_NO_SERVICE -> "عدم آنتن‌دهی یا نبود سرویس مخابراتی"
            SmsManager.RESULT_ERROR_RADIO_OFF -> "آنتن سیم‌کارت خاموش است (حالت پرواز)"
            SmsManager.RESULT_ERROR_NULL_PDU -> "خطای فرمت پیامک (Null PDU)"
            SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "سقف مجاز ارسال پیامک دستگاه یا اپراتور پر شده است"
            SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED,
            SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED -> "ارسال به این سرشماره مجاز نیست"
            SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "خطای عمومی شبکه یا نبود اعتبار سیم‌کارت"
            else -> "خطای ارسال پیامک (کد $code)"
        }
    }
}
