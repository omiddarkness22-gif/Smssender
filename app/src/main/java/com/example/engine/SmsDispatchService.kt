package com.example.engine

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.PayamBanApp
import com.example.R
import com.example.data.importer.PhoneUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class SmsDispatchService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                CampaignDispatchEngine.pause()
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
            ACTION_SEND_NOW -> {
                CampaignDispatchEngine.sendNowSkippingCountdown()
                return START_STICKY
            }
            ACTION_START, null -> {
                val campaignId = intent?.getLongExtra(EXTRA_CAMPAIGN_ID, -1L) ?: -1L
                val ignoreWindow = intent?.getBooleanExtra(EXTRA_IGNORE_WINDOW, false) ?: false

                val initialNotification = buildProgressNotification(CampaignDispatchEngine.queueState.value)
                startForegroundCompat(initialNotification)

                if (campaignId > 0L) {
                    CampaignDispatchEngine.startOrResume(campaignId, ignoreWindow)
                }

                observeEngineState()
                return START_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun observeEngineState() {
        observerJob?.cancel()
        observerJob = serviceScope.launch {
            CampaignDispatchEngine.queueState.collect { state ->
                when (state.phase) {
                    QueuePhase.COUNTDOWN,
                    QueuePhase.SENDING,
                    QueuePhase.COOLDOWN,
                    QueuePhase.WAITING_WINDOW -> {
                        val notification = buildProgressNotification(state)
                        val manager = getSystemService(NotificationManager::class.java)
                        manager.notify(NOTIFICATION_ID, notification)
                    }
                    QueuePhase.COMPLETED -> {
                        postCompletionNotification(state)
                        stopForegroundAndSelf()
                    }
                    QueuePhase.PAUSED,
                    QueuePhase.IDLE -> {
                        stopForegroundAndSelf()
                    }
                }
            }
        }
    }

    private fun buildProgressNotification(state: QueueUiState): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (state.activeCampaignId != null) {
                putExtra(ScheduledCampaignWorker.EXTRA_OPEN_QUEUE_CAMPAIGN_ID, state.activeCampaignId)
            }
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val pauseIntent = Intent(this, SmsDispatchService::class.java).apply {
            action = ACTION_PAUSE
        }
        val pausePendingIntent = PendingIntent.getService(
            this,
            102,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = state.campaignTitle.ifBlank { "صف ارسال خودکار پیامک" }
        val progressText = if (state.totalInCampaign > 0) {
            "${PhoneUtils.formatPersianDigits(state.processedInCampaign)} از ${PhoneUtils.formatPersianDigits(state.totalInCampaign)}"
        } else {
            "در حال آماده‌سازی"
        }

        val detailText = when (state.phase) {
            QueuePhase.SENDING -> "در حال ارسال به ${state.currentRecipient?.phoneNumber.orEmpty()} ($progressText)"
            QueuePhase.COUNTDOWN -> "ارسال بعدی تا ${PhoneUtils.formatPersianDigits(state.countdownSeconds)} ثانیه دیگر ($progressText)"
            QueuePhase.COOLDOWN -> "استراحت بین دسته‌ها (${PhoneUtils.formatPersianDigits(state.countdownSeconds)} ثانیه) • $progressText"
            QueuePhase.WAITING_WINDOW -> "در انتظار بازه ساعتی مجاز ($progressText)"
            else -> progressText
        }

        val builder = NotificationCompat.Builder(this, PayamBanApp.CHANNEL_DISPATCH_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(detailText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "توقف موقت", pausePendingIntent)

        if (state.totalInCampaign > 0) {
            builder.setProgress(state.totalInCampaign, state.processedInCampaign, false)
        }
        return builder.build()
    }

    private fun postCompletionNotification(state: QueueUiState) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            103,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(this, PayamBanApp.CHANNEL_SCHEDULE_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("ارسال کمپین «${state.campaignTitle}» تکمیل شد")
            .setContentText(
                "${PhoneUtils.formatPersianDigits(state.sentInCampaign)} موفق • ${PhoneUtils.formatPersianDigits(state.failedInCampaign)} ناموفق",
            )
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(contentPendingIntent)
            .build()

        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(COMPLETION_NOTIFICATION_ID, notification)
    }

    private fun stopForegroundAndSelf() {
        observerJob?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 4001
        private const val COMPLETION_NOTIFICATION_ID = 4002

        const val ACTION_START = "com.example.engine.ACTION_START"
        const val ACTION_PAUSE = "com.example.engine.ACTION_PAUSE"
        const val ACTION_SEND_NOW = "com.example.engine.ACTION_SEND_NOW"
        const val EXTRA_CAMPAIGN_ID = "extra_campaign_id"
        const val EXTRA_IGNORE_WINDOW = "extra_ignore_window"

        fun startDispatch(context: Context, campaignId: Long, ignoreWindowOnce: Boolean = false) {
            val intent = Intent(context, SmsDispatchService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_CAMPAIGN_ID, campaignId)
                putExtra(EXTRA_IGNORE_WINDOW, ignoreWindowOnce)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pauseDispatch(context: Context) {
            val intent = Intent(context, SmsDispatchService::class.java).apply {
                action = ACTION_PAUSE
            }
            context.startService(intent)
        }
    }
}
