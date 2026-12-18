package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.importer.PhoneUtils
import com.example.data.local.CampaignStatus
import com.example.data.local.CampaignSummary
import com.example.ui.components.CampaignStatusBadge
import com.example.ui.components.HiddenHistoryModeCard
import com.example.ui.components.formatDurationSeconds
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.LocalStatusColors

@Composable
fun CampaignsScreen(
    summaries: List<CampaignSummary>,
    isDefaultSmsApp: Boolean,
    onRequestDefaultSmsApp: () -> Unit,
    onOpenDefaultAppsSettings: () -> Unit,
    onCreateNew: () -> Unit,
    onResumeOrStart: (Long) -> Unit,
    onPause: () -> Unit,
    onOpenReports: (Long) -> Unit,
    onEditCampaign: (CampaignSummary) -> Unit,
    onResetCampaign: (Long) -> Unit,
    onDeleteCampaign: (Long) -> Unit,
    onDownloadSampleCsv: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var campaignPendingDelete by remember { mutableStateOf<CampaignSummary?>(null) }

    val totalSentAll = remember(summaries) { summaries.sumOf { it.sentCount } }
    val totalPendingAll = remember(summaries) { summaries.sumOf { it.pendingCount } }
    val activeOrPaused = remember(summaries) {
        summaries.count { it.campaign.status == CampaignStatus.RUNNING || it.campaign.status == CampaignStatus.PAUSED }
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                HeroDashboardCard(
                    totalCampaigns = summaries.size,
                    totalSent = totalSentAll,
                    totalPending = totalPendingAll,
                    activeCount = activeOrPaused,
                    onCreateNew = onCreateNew,
                )
            }

            item {
                HiddenHistoryModeCard(
                    isDefaultSmsApp = isDefaultSmsApp,
                    onRequestDefaultSmsApp = onRequestDefaultSmsApp,
                    onOpenDefaultAppsSettings = onOpenDefaultAppsSettings,
                )
            }

            if (summaries.isEmpty()) {
                item {
                    EmptyCampaignsCard(
                        onCreateNew = onCreateNew,
                        onDownloadSampleCsv = onDownloadSampleCsv,
                    )
                }
            } else {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "کمپین‌ها و صف‌های ارسال (${PhoneUtils.formatPersianDigits(summaries.size)})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        TextButton(onClick = onDownloadSampleCsv) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("نمونه CSV")
                        }
                    }
                }

                items(summaries, key = { it.campaign.id }) { summary ->
                    CampaignSummaryCard(
                        summary = summary,
                        onResumeOrStart = { onResumeOrStart(summary.campaign.id) },
                        onPause = onPause,
                        onOpenReports = { onOpenReports(summary.campaign.id) },
                        onEdit = { onEditCampaign(summary) },
                        onReset = { onResetCampaign(summary.campaign.id) },
                        onDelete = { campaignPendingDelete = summary },
                    )
                }
            }
        }
    }

    campaignPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { campaignPendingDelete = null },
            title = { Text("حذف کمپین") },
            text = {
                Text("آیا از حذف کمپین «${target.campaign.title}» و تمام گزارش‌های آن مطمئن هستید؟")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCampaign(target.campaign.id)
                        campaignPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text("حذف")
                }
            },
            dismissButton = {
                TextButton(onClick = { campaignPendingDelete = null }) {
                    Text("انصراف")
                }
            },
        )
    }
}

@Composable
private fun HeroDashboardCard(
    totalCampaigns: Int,
    totalSent: Int,
    totalPending: Int,
    activeCount: Int,
    onCreateNew: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        primary,
                        Color(0xFF0D5C56),
                    ),
                ),
            )
            .drawBehind {
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = size.height * 0.65f,
                    center = Offset(size.width * 0.1f, size.height * 0.2f),
                )
                drawCircle(
                    color = tertiary.copy(alpha = 0.18f),
                    radius = size.height * 0.45f,
                    center = Offset(size.width * 0.92f, size.height * 0.85f),
                )
            }
            .padding(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "مدیریت ارسال پیامک",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "ایمپورت اکسل و CSV، زمان‌بندی دقیق و ادامه خودکار از نفر باقی‌مانده",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HeroStatChip(
                    label = "ارسال‌شده",
                    value = PhoneUtils.formatPersianDigits(totalSent),
                    modifier = Modifier.weight(1f),
                )
                HeroStatChip(
                    label = "در صف انتظار",
                    value = PhoneUtils.formatPersianDigits(totalPending),
                    modifier = Modifier.weight(1f),
                )
                HeroStatChip(
                    label = "کمپین فعال",
                    value = PhoneUtils.formatPersianDigits(if (totalCampaigns == 0) 0 else activeCount),
                    modifier = Modifier.weight(1f),
                )
            }

            Button(
                onClick = onCreateNew,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = primary,
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("hero_create_campaign_button"),
            ) {
                Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "ایجاد کمپین جدید از اکسل / CSV",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun HeroStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.14f),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
