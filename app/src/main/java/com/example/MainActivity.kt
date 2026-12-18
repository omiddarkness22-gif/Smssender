package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.importer.PhoneUtils
import com.example.engine.DefaultSmsRoleHelper
import com.example.engine.DirectSmsSender
import com.example.engine.QueuePhase
import com.example.engine.ScheduledCampaignWorker
import com.example.engine.SimCardHelper
import com.example.ui.MainViewModel
import com.example.ui.screens.CampaignsScreen
import com.example.ui.screens.CreateCampaignScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.theme.PayamBanTheme
import kotlinx.coroutines.flow.flowOf

private enum class MainTab(
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    CAMPAIGNS("کمپین‌ها", Icons.Rounded.Campaign, Icons.Outlined.Campaign, "tab_campaigns"),
    QUEUE("صف ارسال", Icons.Rounded.PlaylistPlay, Icons.Outlined.PlaylistPlay, "tab_queue"),
    REPORTS("گزارش‌ها", Icons.Rounded.Assessment, Icons.Outlined.Assessment, "tab_reports"),
}

class MainActivity : ComponentActivity() {
    private var pendingDeepLinkCampaignId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            PayamBanTheme {
                PayamBanRootApp(
                    deepLinkCampaignId = pendingDeepLinkCampaignId,
                    onConsumedDeepLink = { pendingDeepLinkCampaignId = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val campaignId = intent?.getLongExtra(ScheduledCampaignWorker.EXTRA_OPEN_QUEUE_CAMPAIGN_ID, -1L) ?: -1L
        if (campaignId > 0L) {
            pendingDeepLinkCampaignId = campaignId
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayamBanRootApp(
    deepLinkCampaignId: Long?,
    onConsumedDeepLink: () -> Unit,
    viewModel: MainViewModel = viewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val summaries by viewModel.campaignSummaries.collectAsStateWithLifecycle()
    val queueState by viewModel.queueState.collectAsStateWithLifecycle()
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()
    val availableSimCards by viewModel.availableSimCards.collectAsStateWithLifecycle()
    val selectedReportId by viewModel.selectedReportCampaignId.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.CAMPAIGNS) }
    var isEditingOrCreating by remember { mutableStateOf(false) }

    var hasSmsPermission by remember { mutableStateOf(DirectSmsSender.hasSmsPermission(context)) }
    var hasPhonePermission by remember { mutableStateOf(SimCardHelper.hasReadPhoneStatePermission(context)) }
    var isDefaultSmsApp by remember { mutableStateOf(DefaultSmsRoleHelper.isDefaultSmsApp(context)) }
    var pendingStartAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showPermissionDeniedDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    val defaultSmsRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        isDefaultSmsApp = DefaultSmsRoleHelper.isDefaultSmsApp(context)
        hasSmsPermission = DirectSmsSender.hasSmsPermission(context)
    }

    fun requestDefaultSmsRole() {
        runCatching {
            defaultSmsRoleLauncher.launch(DefaultSmsRoleHelper.createRequestDefaultSmsIntent(context))
        }.onFailure {
            runCatching {
                context.startActivity(DefaultSmsRoleHelper.createDefaultAppsSettingsIntent())
            }
        }
    }

    fun openDefaultAppsSettings() {
        runCatching {
            context.startActivity(DefaultSmsRoleHelper.createDefaultAppsSettingsIntent())
        }.onFailure {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val smsGranted = results[Manifest.permission.SEND_SMS] ?: DirectSmsSender.hasSmsPermission(context)
        val phoneGranted = results[Manifest.permission.READ_PHONE_STATE] ?: SimCardHelper.hasReadPhoneStatePermission(context)
        hasSmsPermission = smsGranted
        hasPhonePermission = phoneGranted
        if (phoneGranted) {
            viewModel.refreshSimCards()
        }
        val action = pendingStartAction
        pendingStartAction = null
        if (smsGranted) {
            action?.invoke()
        } else if (results.containsKey(Manifest.permission.SEND_SMS)) {
            showPermissionDeniedDialog = true
        }
    }

    val phonePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPhonePermission = granted || SimCardHelper.hasReadPhoneStatePermission(context)
        viewModel.refreshSimCards()
    }

    fun requestPermissionsThen(onGranted: () -> Unit) {
        val missing = mutableListOf<String>()
        if (!DirectSmsSender.hasSmsPermission(context)) {
            missing += Manifest.permission.SEND_SMS
        }
        if (!SimCardHelper.hasReadPhoneStatePermission(context)) {
            missing += Manifest.permission.READ_PHONE_STATE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notifGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!notifGranted) {
                missing += Manifest.permission.POST_NOTIFICATIONS
            }
        }
        if (missing.isEmpty() || DirectSmsSender.hasSmsPermission(context)) {
            hasSmsPermission = true
            if (missing.isNotEmpty()) {
                pendingStartAction = onGranted
                permissionLauncher.launch(missing.toTypedArray())
            } else {
                onGranted()
            }
        } else {
            pendingStartAction = onGranted
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasSmsPermission = DirectSmsSender.hasSmsPermission(context)
                hasPhonePermission = SimCardHelper.hasReadPhoneStatePermission(context)
                isDefaultSmsApp = DefaultSmsRoleHelper.isDefaultSmsApp(context)
                viewModel.refreshSimCards()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(deepLinkCampaignId) {
        if (deepLinkCampaignId != null && deepLinkCampaignId > 0L) {
            viewModel.selectReportCampaign(deepLinkCampaignId)
            currentTab = MainTab.QUEUE
            isEditingOrCreating = false
            onConsumedDeepLink()
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val effectiveReportId = selectedReportId ?: summaries.firstOrNull()?.campaign?.id
    val selectedReportSummary = remember(summaries, effectiveReportId) {
        summaries.firstOrNull { it.campaign.id == effectiveReportId }
    }
    val reportRecipients by remember(effectiveReportId) {
        if (effectiveReportId != null) viewModel.observeRecipients(effectiveReportId) else flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val activeQueueId = queueState.activeCampaignId
    val activeQueueSummary = remember(summaries, activeQueueId) {
        summaries.firstOrNull { it.campaign.id == activeQueueId }
    }
    val activeQueueRecipients by remember(activeQueueId) {
        if (activeQueueId != null) viewModel.observeRecipients(activeQueueId) else flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val sampleTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            viewModel.exportSampleTemplateCsv(context, uri)
        }
    }

    if (showPermissionDeniedDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDeniedDialog = false },
            title = { Text("نیاز به مجوز پیامک") },
            text = {
                Text("برای ارسال خودکار پیامک‌ها در پس‌زمینه بدون نیاز به تأیید دستی، باید مجوز ارسال پیامک (SEND_SMS) را از تنظیمات برنامه فعال کنید.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermissionDeniedDialog = false
                        val settingsIntent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        )
                        context.startActivity(settingsIntent)
                    },
                ) {
                    Text("رفتن به تنظیمات")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionDeniedDialog = false }) {
                    Text("بستن")
                }
            },
        )
    }

