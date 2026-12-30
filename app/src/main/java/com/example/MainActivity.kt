package com.example

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppTab
import com.example.data.ThemeMode
import com.example.ui.components.EmeFloatingBottomBar
import com.example.ui.components.LiquidGlassBackdrop
import com.example.alarm.NotificationHelper
import com.example.analytics.EmeAnalytics
import com.example.ui.screens.AddEditScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.FocusScreen
import com.example.ui.screens.HomeScreen
import com.example.data.LibraryItemType
import com.example.library.LibraryStorageHelper
import com.example.ui.screens.LectureAddEditScreen
import com.example.ui.screens.LectureScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.EmeTheme
import com.example.ui.theme.EmeThemeTokens
import com.example.ui.viewmodel.FocusViewModel
import com.example.ui.viewmodel.LectureViewModel
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.chat.ChatScreen
import com.example.ui.chat.ChatViewModel
import com.example.ui.profile.ProfileSettingsScreen
import com.example.ui.profile.ProfileViewModel
import com.example.ui.viewmodel.TimetableViewModel
import com.example.util.CleanApkSharer
import com.example.util.ShareApkResult
import com.example.util.UzbekDateUtils

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val focusViewModel: FocusViewModel by viewModels()
    private val lectureViewModel: LectureViewModel by viewModels()
    private val timetableViewModel: TimetableViewModel by viewModels()
    private val libraryViewModel: LibraryViewModel by viewModels()
    private val profileViewModel: ProfileViewModel by viewModels()
    private val chatViewModel: ChatViewModel by viewModels()

    private val pendingOpenTimetable = mutableStateOf(false)
    private val pendingOpenReminderId = mutableStateOf<Long?>(null)
    private val pendingOpenChatConversationId = mutableStateOf<String?>(null)
    private val pendingAuthCallbackUri = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeDeepLinkIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val isDark = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            // Dynamically adapt system status bar & navigation bar icon contrast to theme
            LaunchedEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }

            EmeTheme(darkTheme = isDark) {
                EmeAppRoot(
                    viewModel = viewModel,
                    focusViewModel = focusViewModel,
                    lectureViewModel = lectureViewModel,
                    timetableViewModel = timetableViewModel,
                    libraryViewModel = libraryViewModel,
                    profileViewModel = profileViewModel,
                    chatViewModel = chatViewModel,
                    openTimetableOnLaunch = pendingOpenTimetable.value,
                    openReminderIdOnLaunch = pendingOpenReminderId.value,
                    openChatConversationIdOnLaunch = pendingOpenChatConversationId.value,
                    authCallbackUri = pendingAuthCallbackUri.value,
                    onConsumeAuthCallback = { pendingAuthCallbackUri.value = null },
                    onConsumeOpenReminder = { pendingOpenReminderId.value = null },
                    onConsumeOpenTimetable = { pendingOpenTimetable.value = false },
                    onConsumeOpenChat = { pendingOpenChatConversationId.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeDeepLinkIntent(intent)
    }

    private fun consumeDeepLinkIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(com.example.timetable.TimetableBriefingActivity.EXTRA_OPEN_TIMETABLE, false)) {
            pendingOpenTimetable.value = true
        }
        val reminderId = intent.getLongExtra(NotificationHelper.EXTRA_OPEN_REMINDER_ID, -1L)
        if (reminderId > 0L) {
            pendingOpenReminderId.value = reminderId
        }
        if (intent.getBooleanExtra(NotificationHelper.EXTRA_OPEN_CHAT, false)) {
            pendingOpenChatConversationId.value =
                intent.getStringExtra(NotificationHelper.EXTRA_OPEN_CHAT_CONVERSATION_ID).orEmpty()
            intent.removeExtra(NotificationHelper.EXTRA_OPEN_CHAT)
            intent.removeExtra(NotificationHelper.EXTRA_OPEN_CHAT_CONVERSATION_ID)
        }
        val data = intent.data
        if (data != null && data.scheme == "eme" && data.host == "auth-callback") {
            pendingAuthCallbackUri.value = data
            // Clear consumed intent data so configuration changes don't replay the callback.
            intent.data = null
        }
    }
}

