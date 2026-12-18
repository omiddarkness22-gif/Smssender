package com.example.engine

import android.content.Context
import com.example.data.importer.PhoneUtils
import com.example.data.local.CampaignEntity
import com.example.data.local.CampaignStatus
import com.example.data.local.RecipientEntity
import com.example.data.local.RecipientStatus
import com.example.data.repository.CampaignRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean

enum class QueuePhase {
    IDLE,
    COUNTDOWN,
    SENDING,
    COOLDOWN,
    WAITING_WINDOW,
    PAUSED,
    COMPLETED,
}

data class QueueUiState(
    val activeCampaignId: Long? = null,
    val campaignTitle: String = "",
    val phase: QueuePhase = QueuePhase.IDLE,
    val countdownSeconds: Int = 0,
    val totalCountdownSeconds: Int = 0,
    val currentRecipient: RecipientEntity? = null,
    val processedInCampaign: Int = 0,
    val totalInCampaign: Int = 0,
    val sentInCampaign: Int = 0,
    val failedInCampaign: Int = 0,
    val dispatchedInBatch: Int = 0,
    val ignoreTimeWindowOnce: Boolean = false,
    val skipWaitSignal: Boolean = false,
    val statusBanner: String? = null,
)

object CampaignDispatchEngine {

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var appContext: Context
    private lateinit var repository: CampaignRepository

    private val _queueState = MutableStateFlow(QueueUiState())
    val queueState: StateFlow<QueueUiState> = _queueState.asStateFlow()

    private var dispatchJob: Job? = null
    private val configReloadRequested = AtomicBoolean(false)

    fun init(context: Context, repo: CampaignRepository) {
        appContext = context.applicationContext
        repository = repo
        engineScope.launch {
            restoreInterruptedQueueIfAny()
        }
    }

    private suspend fun restoreInterruptedQueueIfAny() {
        val running = repository.getRunningCampaign() ?: return
        val nextPending = repository.getNextPendingRecipient(running.id)
        if (nextPending == null) {
            repository.setCampaignStatus(running.id, CampaignStatus.COMPLETED)
        } else {
            repository.setCampaignStatus(running.id, CampaignStatus.PAUSED)
            val all = repository.getRecipientsSnapshot(running.id)
            _queueState.value = QueueUiState(
                activeCampaignId = running.id,
                campaignTitle = running.title,
                phase = QueuePhase.PAUSED,
                currentRecipient = nextPending,
                processedInCampaign = all.count { it.status != RecipientStatus.PENDING },
                totalInCampaign = all.size,
                sentInCampaign = all.count { it.status == RecipientStatus.SENT },
                failedInCampaign = all.count { it.status == RecipientStatus.FAILED },
                statusBanner = "صف ناتمام آماده ادامه دقیقاً از شماره باقی‌مانده است.",
            )
        }
    }

    fun startOrResume(campaignId: Long, ignoreWindowOnce: Boolean = false) {
        if (!DirectSmsSender.hasSmsPermission(appContext)) {
            _queueState.update {
                it.copy(
                    activeCampaignId = campaignId,
                    phase = QueuePhase.PAUSED,
                    statusBanner = "برای ارسال خودکار در پس‌زمینه، مجوز ارسال پیامک (SEND_SMS) لازم است.",
                )
            }
            return
        }

        dispatchJob?.cancel()
        CampaignScheduler.cancelSchedule(appContext, campaignId)

        dispatchJob = engineScope.launch {
            runCampaignLoop(campaignId, ignoreWindowOnce)
        }
    }

    suspend fun runScheduledCampaignInWorker(campaignId: Long) {
        if (!DirectSmsSender.hasSmsPermission(appContext)) {
            repository.setCampaignStatus(campaignId, CampaignStatus.PAUSED)
            _queueState.update {
                it.copy(
                    activeCampaignId = campaignId,
                    phase = QueuePhase.PAUSED,
                    statusBanner = "زمان‌بندی فرا رسید اما مجوز ارسال پیامک داده نشده است.",
                )
            }
            return
        }
        dispatchJob?.cancel()
        val job = engineScope.launch {
            runCampaignLoop(campaignId, ignoreWindowOnce = false)
        }
        dispatchJob = job
        job.join()
    }

