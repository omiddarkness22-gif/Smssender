package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.data.local.AppDatabase
import com.example.data.repository.CampaignRepository
import com.example.engine.CampaignDispatchEngine

class PayamBanApp : Application() {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val repository: CampaignRepository by lazy { CampaignRepository(database.campaignDao()) }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        CampaignDispatchEngine.init(this, repository)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val scheduleChannel = NotificationChannel(
                CHANNEL_SCHEDULE_ID,
                getString(R.string.notification_channel_schedule),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = getString(R.string.notification_channel_schedule_desc)
            }
            val dispatchChannel = NotificationChannel(
                CHANNEL_DISPATCH_ID,
                getString(R.string.notification_channel_dispatch),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_dispatch_desc)
            }
            val incomingSmsChannel = NotificationChannel(
                CHANNEL_INCOMING_SMS_ID,
                getString(R.string.notification_channel_incoming_sms),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = getString(R.string.notification_channel_incoming_sms_desc)
            }
            manager.createNotificationChannel(scheduleChannel)
            manager.createNotificationChannel(dispatchChannel)
            manager.createNotificationChannel(incomingSmsChannel)
        }
    }

    companion object {
        const val CHANNEL_SCHEDULE_ID = "payamban_schedule_channel"
        const val CHANNEL_DISPATCH_ID = "payamban_dispatch_channel"
        const val CHANNEL_INCOMING_SMS_ID = "payamban_incoming_sms_channel"
    }
}
