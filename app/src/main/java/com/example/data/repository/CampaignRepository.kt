package com.example.data.repository

import com.example.data.local.CampaignDao
import com.example.data.local.CampaignEntity
import com.example.data.local.CampaignStatus
import com.example.data.local.CampaignSummary
import com.example.data.local.RecipientEntity
import com.example.data.local.RecipientStatus
import kotlinx.coroutines.flow.Flow

data class DraftRecipientInput(
    val phoneNumber: String,
    val rawPhone: String,
    val contactName: String = "",
)

class CampaignRepository(private val dao: CampaignDao) {

    val campaignSummaries: Flow<List<CampaignSummary>> = dao.observeCampaignSummaries()

    fun observeCampaignSummary(campaignId: Long): Flow<CampaignSummary?> =
        dao.observeCampaignSummaryById(campaignId)

    fun observeRecipients(campaignId: Long): Flow<List<RecipientEntity>> =
        dao.observeRecipients(campaignId)

    suspend fun getCampaign(campaignId: Long): CampaignEntity? = dao.getCampaignById(campaignId)

    suspend fun getRunningCampaign(): CampaignEntity? = dao.getRunningCampaign()

    suspend fun getRecipientsSnapshot(campaignId: Long): List<RecipientEntity> =
        dao.getRecipientsSnapshot(campaignId)

    suspend fun getNextPendingRecipient(campaignId: Long): RecipientEntity? =
        dao.getNextPendingRecipient(campaignId)

    suspend fun getPendingCount(campaignId: Long): Int = dao.getPendingCount(campaignId)

    suspend fun createCampaign(
        title: String,
        messageTemplate: String,
        intervalSeconds: Int,
        batchSize: Int,
        batchCooldownMinutes: Int,
        scheduledStartMillis: Long?,
        restStartMinuteOfDay: Int?,
        restEndMinuteOfDay: Int?,
        simSubscriptionId: Int?,
        simLabel: String,
        recipients: List<DraftRecipientInput>,
        startImmediately: Boolean,
    ): Long {
        val now = System.currentTimeMillis()
        val initialStatus = when {
            recipients.isEmpty() -> CampaignStatus.DRAFT
            scheduledStartMillis != null && scheduledStartMillis > now -> CampaignStatus.SCHEDULED
            startImmediately -> CampaignStatus.RUNNING
            else -> CampaignStatus.PAUSED
        }
        val campaign = CampaignEntity(
            title = title.trim(),
            messageTemplate = messageTemplate,
            intervalSeconds = intervalSeconds.coerceIn(1, 86_400),
            batchSize = batchSize.coerceAtLeast(0),
            batchCooldownMinutes = batchCooldownMinutes.coerceIn(1, 1_440),
            scheduledStartMillis = scheduledStartMillis,
            restStartMinuteOfDay = restStartMinuteOfDay,
            restEndMinuteOfDay = restEndMinuteOfDay,
            simSubscriptionId = simSubscriptionId,
            simLabel = simLabel,
            status = initialStatus,
            lastProcessedIndex = 0,
            createdAtMillis = now,
            updatedAtMillis = now,
        )
        if (initialStatus == CampaignStatus.RUNNING) {
            dao.pauseOtherRunningCampaigns(exceptCampaignId = -1L, updatedAt = now)
        }
        val entities = recipients.mapIndexed { index, input ->
            RecipientEntity(
                campaignId = 0L,
                positionIndex = index,
                phoneNumber = input.phoneNumber,
                rawPhone = input.rawPhone,
                contactName = input.contactName.trim(),
                status = RecipientStatus.PENDING,
            )
        }
        return dao.createCampaignWithRecipients(campaign, entities)
    }

    suspend fun updateCampaignConfig(
        campaignId: Long,
        title: String,
        messageTemplate: String,
        intervalSeconds: Int,
        batchSize: Int,
        batchCooldownMinutes: Int,
        scheduledStartMillis: Long?,
        restStartMinuteOfDay: Int?,
        restEndMinuteOfDay: Int?,
        simSubscriptionId: Int?,
        simLabel: String,
    ) {
        val existing = dao.getCampaignById(campaignId) ?: return
        val now = System.currentTimeMillis()
        val nextStatus = if (
            scheduledStartMillis != null &&
            scheduledStartMillis > now &&
            existing.status != CampaignStatus.COMPLETED &&
            existing.status != CampaignStatus.RUNNING
        ) {
            CampaignStatus.SCHEDULED
        } else {
            existing.status
        }
        dao.updateCampaign(
            existing.copy(
                title = title.trim(),
                messageTemplate = messageTemplate,
                intervalSeconds = intervalSeconds.coerceIn(1, 86_400),
                batchSize = batchSize.coerceAtLeast(0),
                batchCooldownMinutes = batchCooldownMinutes.coerceIn(1, 1_440),
                scheduledStartMillis = scheduledStartMillis,
                restStartMinuteOfDay = restStartMinuteOfDay,
                restEndMinuteOfDay = restEndMinuteOfDay,
                simSubscriptionId = simSubscriptionId,
                simLabel = simLabel,
                status = nextStatus,
                updatedAtMillis = now,
            ),
        )
    }

