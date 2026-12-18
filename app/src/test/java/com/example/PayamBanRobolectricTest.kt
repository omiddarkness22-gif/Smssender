package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.importer.ContactFileImporter
import com.example.data.local.AppDatabase
import com.example.data.local.CampaignStatus
import com.example.data.local.RecipientStatus
import com.example.data.repository.CampaignRepository
import com.example.data.repository.DraftRecipientInput
import com.example.engine.CampaignDispatchEngine
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PayamBanRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: CampaignRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = CampaignRepository(db.campaignDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `resume strictly continues from next pending recipient without re-sending sent ones`() = runTest {
        val campaignId = repository.createCampaign(
            title = "کمپین تست",
            messageTemplate = "سلام {name}",
            intervalSeconds = 10,
            batchSize = 0,
            batchCooldownMinutes = 5,
            scheduledStartMillis = null,
            restStartMinuteOfDay = null,
            restEndMinuteOfDay = null,
            simSubscriptionId = 2,
            simLabel = "سیم‌کارت ۲",
            recipients = listOf(
                DraftRecipientInput("09121111111", "09121111111", "نفر اول"),
                DraftRecipientInput("09122222222", "09122222222", "نفر دوم"),
                DraftRecipientInput("09123333333", "09123333333", "نفر سوم"),
            ),
            startImmediately = true,
        )

        val first = repository.getNextPendingRecipient(campaignId)
        assertNotNull(first)
        assertEquals("09121111111", first!!.phoneNumber)

        repository.markRecipientOutcome(first, RecipientStatus.SENT)
        repository.setCampaignStatus(campaignId, CampaignStatus.PAUSED)

        // Resume after pause/interruption
        repository.setCampaignStatus(campaignId, CampaignStatus.RUNNING)
        val nextAfterResume = repository.getNextPendingRecipient(campaignId)
        assertNotNull(nextAfterResume)
        assertEquals("09122222222", nextAfterResume!!.phoneNumber)
    }

    @Test
    fun `live dispatch settings update interval, rest window, and selected SIM`() = runTest {
        val campaignId = repository.createCampaign(
            title = "کمپین دو سیم",
            messageTemplate = "متن تست",
            intervalSeconds = 30,
            batchSize = 10,
            batchCooldownMinutes = 5,
            scheduledStartMillis = null,
            restStartMinuteOfDay = null,
            restEndMinuteOfDay = null,
            simSubscriptionId = null,
            simLabel = "پیش‌فرض",
            recipients = listOf(DraftRecipientInput("09120000000", "09120000000", "تست")),
            startImmediately = false,
        )

        repository.updateLiveDispatchSettings(
            campaignId = campaignId,
            intervalSeconds = 95,
            batchSize = 25,
            batchCooldownMinutes = 12,
            restStartMinuteOfDay = 13 * 60 + 30,
            restEndMinuteOfDay = 16 * 60 + 15,
            simSubscriptionId = 7,
            simLabel = "سیم‌کارت ۲ - ایرانسل",
        )

        val updated = repository.getCampaign(campaignId)
        assertNotNull(updated)
        assertEquals(95, updated!!.intervalSeconds)
        assertEquals(25, updated.batchSize)
        assertEquals(12, updated.batchCooldownMinutes)
        assertEquals(13 * 60 + 30, updated.restStartMinuteOfDay)
        assertEquals(16 * 60 + 15, updated.restEndMinuteOfDay)
        assertEquals(7, updated.simSubscriptionId)
        assertEquals("سیم‌کارت ۲ - ایرانسل", updated.simLabel)
    }

    @Test
    fun `manual rest window supports both same-day and overnight ranges`() {
        // Same-day range: 13:30 (810) to 15:15 (915)
        assertFalse(CampaignDispatchEngine.isMinuteInRestRange(13 * 60 + 29, 13 * 60 + 30, 15 * 60 + 15))
        assertTrue(CampaignDispatchEngine.isMinuteInRestRange(13 * 60 + 30, 13 * 60 + 30, 15 * 60 + 15))
        assertTrue(CampaignDispatchEngine.isMinuteInRestRange(14 * 60 + 45, 13 * 60 + 30, 15 * 60 + 15))
        assertFalse(CampaignDispatchEngine.isMinuteInRestRange(15 * 60 + 15, 13 * 60 + 30, 15 * 60 + 15))

        // Overnight range: 22:30 (1350) to 07:00 (420)
        assertFalse(CampaignDispatchEngine.isMinuteInRestRange(22 * 60 + 29, 22 * 60 + 30, 7 * 60))
        assertTrue(CampaignDispatchEngine.isMinuteInRestRange(22 * 60 + 30, 22 * 60 + 30, 7 * 60))
        assertTrue(CampaignDispatchEngine.isMinuteInRestRange(2 * 60 + 15, 22 * 60 + 30, 7 * 60))
        assertFalse(CampaignDispatchEngine.isMinuteInRestRange(7 * 60, 22 * 60 + 30, 7 * 60))
    }

    @Test
    fun `default sms role helper safely checks status and builds valid switch intent`() {
        assertFalse(com.example.engine.DefaultSmsRoleHelper.isDefaultSmsApp(context))
        val requestIntent = com.example.engine.DefaultSmsRoleHelper.createRequestDefaultSmsIntent(context)
        assertNotNull(requestIntent)
        val settingsIntent = com.example.engine.DefaultSmsRoleHelper.createDefaultAppsSettingsIntent()
        assertNotNull(settingsIntent.action)
    }

    @Test
    fun `xlsx importer parses shared strings and numeric phone cells`() = runTest {
        val xlsxFile = File(context.cacheDir, "contacts.xlsx")
        ZipOutputStream(FileOutputStream(xlsxFile)).use { zos ->
            zos.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="3" uniqueCount="3">
                    <si><t>نام</t></si>
                    <si><t>موبایل</t></si>
                    <si><t>رضا کریمی</t></si>
                </sst>
                """.trimIndent().toByteArray(Charsets.UTF_8),
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                    <sheetData>
                        <row r="1">
                            <c r="A1" t="s"><v>0</v></c>
                            <c r="B1" t="s"><v>1</v></c>
                        </row>
                        <row r="2">
                            <c r="A2" t="s"><v>2</v></c>
                            <c r="B2"><v>9123456789</v></c>
                        </row>
                    </sheetData>
                </worksheet>
                """.trimIndent().toByteArray(Charsets.UTF_8),
            )
            zos.closeEntry()
        }

        val tableResult = ContactFileImporter.parseUri(context, Uri.fromFile(xlsxFile))
        assertTrue(tableResult.isSuccess)
        val table = tableResult.getOrThrow()
        assertTrue(table.hasHeaderRow)
        assertEquals(1, table.suggestedPhoneColumn)
        assertEquals(0, table.suggestedNameColumn)

        val extracted = ContactFileImporter.extractRecipients(table, 1, 0, true)
        assertEquals(1, extracted.validRecipients.size)
        assertEquals("09123456789", extracted.validRecipients[0].phoneNumber)
        assertEquals("رضا کریمی", extracted.validRecipients[0].contactName)
    }
}
