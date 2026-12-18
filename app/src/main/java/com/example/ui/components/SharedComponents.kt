package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.importer.ParsedContactTable
import com.example.data.importer.PhoneUtils
import com.example.data.local.CampaignEntity
import com.example.data.local.CampaignStatus
import com.example.data.local.RecipientStatus
import com.example.engine.SimCardInfo
import com.example.ui.theme.LocalStatusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LtrPhoneText(
    phone: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
            text = phone,
            modifier = modifier,
            style = style,
            color = color,
            fontWeight = fontWeight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun CampaignStatusBadge(status: CampaignStatus, modifier: Modifier = Modifier) {
    val colors = LocalStatusColors.current
    val (label, bg, fg, icon) = when (status) {
        CampaignStatus.DRAFT -> Quad(
            "پیش‌نویس",
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Rounded.EditNote,
        )
        CampaignStatus.SCHEDULED -> Quad(
            "زمان‌بندی شده",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Rounded.Schedule,
        )
        CampaignStatus.RUNNING -> Quad(
            "در حال ارسال",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Rounded.PlayCircle,
        )
        CampaignStatus.PAUSED -> Quad(
            "متوقف شده",
            colors.pendingContainer,
            colors.pending,
            Icons.Rounded.PauseCircle,
        )
        CampaignStatus.COMPLETED -> Quad(
            "تکمیل شده",
            colors.sentContainer,
            colors.sent,
            Icons.Rounded.TaskAlt,
        )
    }
    StatusPill(label = label, background = bg, foreground = fg, icon = icon, modifier = modifier)
}

@Composable
fun RecipientStatusBadge(status: RecipientStatus, modifier: Modifier = Modifier) {
    val colors = LocalStatusColors.current
    val (label, bg, fg, icon) = when (status) {
        RecipientStatus.SENT -> Quad("ارسال شده", colors.sentContainer, colors.sent, Icons.Rounded.CheckCircle)
        RecipientStatus.PENDING -> Quad("در انتظار", colors.pendingContainer, colors.pending, Icons.Rounded.Schedule)
        RecipientStatus.FAILED -> Quad("ناموفق", colors.failedContainer, colors.failed, Icons.Rounded.Error)
        RecipientStatus.SKIPPED -> Quad("رد شده", colors.skippedContainer, colors.skipped, Icons.Rounded.SkipNext)
    }
    StatusPill(label = label, background = bg, foreground = fg, icon = icon, modifier = modifier)
}

@Composable
private fun StatusPill(
    label: String,
    background: Color,
    foreground: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = foreground,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = foreground,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
fun ProgressRing(
    progress: Float,
    ringColor: Color,
    trackColor: Color,
    size: Dp = 80.dp,
    strokeWidth: Dp = 8.dp,
    modifier: Modifier = Modifier,
    centerContent: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke,
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = (progress.coerceIn(0f, 1f) * 360f),
                useCenter = false,
                style = stroke,
            )
        }
        centerContent()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimCardSelectorSection(
    availableSimCards: List<SimCardInfo>,
    hasPhonePermission: Boolean,
    selectedSimSubscriptionId: Int?,
    onSelectSim: (subscriptionId: Int?, label: String) -> Unit,
    onRequestPhonePermission: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SimCard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "انتخاب سیم‌کارت ارسال:",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
            if (!hasPhonePermission) {
                TextButton(onClick = onRequestPhonePermission) {
                    Text("شناسایی سیم‌کارت‌ها")
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = selectedSimSubscriptionId == null,
                onClick = { onSelectSim(null, "سیم‌کارت پیش‌فرض") },
                label = { Text("پیش‌فرض گوشی") },
            )
            availableSimCards.forEach { sim ->
                FilterChip(
                    selected = selectedSimSubscriptionId == sim.subscriptionId,
                    onClick = { onSelectSim(sim.subscriptionId, sim.label) },
                    label = { Text(sim.label) },
                )
            }
        }

        if (hasPhonePermission && availableSimCards.isEmpty()) {
            Text(
                text = "سیم‌کارت فعالی شناسایی نشد (از سیم‌کارت پیش‌فرض سیستم استفاده می‌شود).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualIntervalInputSection(
    intervalSeconds: Int,
    onIntervalChange: (Int) -> Unit,
) {
    var useMinutes by remember(intervalSeconds >= 60 && intervalSeconds % 60 == 0) {
        mutableStateOf(intervalSeconds >= 60 && intervalSeconds % 60 == 0)
    }
    var rawText by remember(intervalSeconds, useMinutes) {
        val displayVal = if (useMinutes) (intervalSeconds / 60).coerceAtLeast(1) else intervalSeconds
        mutableStateOf(displayVal.toString())
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "فاصله زمانی بین پیامک‌ها:",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = formatDurationSeconds(intervalSeconds),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = rawText,
                onValueChange = { input ->
                    val ascii = PhoneUtils.toAsciiDigits(input).filter { it.isDigit() }
                    rawText = ascii
                    val num = ascii.toIntOrNull()
                    if (num != null && num >= 1) {
                        val seconds = if (useMinutes) (num * 60).coerceAtMost(86_400) else num.coerceAtMost(86_400)
                        onIntervalChange(seconds)
                    }
                },
                label = { Text(if (useMinutes) "مقدار (دقیقه)" else "مقدار (ثانیه)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("manual_interval_input"),
            )

            FilterChip(
                selected = !useMinutes,
                onClick = {
                    useMinutes = false
                    rawText = intervalSeconds.toString()
                },
                label = { Text("ثانیه") },
            )
            FilterChip(
                selected = useMinutes,
                onClick = {
                    useMinutes = true
                    val mins = (intervalSeconds / 60).coerceAtLeast(1)
                    rawText = mins.toString()
                    onIntervalChange(mins * 60)
                },
                label = { Text("دقیقه") },
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(
                3 to "۳ ثانیه",
                5 to "۵ ثانیه",
                10 to "۱۰ ثانیه",
                30 to "۳۰ ثانیه",
                60 to "۱ دقیقه",
                300 to "۵ دقیقه",
            ).forEach { (sec, label) ->
                FilterChip(
                    selected = intervalSeconds == sec,
                    onClick = {
                        useMinutes = sec >= 60 && sec % 60 == 0
                        rawText = if (useMinutes) (sec / 60).toString() else sec.toString()
                        onIntervalChange(sec)
                    },
                    label = { Text(label) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualRestWindowSection(
    enabled: Boolean,
    restStartMinute: Int,
    restEndMinute: Int,
    onToggle: (Boolean) -> Unit,
    onChangeRange: (startMinute: Int, endMinute: Int) -> Unit,
) {
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "زمان استراحت دستی (توقف در ساعت دلخواه)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "ارسال در این بازه ساعتی متوقف و پس از پایان آن خودکار ادامه می‌یابد",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
            )
        }

        if (enabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { pickingStart = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rest_start_time_button"),
                ) {
                    Icon(Icons.Rounded.AccessTime, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("شروع: ${formatMinuteOfDay(restStartMinute)}")
                }
                OutlinedButton(
                    onClick = { pickingEnd = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rest_end_time_button"),
                ) {
                    Icon(Icons.Rounded.AccessTime, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("پایان: ${formatMinuteOfDay(restEndMinute)}")
                }
            }
        }
    }

    if (pickingStart || pickingEnd) {
        val currentMinute = if (pickingStart) restStartMinute else restEndMinute
        val state = rememberTimePickerState(
            initialHour = (currentMinute / 60).coerceIn(0, 23),
            initialMinute = (currentMinute % 60).coerceIn(0, 59),
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = {
                pickingStart = false
                pickingEnd = false
            },
            title = {
                Text(if (pickingStart) "ساعت و دقیقه شروع استراحت" else "ساعت و دقیقه پایان استراحت")
            },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = state)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val chosen = state.hour * 60 + state.minute
                        if (pickingStart) {
                            onChangeRange(chosen, restEndMinute)
                        } else {
                            onChangeRange(restStartMinute, chosen)
                        }
                        pickingStart = false
                        pickingEnd = false
                    },
                ) {
                    Text("تأیید")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pickingStart = false
                        pickingEnd = false
                    },
                ) {
                    Text("انصراف")
                }
            },
        )
    }
}

@Composable
fun ManualBatchRestSection(
    batchSize: Int,
    batchCooldownMinutes: Int,
    onBatchChange: (batchSize: Int, cooldownMinutes: Int) -> Unit,
) {
    var batchSizeText by remember(batchSize) { mutableStateOf(if (batchSize > 0) batchSize.toString() else "20") }
    var cooldownText by remember(batchCooldownMinutes) { mutableStateOf(batchCooldownMinutes.toString()) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("استراحت دوره‌ای بین دسته‌ها", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    text = "توقف دستی پس از ارسال تعداد مشخصی پیامک",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = batchSize > 0,
                onCheckedChange = { enabled ->
                    if (enabled) {
                        val size = batchSizeText.toIntOrNull()?.coerceAtLeast(1) ?: 20
                        val mins = cooldownText.toIntOrNull()?.coerceAtLeast(1) ?: 5
                        onBatchChange(size, mins)
                    } else {
                        onBatchChange(0, batchCooldownMinutes)
                    }
                },
            )
        }
        if (batchSize > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = batchSizeText,
                    onValueChange = { input ->
                        val digits = PhoneUtils.toAsciiDigits(input).filter { it.isDigit() }
                        batchSizeText = digits
                        val num = digits.toIntOrNull()
                        if (num != null && num >= 1) {
                            onBatchChange(num, batchCooldownMinutes)
                        }
                    },
                    label = { Text("تعداد پیام هر دسته") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = cooldownText,
                    onValueChange = { input ->
                        val digits = PhoneUtils.toAsciiDigits(input).filter { it.isDigit() }
                        cooldownText = digits
                        val num = digits.toIntOrNull()
                        if (num != null && num >= 1) {
                            onBatchChange(batchSize, num.coerceAtMost(1440))
                        }
                    },
                    label = { Text("استراحت (دقیقه)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun LiveDispatchSettingsDialog(
    campaign: CampaignEntity,
    availableSimCards: List<SimCardInfo>,
    hasPhonePermission: Boolean,
    onRequestPhonePermission: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        intervalSeconds: Int,
        batchSize: Int,
        batchCooldownMinutes: Int,
        restStartMinuteOfDay: Int?,
        restEndMinuteOfDay: Int?,
        simSubscriptionId: Int?,
        simLabel: String,
    ) -> Unit,
) {
    var intervalSeconds by remember(campaign) { mutableIntStateOf(campaign.intervalSeconds) }
    var batchSize by remember(campaign) { mutableIntStateOf(campaign.batchSize) }
    var batchCooldown by remember(campaign) { mutableIntStateOf(campaign.batchCooldownMinutes) }
    var useRestWindow by remember(campaign) {
        mutableStateOf(campaign.restStartMinuteOfDay != null && campaign.restEndMinuteOfDay != null)
    }
    var restStart by remember(campaign) { mutableIntStateOf(campaign.restStartMinuteOfDay ?: (22 * 60)) }
    var restEnd by remember(campaign) { mutableIntStateOf(campaign.restEndMinuteOfDay ?: (7 * 60)) }
    var simId by remember(campaign) { mutableStateOf(campaign.simSubscriptionId) }
    var simLabel by remember(campaign) { mutableStateOf(campaign.simLabel) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تنظیمات لحظه‌ای ارسال و زمان‌بندی") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ManualIntervalInputSection(
                    intervalSeconds = intervalSeconds,
                    onIntervalChange = { intervalSeconds = it },
                )

                SimCardSelectorSection(
                    availableSimCards = availableSimCards,
                    hasPhonePermission = hasPhonePermission,
                    selectedSimSubscriptionId = simId,
                    onSelectSim = { id, label ->
                        simId = id
                        simLabel = label
                    },
                    onRequestPhonePermission = onRequestPhonePermission,
                )

                ManualRestWindowSection(
                    enabled = useRestWindow,
                    restStartMinute = restStart,
                    restEndMinute = restEnd,
                    onToggle = { useRestWindow = it },
                    onChangeRange = { s, e ->
                        restStart = s
                        restEnd = e
                    },
                )

                ManualBatchRestSection(
                    batchSize = batchSize,
                    batchCooldownMinutes = batchCooldown,
                    onBatchChange = { b, c ->
                        batchSize = b
                        batchCooldown = c
                    },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        intervalSeconds,
                        batchSize,
                        batchCooldown,
                        if (useRestWindow) restStart else null,
                        if (useRestWindow) restEnd else null,
                        simId,
                        simLabel,
                    )
                },
                modifier = Modifier.testTag("save_live_settings_button"),
            ) {
                Text("اعمال تغییرات")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        },
    )
}

@Composable
fun ImportColumnMappingDialog(
    table: ParsedContactTable,
    onDismiss: () -> Unit,
    onConfirm: (phoneColumn: Int, nameColumn: Int?, skipHeaderRow: Boolean) -> Unit,
) {
    var selectedPhoneCol by remember(table) { mutableIntStateOf(table.suggestedPhoneColumn) }
    var selectedNameCol by remember(table) { mutableStateOf(table.suggestedNameColumn) }
    var skipHeader by remember(table) { mutableStateOf(table.hasHeaderRow) }

    val columnCount = table.rows.firstOrNull()?.size ?: 1
    val previewRows = table.rows.take(5)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.TableChart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = "تنظیم ستون‌های فایل",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "${table.fileName} (${table.fileFormat})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${PhoneUtils.formatPersianDigits(table.rows.size)} ردیف شناسایی شد",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { skipHeader = !skipHeader }
                        .padding(vertical = 4.dp),
                ) {
                    Checkbox(
                        checked = skipHeader,
                        onCheckedChange = { skipHeader = it },
                    )
                    Text(
                        text = "ردیف اول سرستون (عنوان ستون‌ها) است",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                Text(
                    text = "ستون شماره تلفن (الزامی):",
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (col in 0 until columnCount) {
                        val headerTitle = if (skipHeader) {
                            table.rows.firstOrNull()?.getOrNull(col).orEmpty().ifBlank { "ستون ${col + 1}" }
                        } else {
                            "ستون ${col + 1}"
                        }
                        FilterChip(
                            selected = selectedPhoneCol == col,
                            onClick = {
                                selectedPhoneCol = col
                                if (selectedNameCol == col) selectedNameCol = null
                            },
                            label = { Text(headerTitle, maxLines = 1) },
                        )
                    }
                }

                Text(
                    text = "ستون نام مخاطب (اختیاری برای {name}):",
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selectedNameCol == null,
                        onClick = { selectedNameCol = null },
                        label = { Text("بدون نام") },
                    )
                    for (col in 0 until columnCount) {
                        if (col == selectedPhoneCol) continue
                        val headerTitle = if (skipHeader) {
                            table.rows.firstOrNull()?.getOrNull(col).orEmpty().ifBlank { "ستون ${col + 1}" }
                        } else {
                            "ستون ${col + 1}"
                        }
                        FilterChip(
                            selected = selectedNameCol == col,
                            onClick = { selectedNameCol = col },
                            label = { Text(headerTitle, maxLines = 1) },
                        )
                    }
                }

                Text(
                    text = "پیش‌نمایش داده‌ها:",
                    style = MaterialTheme.typography.labelLarge,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    previewRows.forEachIndexed { idx, row ->
                        val phonePreview = row.getOrNull(selectedPhoneCol).orEmpty()
                        val namePreview = selectedNameCol?.let { row.getOrNull(it).orEmpty() }.orEmpty()
                        val isHeader = skipHeader && idx == 0
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (isHeader) "سرستون: $namePreview" else namePreview.ifBlank { "مخاطب #${idx + 1}" },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isHeader) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            LtrPhoneText(
                                phone = phonePreview.ifBlank { "—" },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isHeader) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedPhoneCol, selectedNameCol, skipHeader) },
                modifier = Modifier.testTag("confirm_import_mapping_button"),
            ) {
                Text("وارد کردن شماره‌ها")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        },
    )
}

@Composable
fun PasteNumbersDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("افزودن یا چسباندن شماره‌ها", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "شماره‌ها را در خط‌های جداگانه یا با ویرگول وارد کنید. می‌توانید نام را هم بنویسید (مثال: 09123456789, علی رضایی)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .testTag("paste_numbers_textfield"),
                    placeholder = {
                        Text("09123456789, علی رضایی\n09198765432")
                    },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text) },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("confirm_paste_numbers_button"),
            ) {
                Text("افزودن به لیست")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف")
            }
        },
    )
}

