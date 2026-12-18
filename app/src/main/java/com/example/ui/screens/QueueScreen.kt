package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.importer.PhoneUtils
import com.example.data.local.CampaignSummary
import com.example.data.local.RecipientEntity
import com.example.data.local.RecipientStatus
import com.example.engine.QueuePhase
import com.example.engine.QueueUiState
import com.example.engine.SimCardInfo
import com.example.ui.components.HiddenHistoryModeCard
import com.example.ui.components.LiveDispatchSettingsDialog
import com.example.ui.components.LtrPhoneText
import com.example.ui.components.ProgressRing
import com.example.ui.components.formatDurationSeconds
import com.example.ui.components.formatMinuteOfDay
import com.example.ui.theme.LocalStatusColors

@Composable
fun QueueScreen(
    queueState: QueueUiState,
    activeSummary: CampaignSummary?,
    recipients: List<RecipientEntity>,
    allSummaries: List<CampaignSummary>,
    availableSimCards: List<SimCardInfo>,
    hasSmsPermission: Boolean,
    hasPhonePermission: Boolean,
    isDefaultSmsApp: Boolean,
    onRequestSmsPermission: () -> Unit,
    onRequestPhonePermission: () -> Unit,
    onRequestDefaultSmsApp: () -> Unit,
    onOpenDefaultAppsSettings: () -> Unit,
    onUpdateLiveSettings: (
        campaignId: Long,
        intervalSeconds: Int,
        batchSize: Int,
        batchCooldownMinutes: Int,
        restStartMinuteOfDay: Int?,
        restEndMinuteOfDay: Int?,
        simSubscriptionId: Int?,
        simLabel: String,
    ) -> Unit,
    onStartOrResume: (campaignId: Long, ignoreWindowOnce: Boolean) -> Unit,
    onPause: () -> Unit,
    onDispatchNow: () -> Unit,
    onOpenReports: (Long) -> Unit,
    onCreateNew: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showLiveSettingsDialog by remember { mutableStateOf(false) }

    val upcomingPending = remember(recipients, queueState.currentRecipient) {
        recipients
            .filter { it.status == RecipientStatus.PENDING && it.id != queueState.currentRecipient?.id }
            .take(8)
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
            if (!hasSmsPermission) {
                item {
                    SmsPermissionBannerCard(onRequestPermission = onRequestSmsPermission)
                }
            }

            item {
                HiddenHistoryModeCard(
                    isDefaultSmsApp = isDefaultSmsApp,
                    onRequestDefaultSmsApp = onRequestDefaultSmsApp,
                    onOpenDefaultAppsSettings = onOpenDefaultAppsSettings,
                )
            }

            if (activeSummary == null) {
                item {
                    NoActiveQueueCard(
                        availableCampaigns = allSummaries.filter { it.pendingCount > 0 },
                        onStartCampaign = { onStartOrResume(it, false) },
                        onCreateNew = onCreateNew,
                    )
                }
            } else {
                val campaign = activeSummary.campaign

                item {
                    QueueHeaderProgressCard(
                        summary = activeSummary,
                        onOpenLiveSettings = { showLiveSettingsDialog = true },
                    )
                }

                item {
                    AnimatedContent(
                        targetState = queueState.phase,
                        label = "queue_phase_transition",
                    ) { phase ->
                        ActiveRecipientStageCard(
                            phase = phase,
                            summary = activeSummary,
                            queueState = queueState,
                            onStartOrResume = { ignoreWindow ->
                                onStartOrResume(campaign.id, ignoreWindow)
                            },
                            onPause = onPause,
                            onDispatchNow = onDispatchNow,
                            onOpenReports = { onOpenReports(campaign.id) },
                        )
                    }
                }

                if (upcomingPending.isNotEmpty()) {
                    item {
                        Text(
                            text = "نفرهای بعدی در صف (${PhoneUtils.formatPersianDigits(activeSummary.pendingCount)} باقی‌مانده)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    items(upcomingPending, key = { it.id }) { item ->
                        UpcomingRecipientRow(item = item)
                    }
                }
            }
        }
    }

    if (showLiveSettingsDialog && activeSummary != null) {
        LiveDispatchSettingsDialog(
            campaign = activeSummary.campaign,
            availableSimCards = availableSimCards,
            hasPhonePermission = hasPhonePermission,
            onRequestPhonePermission = onRequestPhonePermission,
            onDismiss = { showLiveSettingsDialog = false },
            onSave = { interval, batch, cooldown, restStart, restEnd, simId, simLabel ->
                onUpdateLiveSettings(
                    activeSummary.campaign.id,
                    interval,
                    batch,
                    cooldown,
                    restStart,
                    restEnd,
                    simId,
                    simLabel,
                )
                showLiveSettingsDialog = false
            },
        )
    }
}