    fun pause() {
        dispatchJob?.cancel()
        dispatchJob = null
        val campaignId = _queueState.value.activeCampaignId
        engineScope.launch {
            if (campaignId != null) {
                repository.setCampaignStatus(campaignId, CampaignStatus.PAUSED)
                val nextPending = repository.getNextPendingRecipient(campaignId)
                val snapshot = repository.getRecipientsSnapshot(campaignId)
                _queueState.update {
                    it.copy(
                        phase = QueuePhase.PAUSED,
                        currentRecipient = nextPending,
                        processedInCampaign = snapshot.count { r -> r.status != RecipientStatus.PENDING },
                        totalInCampaign = snapshot.size,
                        sentInCampaign = snapshot.count { r -> r.status == RecipientStatus.SENT },
                        failedInCampaign = snapshot.count { r -> r.status == RecipientStatus.FAILED },
                        countdownSeconds = 0,
                        statusBanner = "ارسال متوقف شد. در ادامه دقیقاً از همین شماره ادامه می‌یابد.",
                    )
                }
            } else {
                _queueState.update { it.copy(phase = QueuePhase.PAUSED) }
            }
        }
    }

    fun sendNowSkippingCountdown() {
        _queueState.update { it.copy(skipWaitSignal = true, ignoreTimeWindowOnce = true) }
    }

    fun notifyLiveConfigUpdated(campaignId: Long) {
        if (_queueState.value.activeCampaignId == campaignId) {
            configReloadRequested.set(true)
        }
    }

    fun clearIfCampaignResetOrDeleted(campaignId: Long) {
        if (_queueState.value.activeCampaignId == campaignId) {
            dispatchJob?.cancel()
            dispatchJob = null
            _queueState.value = QueueUiState()
        }
    }