    if (isEditingOrCreating) {
        CreateCampaignScreen(
            editorState = editorState,
            availableSimCards = availableSimCards,
            hasPhonePermission = hasPhonePermission,
            onRequestPhonePermission = { phonePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE) },
            onBack = { isEditingOrCreating = false },
            onTitleChange = viewModel::updateEditorTitle,
            onMessageChange = viewModel::updateEditorMessage,
            onSelectSim = viewModel::updateEditorSim,
            onUpdateSchedule = { interval, batch, cooldown, schedMillis, clearSched, useRest, restStart, restEnd ->
                viewModel.updateEditorSchedule(
                    intervalSeconds = interval,
                    batchSize = batch,
                    batchCooldownMinutes = cooldown,
                    scheduledStartMillis = schedMillis,
                    clearScheduleTime = clearSched,
                    useRestWindow = useRest,
                    restStartMinuteOfDay = restStart,
                    restEndMinuteOfDay = restEnd,
                )
            },
            onImportFileUri = viewModel::importFileFromUri,
            onDismissImportPreview = viewModel::dismissImportPreview,
            onConfirmImportMapping = { phoneCol, nameCol, skipHeader ->
                viewModel.confirmImportMapping(phoneCol, nameCol, skipHeader, targetExistingCampaignId = null)
            },
            onAddPastedNumbers = { raw -> viewModel.addManualOrPastedNumbers(raw, null) },
            onRemoveDraftRecipient = viewModel::removeDraftRecipient,
            onClearDraftRecipients = viewModel::clearDraftRecipients,
            onSaveCampaign = { startNow ->
                if (startNow || editorState.scheduledStartMillis != null) {
                    requestPermissionsThen {
                        viewModel.saveCampaign(startImmediately = startNow) { _, started ->
                            isEditingOrCreating = false
                            currentTab = if (started) MainTab.QUEUE else MainTab.CAMPAIGNS
                        }
                    }
                } else {
                    viewModel.saveCampaign(startImmediately = false) { _, _ ->
                        isEditingOrCreating = false
                        currentTab = MainTab.CAMPAIGNS
                    }
                }
            },
        )
        return
    }

    val pendingInActiveQueue = activeQueueSummary?.pendingCount ?: 0

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = when (currentTab) {
                                MainTab.CAMPAIGNS -> "پیام‌بان"
                                MainTab.QUEUE -> "صف ارسال خودکار"
                                MainTab.REPORTS -> "گزارش و مدیریت لیست"
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    },
                )
            },
            floatingActionButton = {
                if (currentTab == MainTab.CAMPAIGNS) {
                    FloatingActionButton(
                        onClick = {
                            viewModel.startNewCampaignEditor()
                            isEditingOrCreating = true
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_new_campaign"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "کمپین جدید")
                    }
                }
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                modifier = Modifier.testTag(tab.tag),
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        isQueueActive = queueState.phase == QueuePhase.COUNTDOWN ||
                                            queueState.phase == QueuePhase.SENDING ||
                                            queueState.phase == QueuePhase.COOLDOWN,
                                        pendingInQueue = pendingInActiveQueue,
                                    )
                                },
                                label = { Text(tab.title) },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        Spacer(Modifier.weight(0.1f))
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                modifier = Modifier.testTag(tab.tag),
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        isQueueActive = queueState.phase == QueuePhase.COUNTDOWN ||
                                            queueState.phase == QueuePhase.SENDING ||
                                            queueState.phase == QueuePhase.COOLDOWN,
                                        pendingInQueue = pendingInActiveQueue,
                                    )
                                },
                                label = { Text(tab.title) },
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        MainTab.CAMPAIGNS -> {
                            CampaignsScreen(
                                summaries = summaries,
                                isDefaultSmsApp = isDefaultSmsApp,
                                onRequestDefaultSmsApp = ::requestDefaultSmsRole,
                                onOpenDefaultAppsSettings = ::openDefaultAppsSettings,
                                onCreateNew = {
                                    viewModel.startNewCampaignEditor()
                                    isEditingOrCreating = true
                                },
                                onResumeOrStart = { id ->
                                    requestPermissionsThen {
                                        viewModel.startOrResumeQueue(id)
                                        currentTab = MainTab.QUEUE
                                    }
                                },
                                onPause = viewModel::pauseQueue,
                                onOpenReports = { id ->
                                    viewModel.selectReportCampaign(id)
                                    currentTab = MainTab.REPORTS
                                },
                                onEditCampaign = { summary ->
                                    viewModel.openCampaignEditor(summary.campaign)
                                    isEditingOrCreating = true
                                },
                                onResetCampaign = viewModel::resetCampaign,
                                onDeleteCampaign = viewModel::deleteCampaign,
                                onDownloadSampleCsv = {
                                    sampleTemplateLauncher.launch("payamban_sample_contacts.csv")
                                },
                            )
                        }

                        MainTab.QUEUE -> {
                            QueueScreen(
                                queueState = queueState,
                                activeSummary = activeQueueSummary,
                                recipients = activeQueueRecipients,
                                allSummaries = summaries,
                                availableSimCards = availableSimCards,
                                hasSmsPermission = hasSmsPermission,
                                hasPhonePermission = hasPhonePermission,
                                isDefaultSmsApp = isDefaultSmsApp,
                                onRequestSmsPermission = { requestPermissionsThen {} },
                                onRequestPhonePermission = {
                                    phonePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                                },
                                onRequestDefaultSmsApp = ::requestDefaultSmsRole,
                                onOpenDefaultAppsSettings = ::openDefaultAppsSettings,
                                onUpdateLiveSettings = viewModel::updateLiveDispatchSettings,
                                onStartOrResume = { id, ignoreWindow ->
                                    requestPermissionsThen {
                                        viewModel.startOrResumeQueue(id, ignoreWindow)
                                    }
                                },
                                onPause = viewModel::pauseQueue,
                                onDispatchNow = viewModel::dispatchNowSkippingTimer,
                                onOpenReports = { id ->
                                    viewModel.selectReportCampaign(id)
                                    currentTab = MainTab.REPORTS
                                },
                                onCreateNew = {
                                    viewModel.startNewCampaignEditor()
                                    isEditingOrCreating = true
                                },
                            )
                        }

                        MainTab.REPORTS -> {
                            ReportsScreen(
                                allSummaries = summaries,
                                selectedSummary = selectedReportSummary,
                                recipients = reportRecipients,
                                pendingImportTable = editorState.pendingImportTable,
                                onSelectCampaign = viewModel::selectReportCampaign,
                                onStartOrResumeQueue = { id ->
                                    requestPermissionsThen {
                                        viewModel.startOrResumeQueue(id)
                                        currentTab = MainTab.QUEUE
                                    }
                                },
                                onRetryFailed = viewModel::retryFailed,
                                onRetrySkipped = viewModel::retrySkipped,
                                onResetCampaign = viewModel::resetCampaign,
                                onExportCsv = { campaign, uri ->
                                    viewModel.exportReportCsv(context, campaign, uri)
                                },
                                onImportFileForCampaign = viewModel::importFileFromUri,
                                onDismissImportPreview = viewModel::dismissImportPreview,
                                onConfirmImportMappingForCampaign = { campaignId, phoneCol, nameCol, skipHeader ->
                                    viewModel.confirmImportMapping(phoneCol, nameCol, skipHeader, targetExistingCampaignId = campaignId)
                                },
                                onPasteNumbersForCampaign = { campaignId, raw ->
                                    viewModel.addManualOrPastedNumbers(raw, targetExistingCampaignId = campaignId)
                                },
                                onUpdateRecipient = viewModel::updateRecipient,
                                onSetRecipientPending = viewModel::setRecipientPending,
                                onMarkRecipientManualStatus = viewModel::markRecipientManualStatus,
                                onDeleteRecipient = viewModel::deleteRecipient,
                                onCreateNew = {
                                    viewModel.startNewCampaignEditor()
                                    isEditingOrCreating = true
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: MainTab,
    selected: Boolean,
    isQueueActive: Boolean,
    pendingInQueue: Int,
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab == MainTab.QUEUE && pendingInQueue > 0 && isQueueActive) {
        BadgedBox(
            badge = {
                Badge {
                    Text(PhoneUtils.formatPersianDigits(pendingInQueue))
                }
            },
        ) {
            Icon(icon, contentDescription = tab.title)
        }
    } else {
        Icon(icon, contentDescription = tab.title)
    }
}
