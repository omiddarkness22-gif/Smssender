package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.importer.ParsedContactTable
import com.example.data.importer.PhoneUtils
import com.example.data.local.CampaignEntity
import com.example.data.local.CampaignSummary
import com.example.data.local.RecipientEntity
import com.example.data.local.RecipientStatus
import com.example.engine.SmsIntentLauncher
import com.example.ui.components.CampaignStatusBadge
import com.example.ui.components.ImportColumnMappingDialog
import com.example.ui.components.LtrPhoneText
import com.example.ui.components.PasteNumbersDialog
import com.example.ui.components.ProgressRing
import com.example.ui.components.RecipientStatusBadge
import com.example.ui.components.formatShortTime
import com.example.ui.theme.LocalStatusColors

private enum class ReportFilter(val label: String) {
    ALL("همه"),
    SENT("ارسال شده"),
    PENDING("در انتظار"),
    FAILED("ناموفق"),
    SKIPPED("رد شده"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(
    allSummaries: List<CampaignSummary>,
    selectedSummary: CampaignSummary?,
    recipients: List<RecipientEntity>,
    pendingImportTable: ParsedContactTable?,
    onSelectCampaign: (Long) -> Unit,
    onStartOrResumeQueue: (Long) -> Unit,
    onRetryFailed: (Long) -> Unit,
    onRetrySkipped: (Long) -> Unit,
    onResetCampaign: (Long) -> Unit,
    onExportCsv: (CampaignEntity, Uri) -> Unit,
    onImportFileForCampaign: (Uri) -> Unit,
    onDismissImportPreview: () -> Unit,
    onConfirmImportMappingForCampaign: (campaignId: Long, phoneCol: Int, nameCol: Int?, skipHeader: Boolean) -> Unit,
    onPasteNumbersForCampaign: (campaignId: Long, rawText: String) -> Unit,
    onUpdateRecipient: (RecipientEntity, phone: String, name: String) -> Unit,
    onSetRecipientPending: (RecipientEntity) -> Unit,
    onMarkRecipientManualStatus: (RecipientEntity, RecipientStatus) -> Unit,
    onDeleteRecipient: (Long) -> Unit,
    onCreateNew: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(ReportFilter.ALL) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showAddOptions by remember { mutableStateOf(false) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var editingRecipient by remember { mutableStateOf<RecipientEntity?>(null) }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        val campaign = selectedSummary?.campaign
        if (uri != null && campaign != null) {
            onExportCsv(campaign, uri)
        }
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onImportFileForCampaign(uri)
        }
    }

    val filteredRecipients = remember(recipients, selectedFilter, searchQuery) {
        recipients.filter { item ->
            val matchesFilter = when (selectedFilter) {
                ReportFilter.ALL -> true
                ReportFilter.SENT -> item.status == RecipientStatus.SENT
                ReportFilter.PENDING -> item.status == RecipientStatus.PENDING
                ReportFilter.FAILED -> item.status == RecipientStatus.FAILED
                ReportFilter.SKIPPED -> item.status == RecipientStatus.SKIPPED
            }
            val q = PhoneUtils.toAsciiDigits(searchQuery.trim())
            val matchesQuery = q.isEmpty() ||
                item.phoneNumber.contains(q, ignoreCase = true) ||
                item.contactName.contains(searchQuery.trim(), ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (allSummaries.isEmpty() || selectedSummary == null) {
                item {
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Assessment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp),
                            )
                            Text("هنوز گزارشی وجود ندارد", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "پس از ساخت اولین کمپین، گزارش دقیق ارسال هر شماره در این بخش قابل مشاهده و مدیریت است.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = onCreateNew) {
                                Text("ایجاد کمپین")
                            }
                        }
                    }
                }
            } else {
                val campaign = selectedSummary.campaign

                // Campaign selector chips
                if (allSummaries.size > 1) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            allSummaries.forEach { summary ->
                                FilterChip(
                                    selected = summary.campaign.id == campaign.id,
                                    onClick = { onSelectCampaign(summary.campaign.id) },
                                    label = {
                                        Text(
                                            text = summary.campaign.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }

                // Report Analytics Card
                item {
                    ReportAnalyticsCard(summary = selectedSummary)
                }

                // Management Actions
                item {
                    ElevatedCard(shape = RoundedCornerShape(18.dp)) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "مدیریت و خروجی",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (selectedSummary.pendingCount > 0) {
                                    Button(
                                        onClick = { onStartOrResumeQueue(campaign.id) },
                                        modifier = Modifier.testTag("report_resume_button"),
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("ادامه ارسال")
                                    }
                                }

                                if (selectedSummary.failedCount > 0) {
                                    FilledTonalButton(
                                        onClick = { onRetryFailed(campaign.id) },
                                        modifier = Modifier.testTag("retry_failed_button"),
                                    ) {
                                        Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("ارسال مجدد ناموفق‌ها (${PhoneUtils.formatPersianDigits(selectedSummary.failedCount)})")
                                    }
                                }

                                if (selectedSummary.skippedCount > 0) {
                                    OutlinedButton(onClick = { onRetrySkipped(campaign.id) }) {
                                        Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("بازگشت ردشده‌ها")
                                    }
                                }

                                OutlinedButton(
                                    onClick = { showAddOptions = true },
                                    modifier = Modifier.testTag("report_add_contacts_button"),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("افزودن شماره")
                                }

                                OutlinedButton(
                                    onClick = {
                                        val safeName = campaign.title.replace(" ", "_")
                                        exportCsvLauncher.launch("report_$safeName.csv")
                                    },
                                    modifier = Modifier.testTag("export_csv_button"),
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("خروجی اکسل/CSV")
                                }

                                OutlinedButton(onClick = { showResetConfirm = true }) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("بازنشانی")
                                }
                            }
                        }
                    }
                }

