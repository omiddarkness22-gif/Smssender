package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

enum class CampaignStatus {
    DRAFT,
    SCHEDULED,
    RUNNING,
    PAUSED,
    COMPLETED,
}

enum class RecipientStatus {
    PENDING,
    SENT,
    FAILED,
    SKIPPED,
}

class RoomTypeConverters {
    @TypeConverter
    fun fromCampaignStatus(status: CampaignStatus): String = status.name

    @TypeConverter
    fun toCampaignStatus(value: String): CampaignStatus =
        runCatching { CampaignStatus.valueOf(value) }.getOrDefault(CampaignStatus.DRAFT)

    @TypeConverter
    fun fromRecipientStatus(status: RecipientStatus): String = status.name

    @TypeConverter
    fun toRecipientStatus(value: String): RecipientStatus =
        runCatching { RecipientStatus.valueOf(value) }.getOrDefault(RecipientStatus.PENDING)
}

@Entity(tableName = "campaigns")
data class CampaignEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val messageTemplate: String,
    val intervalSeconds: Int = 10,
    val batchSize: Int = 0,
    val batchCooldownMinutes: Int = 5,
    val scheduledStartMillis: Long? = null,
    val activeWindowStartHour: Int = 0,
    val activeWindowEndHour: Int = 24,
    val restStartMinuteOfDay: Int? = null,
    val restEndMinuteOfDay: Int? = null,
    val simSubscriptionId: Int? = null,
    val simLabel: String = "",
    val status: CampaignStatus = CampaignStatus.DRAFT,
    val lastProcessedIndex: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val completedAtMillis: Long? = null,
)

@Entity(
    tableName = "recipients",
    foreignKeys = [
        ForeignKey(
            entity = CampaignEntity::class,
            parentColumns = ["id"],
            childColumns = ["campaignId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["campaignId"]),
        Index(value = ["campaignId", "status", "positionIndex"]),
    ],
)
data class RecipientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val campaignId: Long,
    val positionIndex: Int,
    val phoneNumber: String,
    val rawPhone: String,
    val contactName: String = "",
    val status: RecipientStatus = RecipientStatus.PENDING,
    val sentAtMillis: Long? = null,
    val attemptCount: Int = 0,
    val errorNote: String? = null,
)

data class CampaignSummary(
    @Embedded val campaign: CampaignEntity,
    val totalCount: Int,
    val sentCount: Int,
    val pendingCount: Int,
    val failedCount: Int,
    val skippedCount: Int,
) {
    val processedCount: Int
        get() = sentCount + failedCount + skippedCount

    val progressFraction: Float
        get() = if (totalCount == 0) 0f else processedCount.toFloat() / totalCount.toFloat()

    val successRatePercent: Int
        get() = if (processedCount == 0) 0 else ((sentCount * 100f) / processedCount).toInt()
}