    private suspend fun runCampaignLoop(campaignId: Long, ignoreWindowOnce: Boolean) {
        try {
            var campaign = repository.getCampaign(campaignId) ?: return
            repository.setCampaignStatus(campaignId, CampaignStatus.RUNNING)
            var ignoreWindow = ignoreWindowOnce || _queueState.value.ignoreTimeWindowOnce
            var dispatchedInBatch = 0

            while (coroutineContextIsActive()) {
                configReloadRequested.set(false)
                campaign = repository.getCampaign(campaignId) ?: break
                if (campaign.status != CampaignStatus.RUNNING) break

                val snapshot = repository.getRecipientsSnapshot(campaignId)
                val totalCount = snapshot.size
                val sentCount = snapshot.count { it.status == RecipientStatus.SENT }
                val failedCount = snapshot.count { it.status == RecipientStatus.FAILED }
                val processedCount = snapshot.count { it.status != RecipientStatus.PENDING }

                val nextRecipient = repository.getNextPendingRecipient(campaignId)
                if (nextRecipient == null) {
                    repository.setCampaignStatus(campaignId, CampaignStatus.COMPLETED)
                    _queueState.update {
                        it.copy(
                            activeCampaignId = campaignId,
                            campaignTitle = campaign.title,
                            phase = QueuePhase.COMPLETED,
                            currentRecipient = null,
                            processedInCampaign = processedCount,
                            totalInCampaign = totalCount,
                            sentInCampaign = sentCount,
                            failedInCampaign = failedCount,
                            countdownSeconds = 0,
                            statusBanner = "ارسال تمام شماره‌های لیست با موفقیت به پایان رسید.",
                        )
                    }
                    break
                }

                // Wait if currently inside the manual daily rest window
                if (!ignoreWindow && isInRestWindow(campaign)) {
                    val restDesc = formatRestWindowDescription(campaign)
                    _queueState.update {
                        it.copy(
                            activeCampaignId = campaignId,
                            campaignTitle = campaign.title,
                            phase = QueuePhase.WAITING_WINDOW,
                            currentRecipient = nextRecipient,
                            processedInCampaign = processedCount,
                            totalInCampaign = totalCount,
                            sentInCampaign = sentCount,
                            failedInCampaign = failedCount,
                            skipWaitSignal = false,
                            statusBanner = "$restDesc — ارسال خودکار با پایان زمان استراحت ادامه می‌یابد.",
                        )
                    }
                    var waitTick = 0
                    while (waitTick < 15 && coroutineContextIsActive()) {
                        if (_queueState.value.skipWaitSignal) {
                            ignoreWindow = true
                            _queueState.update { it.copy(skipWaitSignal = false, ignoreTimeWindowOnce = true) }
                            break
                        }
                        if (configReloadRequested.get()) break
                        delay(1000L)
                        waitTick++
                    }
                    continue
                }

                // Batch cooldown
                if (campaign.batchSize > 0 && dispatchedInBatch >= campaign.batchSize) {
                    val cooldownSeconds = campaign.batchCooldownMinutes * 60
                    _queueState.update {
                        it.copy(
                            activeCampaignId = campaignId,
                            campaignTitle = campaign.title,
                            phase = QueuePhase.COOLDOWN,
                            currentRecipient = nextRecipient,
                            countdownSeconds = cooldownSeconds,
                            totalCountdownSeconds = cooldownSeconds,
                            processedInCampaign = processedCount,
                            totalInCampaign = totalCount,
                            sentInCampaign = sentCount,
                            failedInCampaign = failedCount,
                            dispatchedInBatch = dispatchedInBatch,
                            skipWaitSignal = false,
                            statusBanner = "استراحت دوره‌ای (${PhoneUtils.formatPersianDigits(campaign.batchCooldownMinutes)} دقیقه)",
                        )
                    }
                    val completedCleanly = runInterruptibleCountdown(cooldownSeconds)
                    if (!completedCleanly && configReloadRequested.get()) continue
                    dispatchedInBatch = 0
                }

                // Interval countdown (uses exact configured intervalSeconds, or max 2s only for very first item)
                val intervalSec = if (dispatchedInBatch == 0 && processedCount == 0) {
                    minOf(campaign.intervalSeconds, 2)
                } else {
                    campaign.intervalSeconds
                }

                _queueState.update {
                    it.copy(
                        activeCampaignId = campaignId,
                        campaignTitle = campaign.title,
                        phase = QueuePhase.COUNTDOWN,
                        currentRecipient = nextRecipient,
                        countdownSeconds = intervalSec,
                        totalCountdownSeconds = intervalSec,
                        processedInCampaign = processedCount,
                        totalInCampaign = totalCount,
                        sentInCampaign = sentCount,
                        failedInCampaign = failedCount,
                        dispatchedInBatch = dispatchedInBatch,
                        skipWaitSignal = false,
                        statusBanner = null,
                    )
                }
                val finishedCountdown = runInterruptibleCountdown(intervalSec)
                if (!finishedCountdown && configReloadRequested.get()) {
                    continue
                }

                val freshCampaign = repository.getCampaign(campaignId) ?: break
                if (freshCampaign.status != CampaignStatus.RUNNING) break
                if (!ignoreWindow && isInRestWindow(freshCampaign)) continue

                _queueState.update {
                    it.copy(
                        phase = QueuePhase.SENDING,
                        countdownSeconds = 0,
                        statusBanner = "در حال ارسال خودکار پیامک به ${nextRecipient.phoneNumber}...",
                    )
                }

                val body = PhoneUtils.renderMessage(
                    template = freshCampaign.messageTemplate,
                    contactName = nextRecipient.contactName,
                    phoneNumber = nextRecipient.phoneNumber,
                )

                when (
                    val result = DirectSmsSender.sendSmsAndAwaitResult(
                        context = appContext,
                        phoneNumber = nextRecipient.phoneNumber,
                        messageBody = body,
                        subscriptionId = freshCampaign.simSubscriptionId,
                    )
                ) {
                    is DirectSmsResult.Sent -> {
                        repository.markRecipientOutcome(nextRecipient, RecipientStatus.SENT)
                        dispatchedInBatch++
                    }
                    is DirectSmsResult.Failed -> {
                        repository.markRecipientOutcome(nextRecipient, RecipientStatus.FAILED, result.reason)
                    }
                    is DirectSmsResult.PermissionDenied -> {
                        repository.setCampaignStatus(campaignId, CampaignStatus.PAUSED)
                        _queueState.update {
                            it.copy(
                                phase = QueuePhase.PAUSED,
                                statusBanner = "مجوز ارسال پیامک (SEND_SMS) لغو شده است. لطفاً دوباره مجوز بدهید.",
                            )
                        }
                        break
                    }
                }
            }
        } catch (_: CancellationException) {
            // Normal pause/cancellation
        }
    }

