package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.importer.ParsedContactTable
import com.example.data.importer.PhoneUtils
import com.example.data.local.CampaignStatus
import com.example.data.local.RecipientStatus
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
        hrs > 0 -> "${PhoneUtils.formatPersianDigits(hrs)} ساعت و ${PhoneUtils.formatPersianDigits(mins)} دقیقه"
        mins > 0 -> "${PhoneUtils.formatPersianDigits(mins)} دقیقه و ${PhoneUtils.formatPersianDigits(secs)} ثانیه"
        else -> "${PhoneUtils.formatPersianDigits(secs)} ثانیه"
    }
}