    suspend fun updateLiveDispatchSettings(
        campaignId: Long,
        intervalSeconds: Int,
        batchSize: Int,
        batchCooldownMinutes: Int,
        restStartMinuteOfDay: Int?,
        restEndMinuteOfDay: Int?,
        simSubscriptionId: Int?,
        simLabel: String,
    ) {
        val existing = dao.getCampaignById(campaignId) ?: return
        dao.updateCampaign(
            existing.copy(
                intervalSeconds = intervalSeconds.coerceIn(1, 86_400),
                batchSize = batchSize.coerceAtLeast(0),
                batchCooldownMinutes = batchCooldownMinutes.coerceIn(1, 1_440),
                restStartMinuteOfDay = restStartMinuteOfDay,
                restEndMinuteOfDay = restEndMinuteOfDay,
                simSubscriptionId = simSubscriptionId,
                simLabel = simLabel,
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun setCampaignStatus(campaignId: Long, status: CampaignStatus) {
        val now = System.currentTimeMillis()
        if (status == CampaignStatus.RUNNING) {
            dao.pauseOtherRunningCampaigns(exceptCampaignId = campaignId, updatedAt = now)
        }
        val existing = dao.getCampaignById(campaignId) ?: return
        dao.updateCampaign(
            existing.copy(
                status = status,
                updatedAtMillis = now,
                completedAtMillis = if (status == CampaignStatus.COMPLETED) now else existing.completedAtMillis,
            ),
        )
    }

    suspend fun markRecipientOutcome(
        recipient: RecipientEntity,
        newStatus: RecipientStatus,
        errorNote: String? = null,
    ) {
        val now = System.currentTimeMillis()
        dao.updateRecipient(
            recipient.copy(
                status = newStatus,
                sentAtMillis = if (newStatus == RecipientStatus.SENT) now else recipient.sentAtMillis,
                attemptCount = recipient.attemptCount + 1,
                errorNote = errorNote,
            ),
        )
        val campaign = dao.getCampaignById(recipient.campaignId) ?: return
        val remaining = dao.getPendingCount(campaign.id)
        val nextCampaignStatus = if (remaining == 0) CampaignStatus.COMPLETED else campaign.status
        dao.updateCampaign(
            campaign.copy(
                lastProcessedIndex = maxOf(campaign.lastProcessedIndex, recipient.positionIndex + 1),
                status = nextCampaignStatus,
                updatedAtMillis = now,
                completedAtMillis = if (remaining == 0) now else campaign.completedAtMillis,
            ),
        )
    }

    suspend fun appendRecipients(campaignId: Long, newRecipients: List<DraftRecipientInput>): Int {
        if (newRecipients.isEmpty()) return 0
        val existing = dao.getRecipientsSnapshot(campaignId)
        val existingPhones = existing.map { it.phoneNumber }.toHashSet()
        var nextIndex = (dao.getMaxPositionIndex(campaignId)) + 1
        val toInsert = mutableListOf<RecipientEntity>()
        for (item in newRecipients) {
            if (existingPhones.add(item.phoneNumber)) {
                toInsert += RecipientEntity(
                    campaignId = campaignId,
                    positionIndex = nextIndex++,
                    phoneNumber = item.phoneNumber,
                    rawPhone = item.rawPhone,
                    contactName = item.contactName.trim(),
                    status = RecipientStatus.PENDING,
                )
            }
        }
        if (toInsert.isNotEmpty()) {
            dao.insertRecipients(toInsert)
            val campaign = dao.getCampaignById(campaignId)
            if (campaign != null && campaign.status == CampaignStatus.COMPLETED) {
                dao.updateCampaign(
                    campaign.copy(
                        status = CampaignStatus.PAUSED,
                        completedAtMillis = null,
                        updatedAtMillis = System.currentTimeMillis(),
                    ),
                )
            }
        }
        return toInsert.size
    }

    suspend fun updateRecipientDetails(recipient: RecipientEntity, phone: String, name: String) {
        dao.updateRecipient(
            recipient.copy(
                phoneNumber = phone,
                rawPhone = phone,
                contactName = name.trim(),
            ),
        )
    }

    suspend fun resetRecipientToPending(recipient: RecipientEntity) {
        dao.updateRecipient(
            recipient.copy(
                status = RecipientStatus.PENDING,
                errorNote = null,
            ),
        )
        val campaign = dao.getCampaignById(recipient.campaignId)
        if (campaign != null && campaign.status == CampaignStatus.COMPLETED) {
            dao.updateCampaign(
                campaign.copy(
                    status = CampaignStatus.PAUSED,
                    completedAtMillis = null,
                    updatedAtMillis = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun deleteRecipient(recipientId: Long) = dao.deleteRecipientById(recipientId)

    suspend fun retryFailedRecipients(campaignId: Long): Int {
        val count = dao.retryFailedRecipients(campaignId)
        if (count > 0) {
            val campaign = dao.getCampaignById(campaignId)
            if (campaign != null && campaign.status == CampaignStatus.COMPLETED) {
                dao.updateCampaign(
                    campaign.copy(
                        status = CampaignStatus.PAUSED,
                        completedAtMillis = null,
                        updatedAtMillis = System.currentTimeMillis(),
                    ),
                )
            }
        }
        return count
    }

    suspend fun retrySkippedRecipients(campaignId: Long): Int {
        val count = dao.retrySkippedRecipients(campaignId)
        if (count > 0) {
            val campaign = dao.getCampaignById(campaignId)
            if (campaign != null && campaign.status == CampaignStatus.COMPLETED) {
                dao.updateCampaign(
                    campaign.copy(
                        status = CampaignStatus.PAUSED,
                        completedAtMillis = null,
                        updatedAtMillis = System.currentTimeMillis(),
                    ),
                )
            }
        }
        return count
    }

    suspend fun resetCampaignProgress(campaignId: Long) {
        dao.resetAllRecipients(campaignId)
        val campaign = dao.getCampaignById(campaignId) ?: return
        dao.updateCampaign(
            campaign.copy(
                status = CampaignStatus.PAUSED,
                lastProcessedIndex = 0,
                completedAtMillis = null,
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteCampaign(campaignId: Long) = dao.deleteCampaignById(campaignId)
}