    /**
     * Returns true if countdown finished or skipWaitSignal fired;
     * returns false if interrupted by configReloadRequested.
     */
    private suspend fun runInterruptibleCountdown(seconds: Int): Boolean {
        var remaining = seconds
        while (remaining > 0 && coroutineContextIsActive()) {
            if (_queueState.value.skipWaitSignal) {
                _queueState.update { it.copy(skipWaitSignal = false, countdownSeconds = 0) }
                return true
            }
            if (configReloadRequested.get()) {
                return false
            }
            _queueState.update { it.copy(countdownSeconds = remaining) }
            delay(1000L)
            remaining--
        }
        _queueState.update { it.copy(countdownSeconds = 0) }
        return true
    }

    private fun coroutineContextIsActive(): Boolean = dispatchJob?.isActive == true

    fun isMinuteInRestRange(currentMinute: Int, startMinute: Int, endMinute: Int): Boolean {
        if (startMinute == endMinute) return false
        return if (startMinute < endMinute) {
            currentMinute in startMinute until endMinute
        } else {
            currentMinute >= startMinute || currentMinute < endMinute
        }
    }

    private fun isInRestWindow(campaign: CampaignEntity): Boolean {
        val cal = Calendar.getInstance()
        val nowMinute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val restStart = campaign.restStartMinuteOfDay
        val restEnd = campaign.restEndMinuteOfDay
        if (restStart != null && restEnd != null) {
            return isMinuteInRestRange(nowMinute, restStart, restEnd)
        }
        // Backward compatibility with v1 activeWindowStartHour..activeWindowEndHour
        val startH = campaign.activeWindowStartHour
        val endH = campaign.activeWindowEndHour
        if (startH == 0 && endH == 24) return false
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val isActive = if (startH <= endH) hour in startH until endH else (hour >= startH || hour < endH)
        return !isActive
    }

    private fun formatRestWindowDescription(campaign: CampaignEntity): String {
        val rs = campaign.restStartMinuteOfDay
        val re = campaign.restEndMinuteOfDay
        return if (rs != null && re != null) {
            "زمان استراحت دستی (${formatMinuteOfDay(rs)} تا ${formatMinuteOfDay(re)})"
        } else {
            "خارج از بازه مجاز (${PhoneUtils.formatPersianDigits(campaign.activeWindowStartHour)}:00 تا ${PhoneUtils.formatPersianDigits(campaign.activeWindowEndHour)}:00)"
        }
    }

    private fun formatMinuteOfDay(minuteOfDay: Int): String {
        val h = (minuteOfDay / 60).coerceIn(0, 23)
        val m = (minuteOfDay % 60).coerceIn(0, 59)
        return PhoneUtils.formatPersianDigits(String.format("%02d:%02d", h, m))
    }
}
