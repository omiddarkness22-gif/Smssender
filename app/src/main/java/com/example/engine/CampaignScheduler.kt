package com.example.engine

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.PayamBanApp
import com.example.R
import com.example.data.importer.PhoneUtils
import com.example.data.local.CampaignStatus
import java.util.concurrent.TimeUnit

class ScheduledCampaignWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val campaignId = inputData.getLong(KEY_CAMPAIGN_ID, -1L)
        if (campaignId <= 0L) return Result.failure()

        val app = applicationContext as? PayamBanApp ?: return Result.failure()
        val repo = app.repository
        val campaign = repo.getCampaign(campaignId) ?: return Result.success()

        if (campaign.status != CampaignStatus.SCHEDULED) {
            return Result.success()
        }

        val pendingCount = repo.getPendingCount(campaignId)
        if (pendingCount == 0) {
            repo.setCampaignStatus(campaignId, CampaignStatus.COMPLETED)
            return Result.success()
        }

        if (!DirectSmsSender.hasSmsPermission(applicationContext)) {
            repo.setCampaignStatus(campaignId, CampaignStatus.PAUSED)
            postNoticeNotification(
                campaignId = campaign.id,
                title = "زمان ارسال «${campaign.title}» فرا رسید",
                body = "برای ارسال خودکار در پس‌زمینه، برنامه را باز کرده و مجوز پیامک بدهید.",
            )
            return Result.success()
        }

        // Promote worker to foreground so background scheduled dispatch runs reliably even with screen off
        runCatching {
            setForeground(createForegroundInfo(campaign.id, campaign.title, pendingCount))
        }

        CampaignDispatchEngine.runScheduledCampaignInWorker(campaignId)
        return Result.success()
    }

    private fun createForegroundInfo(campaignId: Long, title: String, pendingCount: Int): ForegroundInfo {
        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_QUEUE_CAMPAIGN_ID, campaignId)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            campaignId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(applicationContext, PayamBanApp.CHANNEL_DISPATCH_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("ارسال زمان‌بندی‌شده: $title")
            .setContentText("در حال ارسال خودکار ${PhoneUtils.formatPersianDigits(pendingCount)} پیامک در پس‌زمینه...")
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                WORKER_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(WORKER_NOTIFICATION_ID, notification)
        }
    }

    private fun postNoticeNotification(campaignId: Long, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_QUEUE_CAMPAIGN_ID, campaignId)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            campaignId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(applicationContext, PayamBanApp.CHANNEL_SCHEDULE_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.notify(campaignId.toInt() + 1000, notification)
    }

    companion object {
        private const val WORKER_NOTIFICATION_ID = 4009
        const val KEY_CAMPAIGN_ID = "campaign_id"
        const val EXTRA_OPEN_QUEUE_CAMPAIGN_ID = "extra_open_queue_campaign_id"
    }
}

object CampaignScheduler {

    private fun uniqueWorkName(campaignId: Long): String = "campaign_schedule_$campaignId"

    fun scheduleCampaignStart(
        context: Context,
        campaignId: Long,
        targetTimeMillis: Long,
    ) {
        val delayMillis = (targetTimeMillis - System.currentTimeMillis()).coerceAtLeast(1_000L)
        val data = Data.Builder()
            .putLong(ScheduledCampaignWorker.KEY_CAMPAIGN_ID, campaignId)
            .build()

        val request = OneTimeWorkRequestBuilder<ScheduledCampaignWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueWorkName(campaignId),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun cancelSchedule(context: Context, campaignId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(campaignId))
    }
}
