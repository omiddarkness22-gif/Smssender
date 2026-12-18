package com.example.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat

data class SimCardInfo(
    val subscriptionId: Int,
    val slotNumber: Int,
    val displayName: String,
    val carrierName: String,
) {
    val label: String
        get() {
            val carrier = carrierName.ifBlank { displayName }.ifBlank { "اپراتور ناشناس" }
            return "سیم‌کارت $slotNumber ($carrier)"
        }
}

object SimCardHelper {

    fun hasReadPhoneStatePermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE,
        ) == PackageManager.PERMISSION_GRANTED
    }

    @Suppress("MissingPermission")
    fun getActiveSimCards(context: Context): List<SimCardInfo> {
        if (!hasReadPhoneStatePermission(context)) return emptyList()
        return runCatching {
            val manager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                context.getSystemService(SubscriptionManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SubscriptionManager.from(context)
            } ?: return emptyList()

            val list: List<SubscriptionInfo> = manager.activeSubscriptionInfoList.orEmpty()
            list.sortedBy { it.simSlotIndex }.map { info ->
                SimCardInfo(
                    subscriptionId = info.subscriptionId,
                    slotNumber = (info.simSlotIndex + 1).coerceAtLeast(1),
                    displayName = info.displayName?.toString().orEmpty(),
                    carrierName = info.carrierName?.toString().orEmpty(),
                )
            }
        }.getOrDefault(emptyList())
    }
}