@Composable
fun HiddenHistoryModeCard(
    isDefaultSmsApp: Boolean,
    onRequestDefaultSmsApp: () -> Unit,
    onOpenDefaultAppsSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusColors = LocalStatusColors.current
    val containerColor = if (isDefaultSmsApp) {
        statusColors.sent.copy(alpha = 0.12f)
    } else {
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
    }
    val iconTint = if (isDefaultSmsApp) statusColors.sent else MaterialTheme.colorScheme.tertiary

    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(containerColor)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(iconTint.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isDefaultSmsApp) Icons.Rounded.CheckCircle else Icons.Rounded.VisibilityOff,
                        contentDescription = null,
                        tint = iconTint,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isDefaultSmsApp) {
                            "عدم ثبت در تاریخچه پیامک گوشی فعال است"
                        } else {
                            "ثبت‌نشدن پیام‌ها در تاریخچه گوشی"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isDefaultSmsApp) {
                            "پیامک‌های کمپین در تاریخچه پیامک گوشی ذخیره نمی‌شوند. پیامک‌های دریافتی جدید همچنان ذخیره و با اعلان نمایش داده می‌شوند."
                        } else {
                            "برای اینکه پیام‌های کمپین در اپ پیامک گوشی دیده نشوند، پیام‌بان را موقتاً به‌عنوان برنامه پیش‌فرض پیامک انتخاب کنید و پس از پایان ارسال، دوباره اپ پیامک اصلی را برگردانید."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (isDefaultSmsApp) {
                OutlinedButton(
                    onClick = onOpenDefaultAppsSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("restore_default_sms_app_button"),
                ) {
                    Text("بازگرداندن برنامه پیامک اصلی گوشی")
                }
            } else {
                Button(
                    onClick = onRequestDefaultSmsApp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("enable_default_sms_app_button"),
                ) {
                    Text("فعال‌سازی (انتخاب پیام‌بان به عنوان پیش‌فرض پیامک)")
                }
            }
        }
    }
}

