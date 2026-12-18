package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CampaignDao {

    @Query(
        """
        SELECT c.*,
               COUNT(r.id) AS totalCount,
               COALESCE(SUM(CASE WHEN r.status = 'SENT' THEN 1 ELSE 0 END), 0) AS sentCount,
               COALESCE(SUM(CASE WHEN r.status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pendingCount,
               COALESCE(SUM(CASE WHEN r.status = 'FAILED' THEN 1 ELSE 0 END), 0) AS failedCount,
               COALESCE(SUM(CASE WHEN r.status = 'SKIPPED' THEN 1 ELSE 0 END), 0) AS skippedCount
        FROM campaigns c
        LEFT JOIN recipients r ON r.campaignId = c.id
        GROUP BY c.id
        ORDER BY c.updatedAtMillis DESC
        """,
    )
    fun observeCampaignSummaries(): Flow<List<CampaignSummary>>

    @Query(
        """
        SELECT c.*,
               COUNT(r.id) AS totalCount,
               COALESCE(SUM(CASE WHEN r.status = 'SENT' THEN 1 ELSE 0 END), 0) AS sentCount,
               COALESCE(SUM(CASE WHEN r.status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pendingCount,
               COALESCE(SUM(CASE WHEN r.status = 'FAILED' THEN 1 ELSE 0 END), 0) AS failedCount,
               COALESCE(SUM(CASE WHEN r.status = 'SKIPPED' THEN 1 ELSE 0 END), 0) AS skippedCount
        FROM campaigns c
        LEFT JOIN recipients r ON r.campaignId = c.id
        WHERE c.id = :campaignId
        GROUP BY c.id
        """,
    )
    fun observeCampaignSummaryById(campaignId: Long): Flow<CampaignSummary?>

    @Query("SELECT * FROM campaigns WHERE id = :campaignId")
    suspend fun getCampaignById(campaignId: Long): CampaignEntity?

    @Query("SELECT * FROM campaigns WHERE status = 'RUNNING' LIMIT 1")
    suspend fun getRunningCampaign(): CampaignEntity?

    @Query("SELECT * FROM recipients WHERE campaignId = :campaignId ORDER BY positionIndex ASC")
    fun observeRecipients(campaignId: Long): Flow<List<RecipientEntity>>

    @Query("SELECT * FROM recipients WHERE campaignId = :campaignId ORDER BY positionIndex ASC")
    suspend fun getRecipientsSnapshot(campaignId: Long): List<RecipientEntity>

    @Query(
        """
        SELECT * FROM recipients
        WHERE campaignId = :campaignId AND status = 'PENDING'
        ORDER BY positionIndex ASC
        LIMIT 1
        """,
    )
    suspend fun getNextPendingRecipient(campaignId: Long): RecipientEntity?

    @Query("SELECT COUNT(*) FROM recipients WHERE campaignId = :campaignId AND status = 'PENDING'")
    suspend fun getPendingCount(campaignId: Long): Int

    @Query("SELECT COALESCE(MAX(positionIndex), -1) FROM recipients WHERE campaignId = :campaignId")
    suspend fun getMaxPositionIndex(campaignId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCampaign(campaign: CampaignEntity): Long

    @Update
    suspend fun updateCampaign(campaign: CampaignEntity)

    @Query("UPDATE campaigns SET status = :status, updatedAtMillis = :updatedAt WHERE id = :campaignId")
    suspend fun updateCampaignStatus(campaignId: Long, status: CampaignStatus, updatedAt: Long)

    @Query("UPDATE campaigns SET status = 'PAUSED', updatedAtMillis = :updatedAt WHERE status = 'RUNNING' AND id != :exceptCampaignId")
    suspend fun pauseOtherRunningCampaigns(exceptCampaignId: Long, updatedAt: Long)

    @Query("DELETE FROM campaigns WHERE id = :campaignId")
    suspend fun deleteCampaignById(campaignId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecipients(recipients: List<RecipientEntity>)

    @Update
    suspend fun updateRecipient(recipient: RecipientEntity)

    @Query("DELETE FROM recipients WHERE id = :recipientId")
    suspend fun deleteRecipientById(recipientId: Long)

    @Query(
        """
        UPDATE recipients
        SET status = 'PENDING', errorNote = NULL
        WHERE campaignId = :campaignId AND status = 'FAILED'
        """,
    )
    suspend fun retryFailedRecipients(campaignId: Long): Int

    @Query(
        """
        UPDATE recipients
        SET status = 'PENDING', errorNote = NULL
        WHERE campaignId = :campaignId AND status = 'SKIPPED'
        """,
    )
    suspend fun retrySkippedRecipients(campaignId: Long): Int

    @Query(
        """
        UPDATE recipients
        SET status = 'PENDING', sentAtMillis = NULL, attemptCount = 0, errorNote = NULL
        WHERE campaignId = :campaignId
        """,
    )
    suspend fun resetAllRecipients(campaignId: Long)

    @Transaction
    suspend fun createCampaignWithRecipients(
        campaign: CampaignEntity,
        recipients: List<RecipientEntity>,
    ): Long {
        val campaignId = insertCampaign(campaign)
        if (recipients.isNotEmpty()) {
            insertRecipients(
                recipients.mapIndexed { idx, item ->
                    item.copy(campaignId = campaignId, positionIndex = idx)
                },
            )
        }
        return campaignId
    }
}