@SuppressLint("BatteryLife")
@Composable
private fun EmeAppRoot(
    viewModel: MainViewModel,
    focusViewModel: FocusViewModel,
    lectureViewModel: LectureViewModel,
    timetableViewModel: TimetableViewModel,
    libraryViewModel: LibraryViewModel,
    profileViewModel: ProfileViewModel,
    chatViewModel: ChatViewModel,
    openTimetableOnLaunch: Boolean = false,
    openReminderIdOnLaunch: Long? = null,
    openChatConversationIdOnLaunch: String? = null,
    authCallbackUri: Uri? = null,
    onConsumeAuthCallback: () -> Unit = {},
    onConsumeOpenReminder: () -> Unit = {},
    onConsumeOpenTimetable: () -> Unit = {},
    onConsumeOpenChat: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val c = EmeThemeTokens.colors

    var showSplash by remember {
        mutableStateOf(!openTimetableOnLaunch && openReminderIdOnLaunch == null && openChatConversationIdOnLaunch == null)
    }
    var calendarInitialSection by remember { mutableStateOf(if (openTimetableOnLaunch) 1 else 0) }

    LaunchedEffect(openTimetableOnLaunch) {
        if (openTimetableOnLaunch) {
            showSplash = false
            viewModel.selectTab(AppTab.CALENDAR)
            calendarInitialSection = 1
            onConsumeOpenTimetable()
        }
    }

    LaunchedEffect(openReminderIdOnLaunch) {
        if (openReminderIdOnLaunch != null && openReminderIdOnLaunch > 0L) {
            showSplash = false
            viewModel.openReminderById(openReminderIdOnLaunch)
            onConsumeOpenReminder()
        }
    }

    LaunchedEffect(openChatConversationIdOnLaunch) {
        if (openChatConversationIdOnLaunch != null) {
            showSplash = false
            viewModel.openChat()
            if (openChatConversationIdOnLaunch.isNotBlank()) {
                chatViewModel.openConversationById(openChatConversationIdOnLaunch)
            }
            onConsumeOpenChat()
        }
    }

    LaunchedEffect(authCallbackUri) {
        if (authCallbackUri != null) {
            showSplash = false
            viewModel.openProfile()
            profileViewModel.handleAuthCallback(authCallbackUri)
            onConsumeAuthCallback()
        }
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val playingAudioId by viewModel.playingAudioId.collectAsStateWithLifecycle()
    val focusUiState by focusViewModel.uiState.collectAsStateWithLifecycle()
    val focusPrefs by focusViewModel.focusPrefs.collectAsStateWithLifecycle()
    val focusSessions by focusViewModel.sessions.collectAsStateWithLifecycle()
    val focusStats by focusViewModel.stats.collectAsStateWithLifecycle()
    val lectureUiState by lectureViewModel.uiState.collectAsStateWithLifecycle()
    val lectures by lectureViewModel.lectures.collectAsStateWithLifecycle()
    val activeRecording by lectureViewModel.activeRecording.collectAsStateWithLifecycle()
    val lecturePlayback by lectureViewModel.playbackState.collectAsStateWithLifecycle()
    val timetableUiState by timetableViewModel.uiState.collectAsStateWithLifecycle()
    val activeTimetableDoc by timetableViewModel.activeDocument.collectAsStateWithLifecycle()
    val timetableEntries by timetableViewModel.entries.collectAsStateWithLifecycle()
    val libraryUiState by libraryViewModel.uiState.collectAsStateWithLifecycle()
    val libraryCategories by libraryViewModel.categories.collectAsStateWithLifecycle()
    val libraryCategoryItems by libraryViewModel.selectedCategoryItems.collectAsStateWithLifecycle()
    val allLibraryItems by libraryViewModel.allLibraryItems.collectAsStateWithLifecycle()
    val profileUiState by profileViewModel.uiState.collectAsStateWithLifecycle()
    val profileSession by profileViewModel.activeSession.collectAsStateWithLifecycle()
    val chatUiState by chatViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(profileSession, profileUiState.isDemoMode, profileUiState.savedProfile) {
        chatViewModel.syncAuthContext(
            session = profileSession,
            isDemoMode = profileUiState.isDemoMode,
            currentProfile = profileUiState.savedProfile
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var isSharingApp by remember { mutableStateOf(false) }

    LaunchedEffect(
        showSplash,
        uiState.currentTab,
        uiState.isAddEditOpen,
        uiState.isDiagnosticsOpen,
        uiState.isDashboardOpen,
        uiState.isProfileOpen,
        uiState.isChatOpen,
        lectureUiState.isAddEditOpen,
        libraryUiState.selectedCategoryId
    ) {
        if (showSplash) return@LaunchedEffect
        val screenName = when {
            lectureUiState.isAddEditOpen -> "lecture_add_edit"
            uiState.isChatOpen -> "chat"
            uiState.isProfileOpen -> "profile"
            uiState.isDashboardOpen -> "dashboard"
            uiState.isDiagnosticsOpen -> "diagnostics"
            uiState.isAddEditOpen -> "add_edit_reminder"
            else -> when (uiState.currentTab) {
                AppTab.TODAY -> "today"
                AppTab.CALENDAR -> "calendar"
                AppTab.LECTURE -> "lecture"
                AppTab.FOCUS -> "focus"
                AppTab.LIBRARY -> if (libraryUiState.selectedCategoryId != null) "library_category" else "library"
                AppTab.SETTINGS -> "settings"
            }
        }
        EmeAnalytics.logScreenView(screenName)
    }

    val libraryMediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) {
            libraryViewModel.importUrisIntoSelectedCategory(uris)
        }
    }

    val libraryFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            libraryViewModel.importUrisIntoSelectedCategory(uris)
        }
    }

    val openLibraryItem: (com.example.data.LibraryItemEntity) -> Unit = { item ->
        if (item.type == LibraryItemType.PHOTO) {
            libraryViewModel.openPhotoPreview(item)
        } else {
            val uri = LibraryStorageHelper.resolveShareableUri(context, item)
            if (uri != null) {
                runCatching {
                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, item.mimeType.ifBlank { "*/*" })
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(viewIntent)
                }.onFailure {
                    libraryViewModel.showFeedback(context.getString(R.string.library_open_failed))
                }
            } else {
                libraryViewModel.showFeedback(context.getString(R.string.library_open_failed))
            }
        }
    }

    val shareLibraryItem: (com.example.data.LibraryItemEntity) -> Unit = { item ->
        val uri = LibraryStorageHelper.resolveShareableUri(context, item)
        if (uri != null) {
            runCatching {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = item.mimeType.ifBlank { "*/*" }
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, item.displayName)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(sendIntent, context.getString(R.string.library_share))
                )
            }
        }
    }

    val docxPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            timetableViewModel.onDocxPicked(uri)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    val lecturePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        lectureViewModel.refreshPermissions()
        viewModel.refreshPermissions()
    }

    val requestLecturePermissions: () -> Unit = {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !uiState.permissionStatus.notificationsEnabled
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        lecturePermissionsLauncher.launch(perms)
    }

    val shareLectureAudio: (com.example.data.LectureEntity) -> Unit = { lecture ->
        if (lecture.audioUriString.isNotBlank()) {
            runCatching {
                val uri = Uri.parse(lecture.audioUriString)
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "audio/mp4"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, lecture.title)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(sendIntent, "Ma'ruzani ulashish"))
            }
        }
    }

    val openOverlaySettings: () -> Unit = {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            context.startActivity(intent)
        }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }
        }
    }

    val openFullScreenSettings: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    Uri.parse("package:${context.packageName}")
                )
                context.startActivity(intent)
            }.onFailure {
                runCatching {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                    context.startActivity(intent)
                }
            }
        } else {
            runCatching {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
                context.startActivity(intent)
            }
        }
    }

    val openBatterySettings: () -> Unit = {
        runCatching {
            val intent = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}")
            )
            context.startActivity(intent)
        }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                )
            }
        }
    }

    val openExactAlarmSettings: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:${context.packageName}")
                )
                context.startActivity(intent)
            }.onFailure {
                runCatching {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                }
            }
        } else {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }
        }
    }

    val openNotificationSettings: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !uiState.permissionStatus.notificationsEnabled
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            runCatching {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
                context.startActivity(intent)
            }
        }
    }

    val openDndSettings: () -> Unit = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }
        }
    }

    LaunchedEffect(uiState.isChatOpen) {
        chatViewModel.setChatScreenVisible(uiState.isChatOpen)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    com.example.chat.ChatForegroundTracker.isAppForeground = true
                    viewModel.refreshPermissions()
                    focusViewModel.refreshDndAccess()
                    lectureViewModel.refreshPermissions()
                    chatViewModel.refreshConversations(silent = true)
                }
                Lifecycle.Event.ON_PAUSE -> {
                    com.example.chat.ChatForegroundTracker.isAppForeground = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            com.example.chat.ChatForegroundTracker.isAppForeground = false
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(showSplash) {
        if (!showSplash && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (!uiState.permissionStatus.notificationsEnabled) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(uiState.toastMessage) {
        val msg = uiState.toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
            viewModel.consumeToast()
        }
    }

    LaunchedEffect(focusUiState.feedbackMessage) {
        val msg = focusUiState.feedbackMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
            focusViewModel.consumeFeedback()
        }
    }

    LaunchedEffect(lectureUiState.feedbackMessage) {
        val msg = lectureUiState.feedbackMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
            lectureViewModel.consumeFeedback()
        }
    }

    LaunchedEffect(timetableUiState.feedbackMessage) {
        val msg = timetableUiState.feedbackMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
            timetableViewModel.consumeFeedback()
        }
    }

    LaunchedEffect(libraryUiState.feedbackMessage) {
        val msg = libraryUiState.feedbackMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
            libraryViewModel.consumeFeedback()
        }
    }

    BackHandler(
        enabled = !showSplash &&
            !uiState.isAddEditOpen &&
            !uiState.isDiagnosticsOpen &&
            !uiState.isDashboardOpen &&
            !uiState.isProfileOpen &&
            !uiState.isChatOpen &&
            !lectureUiState.isAddEditOpen &&
            !(uiState.currentTab == AppTab.LIBRARY && libraryUiState.selectedCategoryId != null) &&
            uiState.currentTab != AppTab.TODAY
    ) {
        viewModel.selectTab(AppTab.TODAY)
    }

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (showSplash) {
                SplashScreen(onFinished = { showSplash = false })
            } else {
                AnimatedContent(
                    targetState = uiState.currentTab,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "tab_content"
                ) { tab ->
                    when (tab) {
                        AppTab.TODAY -> HomeScreen(
                            reminders = reminders,
                            permissionStatus = uiState.permissionStatus,
                            silentDuringClass = settings.silentDuringClass,
                            isSearchActive = uiState.isSearchActive,
                            searchQuery = uiState.searchQuery,
                            searchTypeFilter = uiState.searchTypeFilter,
                            nowMillis = uiState.nowMillis,
                            onSearchToggle = viewModel::toggleSearch,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onSearchTypeFilterSelect = viewModel::selectSearchTypeFilter,
                            onReliabilityClick = viewModel::openDashboard,
                            onDismissMissed = viewModel::dismissMissedReminder,
                            onRescheduleMissed = viewModel::rescheduleReminder,
                            onSnoozeOneHour = viewModel::snoozeOneHour,
                            onToggleComplete = viewModel::toggleCompleted,
                            onReminderClick = viewModel::openEditReminder,
                            onChatClick = viewModel::openChat,
                            chatUnreadCount = if (chatUiState.isAuthenticated) chatUiState.totalUnreadCount else 0
                        )

                        AppTab.CALENDAR -> CalendarScreen(
                            reminders = reminders,
                            selectedYear = uiState.selectedYear,
                            selectedMonth = uiState.selectedMonth,
                            selectedDay = uiState.selectedDay,
                            nowMillis = uiState.nowMillis,
                            onJumpToToday = viewModel::jumpToToday,
                            onShiftMonth = viewModel::shiftMonth,
                            onSelectDay = viewModel::selectCalendarDay,
                            onReminderClick = viewModel::openEditReminder,
                            timetableUiState = timetableUiState,
                            activeTimetableDoc = activeTimetableDoc,
                            timetableEntries = timetableEntries,
                            onPickTimetableDocx = {
                                docxPickerLauncher.launch(
                                    arrayOf(
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                        "application/octet-stream"
                                    )
                                )
                            },
                            onTimetableGroupCodeChange = timetableViewModel::updateGroupCodeInput,
                            onTimetableExtractOrReprocess = timetableViewModel::extractOrReprocess,
                            onTimetableConfirmPreview = timetableViewModel::confirmAndSavePreview,
                            onTimetableCancelPreview = timetableViewModel::cancelPendingUpload,
                            onTimetableSelectDate = timetableViewModel::selectDate,
                            onTimetableShiftWeek = timetableViewModel::shiftWeek,
                            onTimetableJumpToToday = timetableViewModel::jumpToToday,
                            onTimetableSetDailyView = timetableViewModel::setDailyView,
                            onTimetableUpdateDraftReminder = timetableViewModel::updateDraftReminder,
                            onTimetableUpdateActiveReminder = timetableViewModel::updateActiveReminder,
                            onTimetablePreviewBriefing = timetableViewModel::previewNextDayBriefing,
                            onTimetableVerifyEntry = timetableViewModel::openEntryVerification,
                            onTimetableSaveCorrection = timetableViewModel::saveEntryCorrection,
                            onTimetableDismissVerification = timetableViewModel::dismissEntryVerification,
                            onTimetableDeleteDoc = timetableViewModel::deleteActiveTimetable,
                            onTimetableDismissError = timetableViewModel::dismissError,
                            initialSection = calendarInitialSection
                        )

                        AppTab.LECTURE -> LectureScreen(
                            uiState = lectureUiState,
                            lectures = lectures,
                            activeRecording = activeRecording,
                            playbackState = lecturePlayback,
                            onRequestPermissions = requestLecturePermissions,
                            onAddLecture = lectureViewModel::openAddLecture,
                            onEditLecture = lectureViewModel::openEditLecture,
                            onStartInstantRecord = lectureViewModel::startInstantRecording,
                            onStopRecording = lectureViewModel::stopActiveRecording,
                            onTogglePlayback = lectureViewModel::togglePlayback,
                            onSeekPlayback = lectureViewModel::seekPlayback,
                            onShareLecture = shareLectureAudio,
                            onDeleteLecture = lectureViewModel::deleteLecture
                        )

                        AppTab.FOCUS -> FocusScreen(
                            uiState = focusUiState,
                            prefs = focusPrefs,
                            stats = focusStats,
                            sessions = focusSessions,
                            reminders = reminders,
                            onSelectSection = focusViewModel::selectSection,
                            onSelectPreset = focusViewModel::selectPreset,
                            onSaveCustomDurations = focusViewModel::saveCustomDurations,
                            onDismissCustomDialog = focusViewModel::dismissCustomDialog,
                            onTogglePlayPause = focusViewModel::togglePlayPause,
                            onReset = focusViewModel::resetPhase,
                            onSkip = focusViewModel::skipPhase,
                            onSavePartial = focusViewModel::savePartialAndReset,
                            onOpenTaskPicker = focusViewModel::openTaskPicker,
                            onDismissTaskPicker = focusViewModel::dismissTaskPicker,
                            onSelectReminderAsTask = focusViewModel::selectReminderAsTask,
                            onSelectCustomTask = focusViewModel::selectCustomTask,
                            onToggleReduceDistractions = focusViewModel::toggleReduceDistractions,
                            onOpenDndSettings = openDndSettings,
                            onDismissDndDialog = focusViewModel::dismissDndPermissionDialog,
                            onDeleteSession = focusViewModel::deleteSession
                        )

                        AppTab.LIBRARY -> LibraryScreen(
                            uiState = libraryUiState,
                            categories = libraryCategories,
                            categoryItems = libraryCategoryItems,
                            onOpenCategory = libraryViewModel::openCategory,
                            onCloseCategory = libraryViewModel::closeCategory,
                            onSelectFilter = libraryViewModel::selectFilter,
                            onToggleSearch = libraryViewModel::toggleSearch,
                            onSearchQueryChange = libraryViewModel::updateSearchQuery,
                            onOpenCreateCategory = libraryViewModel::openCreateCategoryDialog,
                            onOpenRenameCategory = libraryViewModel::openRenameCategoryDialog,
                            onDismissCategoryDialog = libraryViewModel::dismissCategoryDialog,
                            onSaveCategory = libraryViewModel::saveCategory,
                            onDeleteCategory = libraryViewModel::deleteCategory,
                            onOpenAddChooser = libraryViewModel::openAddChooser,
                            onDismissAddChooser = libraryViewModel::dismissAddChooser,
                            onPickMedia = {
                                libraryViewModel.dismissAddChooser()
                                libraryMediaPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            onPickFiles = {
                                libraryViewModel.dismissAddChooser()
                                libraryFilePickerLauncher.launch(arrayOf("*/*"))
                            },
                            onOpenItem = openLibraryItem,
                            onShareItem = shareLibraryItem,
                            onDeleteItem = libraryViewModel::deleteItem,
                            onDismissPhotoPreview = libraryViewModel::dismissPhotoPreview
                        )

                        AppTab.SETTINGS -> SettingsScreen(
                            settings = settings,
                            permissionStatus = uiState.permissionStatus,
                            playingAudioId = playingAudioId,
                            isRingtoneExpanded = uiState.isRingtoneExpanded,
                            onSelectThemeMode = viewModel::setThemeMode,
                            onToggleQuietHours = viewModel::setQuietHoursEnabled,
                            onQuietRangeChanged = viewModel::setQuietRange,
                            onToggleSilentDuringClass = viewModel::setSilentDuringClass,
                            onToggleRingtoneExpanded = viewModel::toggleRingtoneExpanded,
                            onSelectRingtone = viewModel::selectAndPreviewRingtone,
                            onBatterySettingsClick = openBatterySettings,
                            onAlarmPermissionClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !uiState.permissionStatus.notificationsEnabled
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                    !uiState.permissionStatus.exactAlarmAllowed
                                ) {
                                    openExactAlarmSettings()
                                } else {
                                    openNotificationSettings()
                                }
                            },
                            onNotificationPermissionClick = openNotificationSettings,
                            onExactAlarmPermissionClick = openExactAlarmSettings,
                            onOverlayPermissionClick = openOverlaySettings,
                            onFullScreenPermissionClick = openFullScreenSettings,
                            onDiagnosticsClick = viewModel::openDiagnostics,
                            diagnosticsWarningCount = reminders.count {
                                !it.isCompleted && it.isEnabled &&
                                    it.triggerTimeMillis > uiState.nowMillis &&
                                    it.id !in uiState.registeredAlarmIds
                            },
                            focusDndEnabled = focusPrefs.reduceDistractions,
                            focusDndGranted = focusUiState.dndPolicyGranted,
                            onToggleFocusDnd = focusViewModel::toggleReduceDistractions,
                            onOpenDndSettings = openDndSettings,
                            lectureMicGranted = lectureUiState.permissions.microphoneGranted,
                            lectureStorageGranted = lectureUiState.permissions.storageGranted,
                            onRequestLecturePermissions = requestLecturePermissions,
                            onPreviewCurrentAudio = viewModel::previewCurrentAudioMode,
                            onTestSignalClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !uiState.permissionStatus.notificationsEnabled
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                viewModel.triggerTestSignal()
                            },
                            onTelegramClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/msunnatullayev"))
                                    )
                                }
                            },
                            isSharingApp = isSharingApp,
                            onShareAppClick = {
                                if (isSharingApp) return@SettingsScreen
                                isSharingApp = true
                                coroutineScope.launch {
                                    val result = CleanApkSharer.prepareCleanApkShare(context)
                                    isSharingApp = false
                                    when (result) {
                                        is ShareApkResult.Success -> {
                                            runCatching {
                                                context.startActivity(result.chooserIntent)
                                            }.onFailure {
                                                snackbarHostState.showSnackbar(
                                                    message = context.getString(R.string.share_app_no_target),
                                                    duration = SnackbarDuration.Short
                                                )
                                            }
                                        }
                                        is ShareApkResult.SplitApkUnsupported -> {
                                            snackbarHostState.showSnackbar(
                                                message = context.getString(R.string.share_app_split_error),
                                                duration = SnackbarDuration.Long
                                            )
                                        }
                                        is ShareApkResult.InvalidArchive -> {
                                            snackbarHostState.showSnackbar(
                                                message = result.message,
                                                duration = SnackbarDuration.Long
                                            )
                                        }
                                        is ShareApkResult.Unavailable -> {
                                            snackbarHostState.showSnackbar(
                                                message = result.message,
                                                duration = SnackbarDuration.Short
                                            )
                                        }
                                    }
                                }
                            },
                            profileDisplayName = profileUiState.savedProfile.fullName,
                            profileUsername = profileUiState.savedProfile.username,
                            profileAvatarUrl = profileUiState.savedProfile.avatarUrl,
                            profileAvatarLocalPath = if (profileUiState.isDemoMode) {
                                profileUiState.savedProfile.avatarUrl
                            } else {
                                ""
                            },
                            profileAvatarUpdatedAt = profileUiState.lastRealtimePulseMillis,
                            isProfileSignedIn = profileUiState.isLoggedIn,
                            onOpenProfileClick = viewModel::openProfile
                        )
                    }
                }

                EmeFloatingBottomBar(
                    currentTab = uiState.currentTab,
                    onTabSelected = viewModel::selectTab,
                    onAddClick = {
                        when (uiState.currentTab) {
                            AppTab.LECTURE -> lectureViewModel.openAddLecture()
                            AppTab.LIBRARY -> libraryViewModel.openAddChooser()
                            AppTab.CALENDAR -> {
                                val preselected = UzbekDateUtils.startOfDayMillis(
                                    uiState.selectedYear,
                                    uiState.selectedMonth,
                                    uiState.selectedDay
                                )
                                viewModel.openAddReminder(preselected)
                            }
                            else -> viewModel.openAddReminder(null)
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )

                AnimatedVisibility(
                    visible = uiState.isAddEditOpen,
                    enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut()
                ) {
                    AddEditScreen(
                        existingReminder = uiState.editingReminder,
                        onBack = viewModel::closeAddEdit,
                        onSave = viewModel::saveReminder,
                        onDelete = viewModel::deleteReminder,
                        onStartFocus = { reminder ->
                            focusViewModel.selectReminderAsTask(reminder)
                            viewModel.closeAddEdit()
                            viewModel.selectTab(AppTab.FOCUS)
                        }
                    )
                }

                AnimatedVisibility(
                    visible = uiState.isDashboardOpen,
                    enter = slideInVertically(initialOffsetY = { it / 3 }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it / 3 }) + fadeOut()
                ) {
                    DashboardScreen(
                        isDark = when (settings.themeMode) {
                            ThemeMode.DARK -> true
                            ThemeMode.LIGHT -> false
                            ThemeMode.SYSTEM -> isSystemInDarkTheme()
                        },
                        nowMillis = uiState.nowMillis,
                        reminders = reminders,
                        focusSessions = focusSessions,
                        lectures = lectures,
                        libraryCategories = libraryCategories,
                        libraryItems = allLibraryItems,
                        timetableEntries = timetableEntries,
                        onToggleTheme = viewModel::setThemeMode,
                        onBack = viewModel::closeDashboard
                    )
                }

                val startGoogleSignIn: () -> Unit = {
                    profileViewModel.startGoogleSignIn { url ->
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }.onFailure {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar(
                                    message = "Brauzerni ochib bo'lmadi",
                                    duration = SnackbarDuration.Short
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = uiState.isProfileOpen,
                    enter = slideInVertically(initialOffsetY = { it / 3 }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it / 3 }) + fadeOut()
                ) {
                    ProfileSettingsScreen(
                        uiState = profileUiState,
                        isDark = when (settings.themeMode) {
                            ThemeMode.DARK -> true
                            ThemeMode.LIGHT -> false
                            ThemeMode.SYSTEM -> isSystemInDarkTheme()
                        },
                        onBack = viewModel::closeProfile,
                        onStartGoogleSignIn = startGoogleSignIn,
                        onAvatarPicked = profileViewModel::onAvatarPicked,
                        onFullNameChanged = profileViewModel::onFullNameChanged,
                        onUsernameChanged = profileViewModel::onUsernameChanged,
                        onBioChanged = profileViewModel::onBioChanged,
                        onSaveProfile = profileViewModel::saveProfile,
                        onRequestSignOut = profileViewModel::requestSignOut,
                        onDismissSignOut = profileViewModel::dismissSignOutDialog,
                        onConfirmSignOut = profileViewModel::confirmSignOut,
                        onConsumeFeedback = profileViewModel::consumeFeedback
                    )
                }

                AnimatedVisibility(
                    visible = uiState.isChatOpen,
                    enter = slideInVertically(initialOffsetY = { it / 3 }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it / 3 }) + fadeOut()
                ) {
                    ChatScreen(
                        uiState = chatUiState,
                        isDark = when (settings.themeMode) {
                            ThemeMode.DARK -> true
                            ThemeMode.LIGHT -> false
                            ThemeMode.SYSTEM -> isSystemInDarkTheme()
                        },
                        onToggleTheme = viewModel::setThemeMode,
                        onBack = viewModel::closeChat,
                        onSearchQueryChanged = chatViewModel::onSearchQueryChanged,
                        onOpenDirectWithUser = chatViewModel::openDirectWithUser,
                        onOpenConversation = chatViewModel::openConversation,
                        onCloseConversation = chatViewModel::closeActiveConversation,
                        onComposerTextChanged = chatViewModel::onComposerTextChanged,
                        onSendText = chatViewModel::sendTextMessage,
                        onOpenAttachment = { chatViewModel.setAttachmentSheetOpen(true) },
                        onDismissAttachment = { chatViewModel.setAttachmentSheetOpen(false) },
                        onSendModule = { type, title, subtitle ->
                            chatViewModel.sendModuleCard(type, title, subtitle)
                        },
                        onModuleCardAction = { msg ->
                            chatViewModel.handleModuleCardAction(msg) { focusTask ->
                                focusViewModel.selectCustomTask(focusTask)
                                viewModel.closeChat()
                                viewModel.selectTab(AppTab.FOCUS)
                            }
                        },
                        onToggleReaction = chatViewModel::toggleReaction,
                        onStartGoogleSignIn = startGoogleSignIn,
                        onOpenCreateGroup = { chatViewModel.setCreateGroupOpen(true) },
                        onDismissCreateGroup = { chatViewModel.setCreateGroupOpen(false) },
                        onCreateGroup = chatViewModel::createGroup,
                        onOpenGroupDrawer = { chatViewModel.setGroupDrawerOpen(true) },
                        onDismissGroupDrawer = { chatViewModel.setGroupDrawerOpen(false) },
                        onOpenGroupEdit = { chatViewModel.setGroupEditOpen(true) },
                        onDismissGroupEdit = { chatViewModel.setGroupEditOpen(false) },
                        onToggleMuteGroup = chatViewModel::toggleMuteActiveGroup,
                        onJoinPublicGroup = chatViewModel::joinActivePublicGroup,
                        onUpdateGroup = chatViewModel::updateActiveGroup,
                        onProcessGroupPhoto = chatViewModel::processGroupPhoto,
                        onSearchUsersForMemberPicker = chatViewModel::searchUsersForMemberPicker,
                        onRegenerateInviteCode = chatViewModel::regenerateActiveInviteCode,
                        onAddMember = chatViewModel::addMemberByUsername,
                        onKickMember = chatViewModel::kickMember,
                        onToggleAdmin = chatViewModel::toggleMemberAdmin,
                        onLeaveGroup = chatViewModel::leaveActiveGroup,
                        onDeleteGroup = chatViewModel::deleteActiveGroup,
                        onConsumeFeedback = chatViewModel::consumeFeedback
                    )
                }

                AnimatedVisibility(
                    visible = uiState.isDiagnosticsOpen,
                    enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut()
                ) {
                    DiagnosticsScreen(
                        settings = settings,
                        reminders = reminders,
                        registeredAlarmIds = uiState.registeredAlarmIds,
                        permissionStatus = uiState.permissionStatus,
                        isRecovering = uiState.isRecovering,
                        nowMillis = uiState.nowMillis,
                        onBack = viewModel::closeDiagnostics,
                        onRefresh = {
                            viewModel.refreshPermissions()
                            viewModel.refreshDiagnostics()
                        },
                        onRunRecovery = viewModel::runManualRecovery,
                        onRetryReminder = viewModel::rescheduleSingleReminder,
                        onToggleEnabled = viewModel::toggleReminderEnabled,
                        onOpenReminder = { rem ->
                            viewModel.closeDiagnostics()
                            viewModel.openEditReminder(rem)
                        },
                        onNotificationPermissionClick = openNotificationSettings,
                        onExactAlarmPermissionClick = openExactAlarmSettings,
                        onBatterySettingsClick = openBatterySettings,
                        onOverlayPermissionClick = openOverlaySettings,
                        onFullScreenPermissionClick = openFullScreenSettings
                    )
                }

                AnimatedVisibility(
                    visible = lectureUiState.isAddEditOpen,
                    enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut()
                ) {
                    LectureAddEditScreen(
                        existingLecture = lectureUiState.editingLecture,
                        onBack = lectureViewModel::closeAddEdit,
                        onSave = lectureViewModel::saveLecture,
                        onDelete = lectureViewModel::deleteLecture
                    )
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 100.dp, start = 20.dp, end = 20.dp)
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = RoundedCornerShape(18.dp),
                        containerColor = c.dialogContainer,
                        contentColor = c.textPrimary,
                        actionColor = c.primaryBright
                    )
                }

                if (uiState.showExactAlarmPermissionDialog) {
                    AlertDialog(
                        onDismissRequest = viewModel::dismissExactAlarmPermissionDialog,
                        containerColor = c.dialogContainer,
                        title = {
                            Text(
                                text = stringResource(R.string.exact_perm_dialog_title),
                                color = c.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.exact_perm_dialog_message),
                                color = c.textSecondary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    openExactAlarmSettings()
                                    viewModel.dismissExactAlarmPermissionDialog()
                                }
                            ) {
                                Text(
                                    text = stringResource(R.string.open_settings),
                                    color = c.primaryBright,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = viewModel::dismissExactAlarmPermissionDialog) {
                                Text(
                                    text = stringResource(R.string.perm_dialog_later),
                                    color = c.textSecondary
                                )
                            }
                        }
                    )
                }

                if (uiState.showNotificationPermissionDialog) {
                    AlertDialog(
                        onDismissRequest = viewModel::dismissNotificationPermissionDialog,
                        containerColor = c.dialogContainer,
                        title = {
                            Text(
                                text = stringResource(R.string.notif_perm_dialog_title),
                                color = c.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.notif_perm_dialog_message),
                                color = c.textSecondary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    openNotificationSettings()
                                    viewModel.dismissNotificationPermissionDialog()
                                }
                            ) {
                                Text(
                                    text = stringResource(R.string.open_settings),
                                    color = c.primaryBright,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = viewModel::dismissNotificationPermissionDialog) {
                                Text(
                                    text = stringResource(R.string.perm_dialog_later),
                                    color = c.textSecondary
                                )
                            }
                        }
                    )
                }

                if (uiState.showFullScreenPermissionDialog) {
                    val perms = uiState.permissionStatus
                    AlertDialog(
                        onDismissRequest = viewModel::dismissFullScreenPermissionDialog,
                        containerColor = c.dialogContainer,
                        title = {
                            Text(
                                text = stringResource(R.string.perm_dialog_title),
                                color = c.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = stringResource(R.string.perm_dialog_message),
                                    color = c.textSecondary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(Modifier.height(2.dp))
                                if (!perms.overlayAllowed) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = c.primaryContainer,
                                        onClick = openOverlaySettings,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = stringResource(R.string.setting_overlay_perm),
                                                color = c.primaryBright,
                                                fontWeight = FontWeight.SemiBold,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            Text(
                                                text = stringResource(R.string.status_disabled),
                                                color = c.amber,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                }
                                if (!perms.fullScreenIntentAllowed) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = c.primaryContainer,
                                        onClick = openFullScreenSettings,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = stringResource(R.string.setting_fullscreen_perm),
                                                color = c.primaryBright,
                                                fontWeight = FontWeight.SemiBold,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            Text(
                                                text = stringResource(R.string.status_disabled),
                                                color = c.amber,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    if (!perms.overlayAllowed) {
                                        openOverlaySettings()
                                    } else {
                                        openFullScreenSettings()
                                    }
                                    viewModel.dismissFullScreenPermissionDialog()
                                }
                            ) {
                                Text(
                                    text = stringResource(R.string.perm_dialog_enable),
                                    color = c.primaryBright,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = viewModel::dismissFullScreenPermissionDialog) {
                                Text(
                                    text = stringResource(R.string.perm_dialog_later),
                                    color = c.textSecondary
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}