                // Search and Filter
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("جستجوی شماره یا نام مخاطب...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_search_input"),
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ReportFilter.entries.forEach { filter ->
                                val count = when (filter) {
                                    ReportFilter.ALL -> selectedSummary.totalCount
                                    ReportFilter.SENT -> selectedSummary.sentCount
                                    ReportFilter.PENDING -> selectedSummary.pendingCount
                                    ReportFilter.FAILED -> selectedSummary.failedCount
                                    ReportFilter.SKIPPED -> selectedSummary.skippedCount
                                }
                                FilterChip(
                                    selected = selectedFilter == filter,
                                    onClick = { selectedFilter = filter },
                                    label = {
                                        Text("${filter.label} (${PhoneUtils.formatPersianDigits(count)})")
                                    },
                                )
                            }
                        }
                    }
                }

                if (filteredRecipients.isEmpty()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "موردی مطابق فیلتر انتخاب‌شده یافت نشد.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp),
                            )
                        }
                    }
                } else {
                    items(filteredRecipients, key = { it.id }) { recipient ->
                        RecipientReportRow(
                            recipient = recipient,
                            onEdit = { editingRecipient = recipient },
                            onRetry = { onSetRecipientPending(recipient) },
                            onMarkSent = { onMarkRecipientManualStatus(recipient, RecipientStatus.SENT) },
                            onMarkFailed = { onMarkRecipientManualStatus(recipient, RecipientStatus.FAILED) },
                            onSendSingle = {
                                val body = PhoneUtils.renderMessage(
                                    campaign.messageTemplate,
                                    recipient.contactName,
                                    recipient.phoneNumber,
                                )
                                SmsIntentLauncher.launchSmsComposer(context, recipient.phoneNumber, body)
                            },
                            onDelete = { onDeleteRecipient(recipient.id) },
                        )
                    }
                }
            }
        }
    }

    if (showResetConfirm && selectedSummary != null) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("بازنشانی کمپین") },
            text = { Text("وضعیت تمام شماره‌ها به «در انتظار» برمی‌گردد تا از ابتدا ارسال شوند. ادامه می‌دهید؟") },
            confirmButton = {
                Button(
                    onClick = {
                        onResetCampaign(selectedSummary.campaign.id)
                        showResetConfirm = false
                    },
                ) {
                    Text("بازنشانی")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("انصراف")
                }
            },
        )
    }

    if (showAddOptions && selectedSummary != null) {
        AlertDialog(
            onDismissRequest = { showAddOptions = false },
            title = { Text("افزودن شماره جدید به کمپین") },
            text = { Text("شماره‌های جدید بدون تکراری‌شدن با شماره‌های قبلی به انتهای صف اضافه می‌شوند.") },
            confirmButton = {
                Button(
                    onClick = {
                        showAddOptions = false
                        importFileLauncher.launch(
                            arrayOf(
                                "text/csv",
                                "text/comma-separated-values",
                                "text/plain",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "*/*",
                            ),
                        )
                    },
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("فایل اکسل / CSV")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showAddOptions = false
                        showPasteDialog = true
                    },
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("ورود دستی")
                }
            },
        )
    }

    if (showPasteDialog && selectedSummary != null) {
        PasteNumbersDialog(
            onDismiss = { showPasteDialog = false },
            onConfirm = { raw ->
                onPasteNumbersForCampaign(selectedSummary.campaign.id, raw)
                showPasteDialog = false
            },
        )
    }

    if (pendingImportTable != null && selectedSummary != null) {
        ImportColumnMappingDialog(
            table = pendingImportTable,
            onDismiss = onDismissImportPreview,
            onConfirm = { phoneCol, nameCol, skipHeader ->
                onConfirmImportMappingForCampaign(selectedSummary.campaign.id, phoneCol, nameCol, skipHeader)
            },
        )
    }

    editingRecipient?.let { target ->
        EditRecipientDialog(
            recipient = target,
            onDismiss = { editingRecipient = null },
            onSave = { phone, name ->
                onUpdateRecipient(target, phone, name)
                editingRecipient = null
            },
        )
    }
}