fun formatMinuteOfDay(minuteOfDay: Int): String {
    val h = (minuteOfDay / 60).coerceIn(0, 23)
    val m = (minuteOfDay % 60).coerceIn(0, 59)
    return PhoneUtils.formatPersianDigits(String.format(Locale.US, "%02d:%02d", h, m))
}

fun formatTimestamp(millis: Long?): String {
    if (millis == null) return "—"
    val sdf = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US)
    return PhoneUtils.formatPersianDigits(sdf.format(Date(millis)))
}

fun formatShortTime(millis: Long?): String {
    if (millis == null) return "—"
    val sdf = SimpleDateFormat("HH:mm:ss", Locale.US)
    return PhoneUtils.formatPersianDigits(sdf.format(Date(millis)))
}

fun formatDurationSeconds(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val hrs = safe / 3600
    val mins = (safe % 3600) / 60
    val secs = safe % 60
    return when {
        hrs > 0 && mins > 0 -> "${PhoneUtils.formatPersianDigits(hrs)} ساعت و ${PhoneUtils.formatPersianDigits(mins)} دقیقه"
        hrs > 0 -> "${PhoneUtils.formatPersianDigits(hrs)} ساعت"
        mins > 0 && secs > 0 -> "${PhoneUtils.formatPersianDigits(mins)} دقیقه و ${PhoneUtils.formatPersianDigits(secs)} ثانیه"
        mins > 0 -> "${PhoneUtils.formatPersianDigits(mins)} دقیقه"
        else -> "${PhoneUtils.formatPersianDigits(secs)} ثانیه"
    }
}
