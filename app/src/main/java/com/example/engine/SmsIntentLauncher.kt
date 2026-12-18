package com.example.engine

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

sealed interface SmsLaunchResult {
    data object Launched : SmsLaunchResult
    data class Error(val message: String) : SmsLaunchResult
}

object SmsIntentLauncher {

    /**
     * Opens the device's default SMS app pre-filled with recipient phone and body
     * via zero-permission Intent.ACTION_SENDTO (smsto:).
     */
    fun launchSmsComposer(
        context: Context,
        phoneNumber: String,
        messageBody: String,
    ): SmsLaunchResult {
        val smsUri = Uri.parse("smsto:${Uri.encode(phoneNumber)}")
        val intent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
            putExtra("sms_body", messageBody)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            SmsLaunchResult.Launched
        } catch (_: ActivityNotFoundException) {
            SmsLaunchResult.Error("برنامه پیش‌فرض پیامک روی دستگاه یافت نشد.")
        } catch (t: Throwable) {
            SmsLaunchResult.Error(t.localizedMessage ?: "خطا در باز کردن برنامه پیامک.")
        }
    }
}
