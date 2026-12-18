package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PayamBanApp
import com.example.data.importer.ContactFileImporter
import com.example.data.importer.ExtractionResult
import com.example.data.importer.ParsedContactTable
import com.example.data.importer.PhoneUtils
import com.example.data.local.CampaignEntity
import com.example.data.local.CampaignSummary
import com.example.data.local.RecipientEntity
import com.example.data.local.RecipientStatus
import com.example.data.repository.CampaignRepository
import com.example.data.repository.DraftRecipientInput
import com.example.engine.CampaignDispatchEngine
import com.example.engine.CampaignScheduler
import com.example.engine.DirectSmsSender
import com.example.engine.QueueUiState
import com.example.engine.SimCardHelper
import com.example.engine.SimCardInfo
import com.example.engine.SmsDispatchService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class EditorState(
    val editingCampaignId: Long? = null,
    val title: String = "",
    val messageTemplate: String = "",
    val intervalSeconds: Int = 10,
    val batchSize: Int = 0,
    val batchCooldownMinutes: Int = 5,
    val scheduledStartMillis: Long? = null,
    val useRestWindow: Boolean = false,
    val restStartMinuteOfDay: Int = 22 * 60,
    val restEndMinuteOfDay: Int = 7 * 60,
    val simSubscriptionId: Int? = null,
    val simLabel: String = "",
    val draftRecipients: List<DraftRecipientInput> = emptyList(),
    val pendingImportTable: ParsedContactTable? = null,
    val isImportingFile: Boolean = false,
    val importSummaryMessage: String? = null,
    val errorMessage: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app: PayamBanApp = application as PayamBanApp
    private val repository: CampaignRepository = app.repository

    val campaignSummaries: StateFlow<List<CampaignSummary>> = repository.campaignSummaries
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

    val queueState: StateFlow<QueueUiState> = CampaignDispatchEngine.queueState

    private val _availableSimCards = MutableStateFlow<List<SimCardInfo>>(emptyList())
    val availableSimCards: StateFlow<List<SimCardInfo>> = _availableSimCards.asStateFlow()

    private val _selectedReportCampaignId = MutableStateFlow<Long?>(null)
    val selectedReportCampaignId: StateFlow<Long?> = _selectedReportCampaignId.asStateFlow()

    private val _editorState = MutableStateFlow(EditorState())
    val editorState: StateFlow<EditorState> = _editorState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        refreshSimCards()
    }

    fun refreshSimCards() {
        _availableSimCards.value = SimCardHelper.getActiveSimCards(app)
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun selectReportCampaign(campaignId: Long) {
        _selectedReportCampaignId.value = campaignId
    }

    fun observeRecipients(campaignId: Long) = repository.observeRecipients(campaignId)

    fun hasSmsPermission(): Boolean = DirectSmsSender.hasSmsPermission(app)

    fun hasPhoneStatePermission(): Boolean = SimCardHelper.hasReadPhoneStatePermission(app)

    // --- Editor & File Import ---

    fun startNewCampaignEditor() {
        refreshSimCards()
        _editorState.value = EditorState()
    }

    fun openCampaignEditor(campaign: CampaignEntity) {
        refreshSimCards()
        val hasRest = campaign.restStartMinuteOfDay != null && campaign.restEndMinuteOfDay != null
        _editorState.value = EditorState(
            editingCampaignId = campaign.id,
            title = campaign.title,
            messageTemplate = campaign.messageTemplate,
            intervalSeconds = campaign.intervalSeconds,
            batchSize = campaign.batchSize,
            batchCooldownMinutes = campaign.batchCooldownMinutes,
            scheduledStartMillis = campaign.scheduledStartMillis,
            useRestWindow = hasRest,
            restStartMinuteOfDay = campaign.restStartMinuteOfDay ?: (22 * 60),
            restEndMinuteOfDay = campaign.restEndMinuteOfDay ?: (7 * 60),
            simSubscriptionId = campaign.simSubscriptionId,
            simLabel = campaign.simLabel,
        )
    }

    fun updateEditorTitle(title: String) {
        _editorState.update { it.copy(title = title, errorMessage = null) }
    }

    fun updateEditorMessage(msg: String) {
        _editorState.update { it.copy(messageTemplate = msg, errorMessage = null) }
    }

    fun updateEditorSim(subscriptionId: Int?, label: String) {
        _editorState.update { it.copy(simSubscriptionId = subscriptionId, simLabel = label) }
    }

    fun updateEditorSchedule(
        intervalSeconds: Int? = null,
        batchSize: Int? = null,
        batchCooldownMinutes: Int? = null,
        scheduledStartMillis: Long? = _editorState.value.scheduledStartMillis,
        clearScheduleTime: Boolean = false,
        useRestWindow: Boolean? = null,
        restStartMinuteOfDay: Int? = null,
        restEndMinuteOfDay: Int? = null,
    ) {
        _editorState.update { current ->
            current.copy(
                intervalSeconds = intervalSeconds ?: current.intervalSeconds,
                batchSize = batchSize ?: current.batchSize,
                batchCooldownMinutes = batchCooldownMinutes ?: current.batchCooldownMinutes,
                scheduledStartMillis = if (clearScheduleTime) null else scheduledStartMillis,
                useRestWindow = useRestWindow ?: current.useRestWindow,
                restStartMinuteOfDay = restStartMinuteOfDay ?: current.restStartMinuteOfDay,
                restEndMinuteOfDay = restEndMinuteOfDay ?: current.restEndMinuteOfDay,
            )
        }
    }

    fun importFileFromUri(uri: Uri) {
        viewModelScope.launch {
            _editorState.update { it.copy(isImportingFile = true, errorMessage = null) }
            val result = ContactFileImporter.parseUri(app, uri)
            result.onSuccess { table ->
                _editorState.update {
                    it.copy(
                        isImportingFile = false,
                        pendingImportTable = table,
                    )
                }
            }.onFailure { err ->
                _editorState.update {
                    it.copy(
                        isImportingFile = false,
                        errorMessage = err.localizedMessage ?: "خطا در خواندن فایل اکسل یا CSV",
                    )
                }
            }
        }
    }

    fun dismissImportPreview() {
        _editorState.update { it.copy(pendingImportTable = null) }
    }

    fun confirmImportMapping(
        phoneColumn: Int,
        nameColumn: Int?,
        skipHeaderRow: Boolean,
        targetExistingCampaignId: Long? = null,
    ) {
        val table = _editorState.value.pendingImportTable ?: return
        val extraction: ExtractionResult = ContactFileImporter.extractRecipients(
            table = table,
            phoneColumn = phoneColumn,
            nameColumn = nameColumn,
            skipHeaderRow = skipHeaderRow,
        )
        if (extraction.validRecipients.isEmpty()) {
            _editorState.update {
                it.copy(
                    pendingImportTable = null,
                    errorMessage = "هیچ شماره معتبری در ستون انتخاب‌شده پیدا نشد.",
                )
            }
            return
        }

        if (targetExistingCampaignId != null) {
            viewModelScope.launch {
                val added = repository.appendRecipients(targetExistingCampaignId, extraction.validRecipients)
                _editorState.update { it.copy(pendingImportTable = null) }
                _snackbarMessage.value = "${PhoneUtils.formatPersianDigits(added)} مخاطب جدید به کمپین اضافه شد."
            }
        } else {
            mergeDraftRecipients(
                newItems = extraction.validRecipients,
                sourceNote = "فایل ${table.fileFormat}: ${PhoneUtils.formatPersianDigits(extraction.validRecipients.size)} شماره معتبر" +
                    (if (extraction.invalidRowCount > 0) "، ${PhoneUtils.formatPersianDigits(extraction.invalidRowCount)} نامعتبر" else "") +
                    (if (extraction.duplicateCount > 0) "، ${PhoneUtils.formatPersianDigits(extraction.duplicateCount)} تکراری" else ""),
            )
            _editorState.update { it.copy(pendingImportTable = null) }
        }
    }

    fun addManualOrPastedNumbers(rawText: String, targetExistingCampaignId: Long? = null) {
        val (parsed, invalid) = PhoneUtils.parseRawPhoneList(rawText)
        if (parsed.isEmpty()) {
            _snackbarMessage.value = "شماره معتبری شناسایی نشد."
            return
        }
        if (targetExistingCampaignId != null) {
            viewModelScope.launch {
                val added = repository.appendRecipients(targetExistingCampaignId, parsed)
                _snackbarMessage.value = "${PhoneUtils.formatPersianDigits(added)} شماره جدید اضافه شد."
            }
        } else {
            val note = "${PhoneUtils.formatPersianDigits(parsed.size)} شماره اضافه شد" +
                if (invalid > 0) " (${PhoneUtils.formatPersianDigits(invalid)} مورد نامعتبر نادیده گرفته شد)" else ""
            mergeDraftRecipients(parsed, note)
        }
    }

    fun removeDraftRecipient(phoneNumber: String) {
        _editorState.update { state ->
            state.copy(draftRecipients = state.draftRecipients.filterNot { it.phoneNumber == phoneNumber })
        }
    }

    fun clearDraftRecipients() {
        _editorState.update { it.copy(draftRecipients = emptyList(), importSummaryMessage = null) }
    }

    private fun mergeDraftRecipients(newItems: List<DraftRecipientInput>, sourceNote: String) {
        _editorState.update { state ->
            val existing = state.draftRecipients.map { it.phoneNumber }.toHashSet()
            val merged = state.draftRecipients + newItems.filter { existing.add(it.phoneNumber) }
            state.copy(
                draftRecipients = merged,
                importSummaryMessage = sourceNote,
                errorMessage = null,
            )
        }
    }

    fun saveCampaign(
        startImmediately: Boolean,
        onSaved: (campaignId: Long, started: Boolean) -> Unit,
    ) {
        val state = _editorState.value
        val title = state.title.trim()
        val message = state.messageTemplate.trim()
        if (title.isEmpty()) {
            _editorState.update { it.copy(errorMessage = "لطفاً عنوان کمپین را وارد کنید.") }
            return
        }
        if (message.isEmpty()) {
            _editorState.update { it.copy(errorMessage = "لطفاً متن پیامک را بنویسید.") }
            return
        }
        if (state.editingCampaignId == null && state.draftRecipients.isEmpty()) {
            _editorState.update { it.copy(errorMessage = "حداقل یک شماره از فایل اکسل/CSV یا به صورت دستی اضافه کنید.") }
            return
        }

        val restStart = if (state.useRestWindow) state.restStartMinuteOfDay else null
        val restEnd = if (state.useRestWindow) state.restEndMinuteOfDay else null

        viewModelScope.launch {
            val editingId = state.editingCampaignId
            if (editingId != null) {
                repository.updateCampaignConfig(
                    campaignId = editingId,
                    title = title,
                    messageTemplate = message,
                    intervalSeconds = state.intervalSeconds,
                    batchSize = state.batchSize,
                    batchCooldownMinutes = state.batchCooldownMinutes,
                    scheduledStartMillis = state.scheduledStartMillis,
                    restStartMinuteOfDay = restStart,
                    restEndMinuteOfDay = restEnd,
                    simSubscriptionId = state.simSubscriptionId,
                    simLabel = state.simLabel,
                )
                CampaignDispatchEngine.notifyLiveConfigUpdated(editingId)
                if (state.scheduledStartMillis != null && state.scheduledStartMillis > System.currentTimeMillis()) {
                    CampaignScheduler.scheduleCampaignStart(app, editingId, state.scheduledStartMillis)
                } else {
                    CampaignScheduler.cancelSchedule(app, editingId)
                }
                _selectedReportCampaignId.value = editingId
                onSaved(editingId, false)
            } else {
                val now = System.currentTimeMillis()
                val isFutureSchedule = state.scheduledStartMillis != null && state.scheduledStartMillis > now
                val canStartNow = startImmediately && !isFutureSchedule
                val newId = repository.createCampaign(
                    title = title,
                    messageTemplate = message,
                    intervalSeconds = state.intervalSeconds,
                    batchSize = state.batchSize,
                    batchCooldownMinutes = state.batchCooldownMinutes,
                    scheduledStartMillis = state.scheduledStartMillis,
                    restStartMinuteOfDay = restStart,
                    restEndMinuteOfDay = restEnd,
                    simSubscriptionId = state.simSubscriptionId,
                    simLabel = state.simLabel,
                    recipients = state.draftRecipients,
                    startImmediately = canStartNow,
                )
                if (isFutureSchedule && state.scheduledStartMillis != null) {
                    CampaignScheduler.scheduleCampaignStart(app, newId, state.scheduledStartMillis)
                    _snackbarMessage.value = "کمپین برای ارسال خودکار در زمان مشخص‌شده زمان‌بندی شد."
                }
                _selectedReportCampaignId.value = newId
                if (canStartNow) {
                    startOrResumeQueue(newId)
                }
                onSaved(newId, canStartNow)
            }
        }
    }

    fun updateLiveDispatchSettings(
        campaignId: Long,
        intervalSeconds: Int,
        batchSize: Int,
        batchCooldownMinutes: Int,
        restStartMinuteOfDay: Int?,
        restEndMinuteOfDay: Int?,
        simSubscriptionId: Int?,
        simLabel: String,
    ) {
        viewModelScope.launch {
            repository.updateLiveDispatchSettings(
                campaignId = campaignId,
                intervalSeconds = intervalSeconds,
                batchSize = batchSize,
                batchCooldownMinutes = batchCooldownMinutes,
                restStartMinuteOfDay = restStartMinuteOfDay,
                restEndMinuteOfDay = restEndMinuteOfDay,
                simSubscriptionId = simSubscriptionId,
                simLabel = simLabel,
            )
            CampaignDispatchEngine.notifyLiveConfigUpdated(campaignId)
            _snackbarMessage.value = "تنظیمات ارسال فوراً اعمال شد."
        }
    }

    // --- Background Foreground Service Queue Controls ---

    fun startOrResumeQueue(campaignId: Long, ignoreWindowOnce: Boolean = false) {
        _selectedReportCampaignId.value = campaignId
        if (!DirectSmsSender.hasSmsPermission(app)) {
            _snackbarMessage.value = "برای ارسال خودکار پیامک در پس‌زمینه، لطفاً مجوز پیامک را تأیید کنید."
            return
        }
        SmsDispatchService.startDispatch(app, campaignId, ignoreWindowOnce)
    }

    fun pauseQueue() {
        SmsDispatchService.pauseDispatch(app)
        CampaignDispatchEngine.pause()
    }

    fun dispatchNowSkippingTimer() {
        CampaignDispatchEngine.sendNowSkippingCountdown()
    }

    // --- Report & Recipient Management Actions ---

    fun retryFailed(campaignId: Long) {
        viewModelScope.launch {
            val count = repository.retryFailedRecipients(campaignId)
            _snackbarMessage.value = if (count > 0) {
                "${PhoneUtils.formatPersianDigits(count)} مورد ناموفق به صف انتظار بازگشت."
            } else {
                "مورد ناموفقی برای ارسال مجدد وجود ندارد."
            }
        }
    }

    fun retrySkipped(campaignId: Long) {
        viewModelScope.launch {
            val count = repository.retrySkippedRecipients(campaignId)
            _snackbarMessage.value = if (count > 0) {
                "${PhoneUtils.formatPersianDigits(count)} مورد رد شده به صف انتظار بازگشت."
            } else {
                "مورد رد شده‌ای وجود ندارد."
            }
        }
    }

    fun resetCampaign(campaignId: Long) {
        viewModelScope.launch {
            CampaignDispatchEngine.clearIfCampaignResetOrDeleted(campaignId)
            repository.resetCampaignProgress(campaignId)
            _snackbarMessage.value = "وضعیت تمام شماره‌ها به حالت «در انتظار» بازنشانی شد."
        }
    }

    fun deleteCampaign(campaignId: Long) {
        viewModelScope.launch {
            CampaignScheduler.cancelSchedule(app, campaignId)
            CampaignDispatchEngine.clearIfCampaignResetOrDeleted(campaignId)
            if (_selectedReportCampaignId.value == campaignId) {
                _selectedReportCampaignId.value = null
            }
            repository.deleteCampaign(campaignId)
            _snackbarMessage.value = "کمپین حذف شد."
        }
    }

    fun updateRecipient(recipient: RecipientEntity, phone: String, name: String) {
        val normalized = PhoneUtils.normalizePhone(phone)
        if (normalized == null) {
            _snackbarMessage.value = "شماره واردشده معتبر نیست."
            return
        }
        viewModelScope.launch {
            repository.updateRecipientDetails(recipient, normalized, name)
            _snackbarMessage.value = "اطلاعات مخاطب ویرایش شد."
        }
    }

    fun setRecipientPending(recipient: RecipientEntity) {
        viewModelScope.launch {
            repository.resetRecipientToPending(recipient)
            _snackbarMessage.value = "شماره به صف انتظار بازگشت."
        }
    }

    fun markRecipientManualStatus(recipient: RecipientEntity, status: RecipientStatus) {
        viewModelScope.launch {
            repository.markRecipientOutcome(recipient, status)
        }
    }

    fun deleteRecipient(recipientId: Long) {
        viewModelScope.launch {
            repository.deleteRecipient(recipientId)
            _snackbarMessage.value = "مخاطب حذف شد."
        }
    }

    fun exportReportCsv(context: Context, campaign: CampaignEntity, destinationUri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val recipients = repository.getRecipientsSnapshot(campaign.id)
                    val csvBytes = ContactFileImporter.buildReportCsv(campaign.title, recipients)
                    context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                        out.write(csvBytes)
                    } ?: error("خطا در نوشتن فایل خروجی")
                }
            }
            result.onSuccess {
                _snackbarMessage.value = "گزارش CSV با موفقیت ذخیره شد."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "خطا در خروجی گزارش."
            }
        }
    }

    fun exportSampleTemplateCsv(context: Context, destinationUri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = ContactFileImporter.buildSampleTemplateCsv()
                    context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                        out.write(bytes)
                    } ?: error("خطا در ذخیره فایل نمونه")
                }
            }
            result.onSuccess {
                _snackbarMessage.value = "فایل نمونه CSV ذخیره شد."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "خطا در ذخیره فایل نمونه."
            }
        }
    }
}
