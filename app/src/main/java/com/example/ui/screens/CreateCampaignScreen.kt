package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.importer.PhoneUtils
import com.example.ui.EditorState
import com.example.ui.components.ImportColumnMappingDialog
import com.example.ui.components.LtrPhoneText
import com.example.ui.components.PasteNumbersDialog
import com.example.ui.components.formatTimestamp
import java.util.Calendar
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateCampaignScreen(
    editorState: EditorState,
    onBack: () -> Unit,
    onTitleChange: (String) -> Unit,
    onMessageChange: (String) -> Unit,
    onUpdateSchedule: (
        intervalSeconds: Int?,
        batchSize: Int?,
        batchCooldownMinutes: Int?,
        scheduledStartMillis: Long?,
        clearScheduleTime: Boolean,
        useActiveWindow: Boolean?,
        activeWindowStartHour: Int?,
        activeWindowEndHour: Int?,
    ) -> Unit,
    onImportFileUri: (android.net.Uri) -> Unit,
    onDismissImportPreview: () -> Unit,
    onConfirmImportMapping: (phoneCol: Int, nameCol: Int?, skipHeader: Boolean) -> Unit,
    onAddPastedNumbers: (String) -> Unit,
    onRemoveDraftRecipient: (String) -> Unit,
    onClearDraftRecipients: () -> Unit,
    onSaveCampaign: (startImmediately: Boolean) -> Unit,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var showPasteDialog by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var pendingPickedDateMillis by remember { mutableStateOf<Long?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onImportFileUri(uri)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        showDatePicker = true
    }

    val isEditing = editorState.editingCampaignId != null
    val hasUnicode = remember(editorState.messageTemplate) {
        editorState.messageTemplate.any { it.code > 127 }
    }
    val charsPerPart = if (hasUnicode) 70 else 160
    val msgLen = editorState.messageTemplate.length
    val smsParts = if (msgLen == 0) 0 else ((msgLen - 1) / charsPerPart) + 1

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isEditing) "ویرایش تنظیمات کمپین" else "کمپین پیامکی جدید",
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "بازگشت",
                        )
                    }
                },
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!isEditing) {
                        OutlinedButton(
                            onClick = { onSaveCampaign(false) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_draft_button"),
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("ذخیره در لیست")
                        }
                    }
                    Button(
                        onClick = { onSaveCampaign(!isEditing) },
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp)
                            .testTag("save_and_start_button"),
                    ) {
                        Icon(
                            if (isEditing) Icons.Rounded.Save else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                isEditing -> "ذخیره تغییرات"
                                editorState.scheduledStartMillis != null -> "زمان‌بندی کمپین"
                                else -> "ذخیره و شروع صف"
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AnimatedVisibility(visible = editorState.errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = editorState.errorMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                // Section 1: Title & Message
                ElevatedCard(shape = RoundedCornerShape(20.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "۱. عنوان و متن پیامک",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        OutlinedTextField(
                            value = editorState.title,
                            onValueChange = onTitleChange,
                            label = { Text("عنوان کمپین (مثلاً اطلاع‌رسانی تخفیف)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("campaign_title_input"),
                        )
                        OutlinedTextField(
                            value = editorState.messageTemplate,
                            onValueChange = onMessageChange,
                            label = { Text("متن پیامک") },
                            placeholder = { Text("سلام {name} عزیز، ...") },
                            minLines = 4,
                            maxLines = 8,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("campaign_message_input"),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = false,
                                    onClick = { onMessageChange(editorState.messageTemplate + "{name}") },
                                    label = { Text("درج نام {name}") },
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = { onMessageChange(editorState.messageTemplate + "{phone}") },
                                    label = { Text("درج شماره") },
                                )
                            }
                            Text(
                                text = "${PhoneUtils.formatPersianDigits(msgLen)} کاراکتر (${PhoneUtils.formatPersianDigits(smsParts)} پیامک)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Section 2: Contacts Import (only during creation; existing campaigns manage contacts in Reports)
                if (!isEditing) {
                    ElevatedCard(shape = RoundedCornerShape(20.dp)) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "۲. لیست مخاطبین (اکسل یا CSV)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (editorState.draftRecipients.isNotEmpty()) {
                                    TextButton(onClick = onClearDraftRecipients) {
                                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("پاک کردن")
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = {
                                        filePickerLauncher.launch(
                                            arrayOf(
                                                "text/csv",
                                                "text/comma-separated-values",
                                                "text/plain",
                                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                "application/vnd.ms-excel",
                                                "*/*",
                                            ),
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("import_file_button"),
                                ) {
                                    if (editorState.isImportingFile) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                    } else {
                                        Icon(Icons.Rounded.UploadFile, contentDescription = null)
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text("فایل اکسل / CSV")
                                }

                                OutlinedButton(
                                    onClick = { showPasteDialog = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("paste_numbers_button"),
                                ) {
                                    Icon(Icons.Rounded.ContentPaste, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("ورود دستی / چسباندن")
                                }
                            }

                            editorState.importSummaryMessage?.let { note ->
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text(
                                        text = note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                    )
                                }
                            }

                            if (editorState.draftRecipients.isNotEmpty()) {
                                Text(
                                    text = "تعداد کل شماره‌های آماده ارسال: ${PhoneUtils.formatPersianDigits(editorState.draftRecipients.size)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    editorState.draftRecipients.take(6).forEachIndexed { idx, item ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                            shape = RoundedCornerShape(10.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    LtrPhoneText(
                                                        phone = item.phoneNumber,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                    if (item.contactName.isNotBlank()) {
                                                        Text(
                                                            text = item.contactName,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                }
                                                IconButton(onClick = { onRemoveDraftRecipient(item.phoneNumber) }) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = "حذف شماره",
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (editorState.draftRecipients.size > 6) {
                                        Text(
                                            text = "و ${PhoneUtils.formatPersianDigits(editorState.draftRecipients.size - 6)} شماره دیگر...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Section 3: Scheduling & Rate Control
                ElevatedCard(shape = RoundedCornerShape(20.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = if (isEditing) "۲. زمان‌بندی ارسال" else "۳. زمان‌بندی و کنترل سرعت",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("فاصله زمانی بین هر پیامک:", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${PhoneUtils.formatPersianDigits(editorState.intervalSeconds)} ثانیه",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Slider(
                                value = editorState.intervalSeconds.toFloat(),
                                onValueChange = {
                                    onUpdateSchedule(it.roundToInt(), null, null, editorState.scheduledStartMillis, false, null, null, null)
                                },
                                valueRange = 3f..120f,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                listOf(5, 10, 20, 30, 60).forEach { sec ->
                                    FilterChip(
                                        selected = editorState.intervalSeconds == sec,
                                        onClick = {
                                            onUpdateSchedule(sec, null, null, editorState.scheduledStartMillis, false, null, null, null)
                                        },
                                        label = { Text("${PhoneUtils.formatPersianDigits(sec)} ثانیه") },
                                    )
                                }
                            }
                        }

                        // Batch Cooldown
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("استراحت دوره‌ای بین دسته‌ها", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "توقف کوتاه پس از ارسال هر چند پیامک متوالی",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = editorState.batchSize > 0,
                                    onCheckedChange = { enabled ->
                                        onUpdateSchedule(
                                            null,
                                            if (enabled) 20 else 0,
                                            null,
                                            editorState.scheduledStartMillis,
                                            false,
                                            null,
                                            null,
                                            null,
                                        )
                                    },
                                )
                            }
                            if (editorState.batchSize > 0) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(10, 20, 30, 50).forEach { count ->
                                        FilterChip(
                                            selected = editorState.batchSize == count,
                                            onClick = {
                                                onUpdateSchedule(null, count, null, editorState.scheduledStartMillis, false, null, null, null)
                                            },
                                            label = { Text("هر ${PhoneUtils.formatPersianDigits(count)} پیام") },
                                        )
                                    }
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(2, 5, 10, 15).forEach { mins ->
                                        FilterChip(
                                            selected = editorState.batchCooldownMinutes == mins,
                                            onClick = {
                                                onUpdateSchedule(null, null, mins, editorState.scheduledStartMillis, false, null, null, null)
                                            },
                                            label = { Text("${PhoneUtils.formatPersianDigits(mins)} دقیقه استراحت") },
                                        )
                                    }
                                }
                            }
                        }

                        // Future Schedule Picker
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("زمان شروع کمپین:", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    selected = editorState.scheduledStartMillis == null,
                                    onClick = {
                                        onUpdateSchedule(null, null, null, null, true, null, null, null)
                                    },
                                    label = { Text("شروع فوری / دستی") },
                                )
                                FilterChip(
                                    selected = editorState.scheduledStartMillis != null,
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.POST_NOTIFICATIONS,
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (!granted) {
                                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                return@FilterChip
                                            }
                                        }
                                        showDatePicker = true
                                    },
                                    leadingIcon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = {
                                        Text(
                                            if (editorState.scheduledStartMillis != null) {
                                                formatTimestamp(editorState.scheduledStartMillis)
                                            } else {
                                                "انتخاب تاریخ و ساعت"
                                            },
                                        )
                                    },
                                )
                            }
                        }

                        // Active Hours Window
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("محدودیت ساعت مجاز روزانه", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "جلوگیری از ارسال در ساعات استراحت شبانه",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = editorState.useActiveWindow,
                                    onCheckedChange = { enabled ->
                                        onUpdateSchedule(null, null, null, editorState.scheduledStartMillis, false, enabled, null, null)
                                    },
                                )
                            }
                            if (editorState.useActiveWindow) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.AccessTime, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = "از ساعت ${PhoneUtils.formatPersianDigits(editorState.activeWindowStartHour)}:۰۰ تا ${PhoneUtils.formatPersianDigits(editorState.activeWindowEndHour)}:۰۰",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        8 to 21,
                                        9 to 18,
                                        10 to 20,
                                    ).forEach { (startH, endH) ->
                                        FilterChip(
                                            selected = editorState.activeWindowStartHour == startH && editorState.activeWindowEndHour == endH,
                                            onClick = {
                                                onUpdateSchedule(null, null, null, editorState.scheduledStartMillis, false, true, startH, endH)
                                            },
                                            label = { Text("${PhoneUtils.formatPersianDigits(startH)} تا ${PhoneUtils.formatPersianDigits(endH)}") },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showPasteDialog) {
        PasteNumbersDialog(
            onDismiss = { showPasteDialog = false },
            onConfirm = { raw ->
                onAddPastedNumbers(raw)
                showPasteDialog = false
            },
        )
    }

    editorState.pendingImportTable?.let { table ->
        ImportColumnMappingDialog(
            table = table,
            onDismiss = onDismissImportPreview,
            onConfirm = onConfirmImportMapping,
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = editorState.scheduledStartMillis ?: System.currentTimeMillis(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingPickedDateMillis = datePickerState.selectedDateMillis ?: System.currentTimeMillis()
                        showDatePicker = false
                        showTimePicker = true
                    },
                ) {
                    Text("مرحله بعد (ساعت)")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("انصراف")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val nowCal = Calendar.getInstance()
        val timePickerState = rememberTimePickerState(
            initialHour = nowCal.get(Calendar.HOUR_OF_DAY),
            initialMinute = (nowCal.get(Calendar.MINUTE) + 5) % 60,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("انتخاب ساعت شروع") },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val dateCal = Calendar.getInstance().apply {
                            timeInMillis = pendingPickedDateMillis ?: System.currentTimeMillis()
                        }
                        val combined = Calendar.getInstance().apply {
                            set(Calendar.YEAR, dateCal.get(Calendar.YEAR))
                            set(Calendar.MONTH, dateCal.get(Calendar.MONTH))
                            set(Calendar.DAY_OF_MONTH, dateCal.get(Calendar.DAY_OF_MONTH))
                            set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                            set(Calendar.MINUTE, timePickerState.minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        onUpdateSchedule(
                            null,
                            null,
                            null,
                            combined.timeInMillis,
                            false,
                            null,
                            null,
                            null,
                        )
                        showTimePicker = false
                    },
                ) {
                    Text("تأیید زمان")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("انصراف")
                }
            },
        )
    }
}