@Composable
private fun ReportAnalyticsCard(summary: CampaignSummary) {
    val statusColors = LocalStatusColors.current
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = summary.campaign.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    CampaignStatusBadge(status = summary.campaign.status)
                    Text(
                        text = "نرخ موفقیت: ${PhoneUtils.formatPersianDigits(summary.successRatePercent)}٪",
                        style = MaterialTheme.typography.labelLarge,
                        color = statusColors.sent,
                    )
                }

                ProgressRing(
                    progress = summary.progressFraction,
                    ringColor = statusColors.sent,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    size = 78.dp,
                    strokeWidth = 7.dp,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${PhoneUtils.formatPersianDigits(summary.processedCount)}/${PhoneUtils.formatPersianDigits(summary.totalCount)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReportStatBox("ارسال شده", summary.sentCount, statusColors.sent, Modifier.weight(1f))
                ReportStatBox("در انتظار", summary.pendingCount, statusColors.pending, Modifier.weight(1f))
                ReportStatBox("ناموفق", summary.failedCount, statusColors.failed, Modifier.weight(1f))
                ReportStatBox("رد شده", summary.skippedCount, statusColors.skipped, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ReportStatBox(
    label: String,
    value: Int,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.1f),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = PhoneUtils.formatPersianDigits(value),
                style = MaterialTheme.typography.titleMedium,
                color = color,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun RecipientReportRow(
    recipient: RecipientEntity,
    onEdit: () -> Unit,
    onRetry: () -> Unit,
    onMarkSent: () -> Unit,
    onMarkFailed: () -> Unit,
    onSendSingle: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "#${PhoneUtils.formatPersianDigits(recipient.positionIndex + 1)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = recipient.contactName.ifBlank { "مخاطب" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                LtrPhoneText(
                    phone = recipient.phoneNumber,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RecipientStatusBadge(status = recipient.status)
                    if (recipient.sentAtMillis != null) {
                        Text(
                            text = "ساعت ${formatShortTime(recipient.sentAtMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                recipient.errorNote?.takeIf { it.isNotBlank() }?.let { note ->
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "مدیریت مخاطب")
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("ارسال پیامک تکی") },
                        leadingIcon = { Icon(Icons.Rounded.Send, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onSendSingle()
                        },
                    )
                    if (recipient.status != RecipientStatus.PENDING) {
                        DropdownMenuItem(
                            text = { Text("بازگشت به صف انتظار") },
                            leadingIcon = { Icon(Icons.Rounded.Replay, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onRetry()
                            },
                        )
                    }
                    if (recipient.status != RecipientStatus.SENT) {
                        DropdownMenuItem(
                            text = { Text("تغییر وضعیت به ارسال‌شده") },
                            leadingIcon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onMarkSent()
                            },
                        )
                    }
                    if (recipient.status != RecipientStatus.FAILED) {
                        DropdownMenuItem(
                            text = { Text("تغییر وضعیت به ناموفق") },
                            leadingIcon = { Icon(Icons.Rounded.Error, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onMarkFailed()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("ویرایش شماره یا نام") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("حذف از لیست", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun EditRecipientDialog(
    recipient: RecipientEntity,
    onDismiss: () -> Unit,
    onSave: (phone: String, name: String) -> Unit,
) {
    var phone by remember(recipient) { mutableStateOf(recipient.phoneNumber) }
    var name by remember(recipient) { mutableStateOf(recipient.contactName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ویرایش مخاطب") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("نام مخاطب") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("شماره تلفن") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(phone, name) },
                enabled = phone.isNotBlank(),
            ) {
                Text("ذخیره")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        },
    )
}