@Composable
private fun SmsPermissionBannerCard(onRequestPermission: () -> Unit) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "نیاز به مجوز ارسال خودکار پیامک",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                        text = "برای ارسال مستقیم پیامک در پس‌زمینه بدون نیاز به تأیید دستی، دسترسی پیامک (SEND_SMS) را فعال کنید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
            Button(
                onClick = onRequestPermission,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("grant_sms_permission_button"),
            ) {
                Text("اعطای مجوز ارسال پیامک")
            }
        }
    }
}

@Composable
private fun NoActiveQueueCard(
    availableCampaigns: List<CampaignSummary>,
    onStartCampaign: (Long) -> Unit,
    onCreateNew: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HourglassTop,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Column {
                    Text(
                        text = "صف فعالی در حال اجرا نیست",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "یکی از کمپین‌های زیر را برای ارسال خودکار در پس‌زمینه انتخاب کنید",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (availableCampaigns.isEmpty()) {
                Text(
                    text = "هیچ کمپینی با شماره در انتظار وجود ندارد. یک کمپین جدید بسازید.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onCreateNew,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("ایجاد کمپین جدید")
                }
            } else {
                availableCampaigns.forEach { summary ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = summary.campaign.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${PhoneUtils.formatPersianDigits(summary.pendingCount)} شماره باقی‌مانده از ${PhoneUtils.formatPersianDigits(summary.totalCount)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = { onStartCampaign(summary.campaign.id) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(if (summary.processedCount > 0) "ادامه" else "شروع")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueHeaderProgressCard(
    summary: CampaignSummary,
    onOpenLiveSettings: () -> Unit,
) {
    val statusColors = LocalStatusColors.current
    val campaign = summary.campaign
    val estimatedSeconds = summary.pendingCount * campaign.intervalSeconds
    val simDisplay = campaign.simLabel.ifBlank { "سیم‌کارت پیش‌فرض" }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ProgressRing(
                    progress = summary.progressFraction,
                    ringColor = statusColors.sent,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    size = 74.dp,
                    strokeWidth = 7.dp,
                ) {
                    Text(
                        text = "${PhoneUtils.formatPersianDigits((summary.progressFraction * 100).toInt())}٪",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = campaign.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${PhoneUtils.formatPersianDigits(summary.sentCount)} ارسال‌شده • ${PhoneUtils.formatPersianDigits(summary.pendingCount)} باقی‌مانده • ${PhoneUtils.formatPersianDigits(summary.failedCount)} ناموفق",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (summary.pendingCount > 0) {
                        Text(
                            text = "زمان تخمینی باقی‌مانده: ${formatDurationSeconds(estimatedSeconds)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.SimCard, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(simDisplay, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            text = "فاصله: ${formatDurationSeconds(campaign.intervalSeconds)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    if (campaign.restStartMinuteOfDay != null && campaign.restEndMinuteOfDay != null) {
                        Text(
                            text = "استراحت روزانه: از ${formatMinuteOfDay(campaign.restStartMinuteOfDay)} تا ${formatMinuteOfDay(campaign.restEndMinuteOfDay)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    FilledTonalButton(
                        onClick = onOpenLiveSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("live_settings_button"),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تغییر دستی فاصله، استراحت یا سیم‌کارت")
                    }
                }
            }

            Surface(
                color = statusColors.sentContainer.copy(alpha = 0.65f),
                shape = RoundedCornerShape(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = statusColors.sent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "ارسال خودکار در پس‌زمینه: حتی با قفل شدن صفحه یا خروج از برنامه، پیامک‌ها طبق زمان‌بندی ارسال می‌شوند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveRecipientStageCard(
    phase: QueuePhase,
    summary: CampaignSummary,
    queueState: QueueUiState,
    onStartOrResume: (ignoreWindowOnce: Boolean) -> Unit,
    onPause: () -> Unit,
    onDispatchNow: () -> Unit,
    onOpenReports: () -> Unit,
) {
    val statusColors = LocalStatusColors.current
    val recipient = queueState.currentRecipient
    val campaign = summary.campaign

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            queueState.statusBanner?.let { banner ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = banner,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            if (phase == QueuePhase.COMPLETED || recipient == null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TaskAlt,
                        contentDescription = null,
                        tint = statusColors.sent,
                        modifier = Modifier.size(56.dp),
                    )
                    Text(
                        text = "ارسال خودکار لیست تکمیل شد!",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${PhoneUtils.formatPersianDigits(summary.sentCount)} از ${PhoneUtils.formatPersianDigits(summary.totalCount)} پیامک با موفقیت ارسال شد.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onOpenReports,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Assessment, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("مشاهده گزارش کامل")
                    }
                }
                return@Column
            }

            // Recipient Info
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "مخاطب شماره #${PhoneUtils.formatPersianDigits(recipient.positionIndex + 1)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = recipient.contactName.ifBlank { "بدون نام" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    LtrPhoneText(
                        phone = recipient.phoneNumber,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            val renderedMessage = remember(campaign.messageTemplate, recipient.contactName, recipient.phoneNumber) {
                PhoneUtils.renderMessage(campaign.messageTemplate, recipient.contactName, recipient.phoneNumber)
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = renderedMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                )
            }

            when (phase) {
                QueuePhase.COUNTDOWN, QueuePhase.COOLDOWN -> {
                    val total = queueState.totalCountdownSeconds.coerceAtLeast(1)
                    val progress = queueState.countdownSeconds.toFloat() / total.toFloat()
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ProgressRing(
                            progress = progress,
                            ringColor = if (phase == QueuePhase.COOLDOWN) statusColors.pending else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            size = 96.dp,
                            strokeWidth = 8.dp,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = PhoneUtils.formatPersianDigits(queueState.countdownSeconds),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "ثانیه",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = onDispatchNow,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("dispatch_now_button"),
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("ارسال فوری")
                            }
                            OutlinedButton(
                                onClick = onPause,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("queue_pause_button"),
                            ) {
                                Icon(Icons.Rounded.Pause, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("توقف موقت")
                            }
                        }
                    }
                }

                QueuePhase.SENDING -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(48.dp),
                            strokeWidth = 4.dp,
                        )
                        Text(
                            text = "در حال ارسال خودکار از طریق سیم‌کارت و دریافت تأییدیه شبکه...",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        OutlinedButton(
                            onClick = onPause,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Pause, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("توقف موقت پس از این پیام")
                        }
                    }
                }

                QueuePhase.WAITING_WINDOW -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { onStartOrResume(true) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("ارسال در زمان استراحت")
                        }
                        OutlinedButton(
                            onClick = onPause,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Pause, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("توقف")
                        }
                    }
                }

                QueuePhase.PAUSED, QueuePhase.IDLE -> {
                    Button(
                        onClick = { onStartOrResume(false) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("queue_resume_button"),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("ادامه ارسال خودکار از همین شماره", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun UpcomingRecipientRow(item: RecipientEntity) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = "#${PhoneUtils.formatPersianDigits(item.positionIndex + 1)}",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Text(
                    text = item.contactName.ifBlank { "مخاطب" },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            LtrPhoneText(
                phone = item.phoneNumber,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