private fun EmptyCampaignsCard(
    onCreateNew: () -> Unit,
    onDownloadSampleCsv: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sms,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(36.dp),
                )
            }
            Text(
                text = "هنوز کمپینی ساخته نشده است",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "فایل اکسل (.xlsx) یا CSV شماره‌ها را وارد کنید، متن پیامک و فاصله زمانی را مشخص کنید تا به ترتیب برای همه ارسال شود. در صورت توقف یا بستن برنامه، ادامه لیست حفظ می‌شود.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onCreateNew,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("empty_create_campaign_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("شروع کمپین")
                }
                OutlinedButton(
                    onClick = onDownloadSampleCsv,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("فایل نمونه")
                }
            }
        }
    }
}

@Composable
private fun CampaignSummaryCard(
    summary: CampaignSummary,
    onResumeOrStart: () -> Unit,
    onPause: () -> Unit,
    onOpenReports: () -> Unit,
    onEdit: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit,
) {
    val statusColors = LocalStatusColors.current
    val campaign = summary.campaign
    var menuExpanded by remember { mutableStateOf(false) }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = campaign.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    CampaignStatusBadge(status = campaign.status)
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "گزینه‌های بیشتر",
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("ویرایش تنظیمات و متن") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("بازنشانی وضعیت کل لیست") },
                            leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onReset()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("حذف کمپین", color = MaterialTheme.colorScheme.error) },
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

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = campaign.messageTemplate,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "پیشرفت: ${PhoneUtils.formatPersianDigits(summary.processedCount)} از ${PhoneUtils.formatPersianDigits(summary.totalCount)}",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(
                        text = "${PhoneUtils.formatPersianDigits((summary.progressFraction * 100).toInt())}٪",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                LinearProgressIndicator(
                    progress = { summary.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (campaign.status == CampaignStatus.COMPLETED) statusColors.sent else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiniCounterPill(
                    label = "موفق",
                    count = summary.sentCount,
                    color = statusColors.sent,
                    modifier = Modifier.weight(1f),
                )
                MiniCounterPill(
                    label = "باقی‌مانده",
                    count = summary.pendingCount,
                    color = statusColors.pending,
                    modifier = Modifier.weight(1f),
                )
                MiniCounterPill(
                    label = "ناموفق",
                    count = summary.failedCount,
                    color = statusColors.failed,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "فاصله: ${formatDurationSeconds(campaign.intervalSeconds)} • ${campaign.simLabel.ifBlank { "پیش‌فرض" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (campaign.scheduledStartMillis != null && campaign.status == CampaignStatus.SCHEDULED) {
                    Text(
                        text = "شروع: ${formatTimestamp(campaign.scheduledStartMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when {
                    campaign.status == CampaignStatus.RUNNING -> {
                        FilledTonalButton(
                            onClick = onPause,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("campaign_pause_button_${campaign.id}"),
                        ) {
                            Icon(Icons.Rounded.Pause, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("توقف موقت")
                        }
                    }
                    summary.pendingCount > 0 -> {
                        Button(
                            onClick = onResumeOrStart,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("campaign_resume_button_${campaign.id}"),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (summary.processedCount > 0) "ادامه از باقی‌مانده" else "شروع ارسال")
                        }
                    }
                    else -> {
                        FilledTonalButton(
                            onClick = onOpenReports,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.MarkEmailRead, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("پایان یافته")
                        }
                    }
                }

                OutlinedButton(
                    onClick = onOpenReports,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("campaign_report_button_${campaign.id}"),
                ) {
                    Icon(Icons.Rounded.Assessment, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("گزارش و مدیریت")
                }
            }
        }
    }
}

@Composable
private fun MiniCounterPill(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.1f),
        shape = RoundedCornerShape(10.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$label: ",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = PhoneUtils.formatPersianDigits(count),
                style = MaterialTheme.typography.labelMedium,
                color = color,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
