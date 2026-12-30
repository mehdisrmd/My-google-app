package com.example

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.notification.LockdownNotificationManager
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.focus.SmartFocusEngine
import com.example.ui.i18n.AppStrings.tr
import com.example.ui.info.AppInfo
import com.example.ui.info.InfoAndUpdateScreen
import com.example.data.blocklist.BlocklistActivationGate
import com.example.data.blocklist.BlocklistSources
import com.example.ui.keywords.BlocklistWaitScreen
import com.example.ui.keywords.KeywordManagerScreen
import com.example.ui.keywords.SourceUpdateUiState
import com.example.ui.limits.AppLimitsAndSectionsScreen
import com.example.ui.lockdown.LockdownActivity
import com.example.ui.panic.PanicModeDialog
import com.example.ui.report.ReportBugDialog
import com.example.ui.security.PinLockOverlay
import com.example.ui.security.BlackoutPrivacyCurtain
import com.example.ui.streak.NoBeepStreakScreen
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.GlassGlowBackground
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.CyanTelemetry
import com.example.ui.theme.EmeraldShield
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.liquidGlass
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.SeasonalTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianTextPrimary
import com.example.ui.theme.ObsidianTextSecondary
import com.example.util.ShakeDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.rememberDrawerState
import com.example.ui.dashboard.MiddleSectionBlockerCard
import com.example.ui.dashboard.PerAppInternetCard
import com.example.ui.focus.SmartFocusDashboardCard
import com.example.ui.keywords.BlockLogView

enum class ScreenTab {
    DASHBOARD,
    STREAK,
    LIMITS,
    KEYWORDS,
    INFO
}

/**
 * #69 (batch 6): pages reachable from the navigation drawer. Each one
 * hosts a secondary section that used to live inside the dashboard
 * dropdowns or the Rules tab; the five primary tabs are unchanged.
 */
enum class DrawerPage {
    BLOCK_LOG,
    SECTION_GUARD,
    PER_APP_INTERNET,
    SMART_FOCUS
}

class MainActivity : ComponentActivity() {

    private var openPanicModeRequest by mutableStateOf(false)

    // Shake-to-report (#22): MainContent consumes this flag and opens the
    // report dialog. Set only by the hard-shake detector below.
    private var shakeReportRequest by mutableStateOf(false)

    private val shakeDetector = ShakeDetector()

    private val sensorManager: SensorManager? by lazy {
        getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }

    private val shakeSensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
            // Never fire while a lockdown is running (the LockdownActivity
            // normally covers us and pauses this activity anyway — this is
            // the belt-and-braces check for the moment of the shake).
            val app = runCatching { ShieldApplication.instance }.getOrNull() ?: return
            if (app.preferences.isCurrentlyLocked()) return
            val fired = shakeDetector.onSample(
                timestampMs = event.timestamp / 1_000_000L,
                x = event.values[0],
                y = event.values[1],
                z = event.values[2]
            )
            if (fired) {
                shakeReportRequest = true
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        syncWindowSecureFlag()

        // Notifications are minimal by design: create the streak channel and
        // make sure the single daily 9:00 AM streak alarm is scheduled.
        LockdownNotificationManager.createNotificationChannel(this)
        LockdownNotificationManager.scheduleDailyStreakAlarm(this)

        handleNotificationIntent(intent)

        setContent {
            val app = ShieldApplication.instance
            val isDarkTheme by app.preferences.isDarkTheme.collectAsStateWithLifecycle()
            val isPersianLanguage by app.preferences.isPersianLanguage.collectAsStateWithLifecycle()
            val seasonalThemeName by app.preferences.seasonalThemeName.collectAsStateWithLifecycle()

            MyApplicationTheme(
                darkTheme = isDarkTheme,
                isPersianRtl = isPersianLanguage,
                seasonalTheme = SeasonalTheme.fromName(seasonalThemeName)
            ) {
                MainContent(
                    openPanicModeExternal = openPanicModeRequest,
                    onConsumePanicModeExternal = { openPanicModeRequest = false },
                    shakeReportExternal = shakeReportRequest,
                    onConsumeShakeReportExternal = { shakeReportRequest = false },
                    onSyncWindowSecureFlag = { syncWindowSecureFlag() },
                    onTriggerLockdown = { triggerWord, minutes ->
                        triggerLockdown(triggerWord, minutes)
                    }
                )
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Block CTRL key shortcuts
        if (event.keyCode == KeyEvent.KEYCODE_CTRL_LEFT ||
            event.keyCode == KeyEvent.KEYCODE_CTRL_RIGHT ||
            event.isCtrlPressed
        ) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    fun syncWindowSecureFlag() {
        val app = runCatching { ShieldApplication.instance }.getOrNull() ?: return
        val shouldApplySecure = app.preferences.isFlagSecureCurrentlyActive()
        if (shouldApplySecure) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val isQuickLock = intent.action == LockdownNotificationManager.ACTION_QUICK_EMERGENCY_LOCK ||
            intent.getBooleanExtra(EXTRA_QUICK_EMERGENCY_LOCK, false)
        if (isQuickLock) {
            intent.removeExtra(EXTRA_QUICK_EMERGENCY_LOCK)
            intent.action = null
            val app = runCatching { ShieldApplication.instance }.getOrNull()
            app?.preferences?.incrementUrgesDefeated()
            val lockMins = app?.preferences?.getLockDurationMinutes() ?: 15
            triggerLockdown("Notification Quick Panic Lock (${lockMins}m)", lockMins)
            return
        }

        val isOpenPanic = intent.action == LockdownNotificationManager.ACTION_OPEN_PANIC_MODE ||
            intent.getBooleanExtra(EXTRA_OPEN_PANIC_MODE, false)
        if (isOpenPanic) {
            intent.removeExtra(EXTRA_OPEN_PANIC_MODE)
            intent.action = null
            openPanicModeRequest = true
        }
    }

    override fun onResume() {
        super.onResume()
        syncWindowSecureFlag()
        checkActiveLockdown()
        registerShakeListener()
    }

    override fun onPause() {
        // Shake-to-report is foreground-only: the accelerometer listener
        // lives exactly between onResume and onPause.
        sensorManager?.unregisterListener(shakeSensorListener)
        super.onPause()
    }

    private fun registerShakeListener() {
        val manager = sensorManager ?: return
        val accelerometer = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        shakeDetector.reset()
        manager.registerListener(
            shakeSensorListener,
            accelerometer,
            SensorManager.SENSOR_DELAY_GAME
        )
    }

    private fun checkActiveLockdown() {
        val app = runCatching { ShieldApplication.instance }.getOrNull() ?: return
        if (app.preferences.isCurrentlyLocked()) {
            val intent = Intent(this, LockdownActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            }
            startActivity(intent)
        }
    }

    private fun triggerLockdown(triggerWord: String, minutes: Int) {
        val app = ShieldApplication.instance
        val endTime = app.preferences.startLockdown(
            durationMinutes = minutes,
            triggerWord = triggerWord,
            sourceApp = "usafe Enforcement"
        )
        val intent = Intent(this, LockdownActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(LockdownActivity.EXTRA_STRICT_MODE, app.preferences.getStrictModeEnabled())
            putExtra(LockdownActivity.EXTRA_TRIGGER_WORD, triggerWord)
            putExtra(LockdownActivity.EXTRA_SOURCE_APP, "usafe Enforcement")
            putExtra(LockdownActivity.EXTRA_END_TIME_EPOCH, endTime)
        }
        startActivity(intent)
    }

    companion object {
        const val EXTRA_OPEN_PANIC_MODE = "extra_open_panic_mode"
        const val EXTRA_QUICK_EMERGENCY_LOCK = "extra_quick_emergency_lock"
    }
}

@Composable
fun MainContent(
    openPanicModeExternal: Boolean = false,
    onConsumePanicModeExternal: () -> Unit = {},
    shakeReportExternal: Boolean = false,
    onConsumeShakeReportExternal: () -> Unit = {},
    onSyncWindowSecureFlag: () -> Unit = {},
    onTriggerLockdown: (triggerWord: String, minutes: Int) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val app = ShieldApplication.instance
    val repository = app.repository
    val preferences = app.preferences
    val coroutineScope = rememberCoroutineScope()

    var currentTab by remember { mutableStateOf(ScreenTab.DASHBOARD) }

    // #69 (batch 6): navigation drawer state. A non-null drawerPage
    // replaces the tab content with that drawer's own page (Back or
    // the page's back row returns to the tabs).
    var drawerPage by remember { mutableStateOf<DrawerPage?>(null) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val isVpnConfigBlockEnabled by preferences.isVpnConfigBlockEnabled
        .collectAsStateWithLifecycle()
    var showPanicModeDialog by remember { mutableStateOf(false) }
    var showReportBugDialog by remember { mutableStateOf(false) }

    // #52 (batch 4): POST_NOTIFICATIONS is NEVER requested at launch.
    // The permission is asked for only from inside the app — the
    // Notifications row of the dashboard's Permission Setup card (see
    // DashboardScreen) — and every posting path already checks
    // LockdownNotificationManager.hasNotificationPermission and skips
    // silently when it is not granted.

    val isProtectionEnabled by preferences.isProtectionEnabled.collectAsStateWithLifecycle()
    val lockDurationMinutes by preferences.lockDurationMinutes.collectAsStateWithLifecycle()
    val strictModeEnabled by preferences.strictModeEnabled.collectAsStateWithLifecycle()

    val isBlackoutPrivacyShieldEnabled by preferences.isBlackoutPrivacyShieldEnabled.collectAsStateWithLifecycle()
    val screenshotTempUnlockUntil by preferences.screenshotTemporaryUnlockUntil.collectAsStateWithLifecycle()
    val isSmartFocusEnabled by preferences.isSmartFocusEnabled.collectAsStateWithLifecycle()

    val isDarkTheme by preferences.isDarkTheme.collectAsStateWithLifecycle()
    val isPersianLanguage by preferences.isPersianLanguage.collectAsStateWithLifecycle()

    // #7: the PIN gate is mandatory — every (re)created activity starts
    // locked, and the overlay itself routes to setup when no PIN exists.
    var isPinSessionLocked by remember {
        mutableStateOf(true)
    }

    // #30 (batch 2): the PIN is demanded on EVERY entry into the app UI.
    // (a) When a lockdown ends, preferences raise the relock flag (see
    // ShieldPreferences.clearLockdown) — consume it here so returning
    // from the block screen lands on the PIN gate, never inside.
    val pinRelockRequired by preferences.pinRelockRequired.collectAsStateWithLifecycle()
    LaunchedEffect(pinRelockRequired) {
        if (pinRelockRequired) {
            isPinSessionLocked = true
            preferences.setPinRelockRequired(false)
        }
    }

    // (b) Leaving the app and coming back re-locks too: ON_STOP arms the
    // relock, ON_RESUME applies it (only once a PIN exists — the first
    // setup flow must not fight itself).
    var relockOnNextResume by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    relockOnNextResume = true
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (relockOnNextResume) {
                        relockOnNextResume = false
                        if (preferences.isPinSet()) {
                            isPinSessionLocked = true
                        }
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // #13 first-launch gate: while no adult domain list exists on disk,
    // a wait screen covers the app and the first download runs. A failed
    // download is not a lockout — the wait screen offers Retry, or
    // continuing with the built-in starter list (see BlocklistWaitScreen).
    // #50 (batch 3): once the user has left that screen without a list
    // (Skip / starter seed), it never covers the app again — the
    // dismissal is persisted, so later launches go straight in and the
    // download page can never trap the user in a loop.
    var blocklistGatePassed by remember {
        mutableStateOf(
            app.adultBlocklistStore.hasList() || preferences.isBlocklistGateDismissed()
        )
    }
    var blocklistDownloadFailed by remember { mutableStateOf(false) }

    // #49 (batch 3): the persisted, user-managed blocklist repositories
    // shown and edited in the Rules tab's Adult Block card.
    val blocklistSources by preferences.blocklistSources.collectAsStateWithLifecycle()

    // #50 (batch 3): turning protection ON while the list is still only
    // the fallback seed shows this dialog instead of activating — the
    // ONLY place the missing list update is demanded.
    var showBlocklistGateDialog by remember { mutableStateOf(false) }

    fun startBlocklistDownload() {
        coroutineScope.launch {
            blocklistDownloadFailed = false
            val result = app.adultBlocklistUpdater.updateNow()
            if (result.success || app.adultBlocklistStore.hasList()) {
                blocklistGatePassed = true
            } else {
                blocklistDownloadFailed = true
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!blocklistGatePassed) {
            startBlocklistDownload()
        }
    }

    // #12/#13 adult blocking state for the Rules tab card.
    val isAdultBlockEnabled by preferences.isAdultBlockEnabled.collectAsStateWithLifecycle()
    val blocklistLastUpdatedMs by preferences.adultBlocklistLastUpdatedMs.collectAsStateWithLifecycle()
    val blocklistDomainCount by preferences.adultBlocklistDomainCount.collectAsStateWithLifecycle()
    val userBlocklistDomains by preferences.userBlocklistDomains.collectAsStateWithLifecycle()
    var isBlocklistUpdating by remember { mutableStateOf(false) }
    // #61 (batch 5): per-repository update states for the Adult Block
    // card, keyed by BlocklistSources.keyFor.
    var blocklistSourceUpdateStates by remember {
        mutableStateOf<Map<String, SourceUpdateUiState>>(emptyMap())
    }
    var isAppInBackgroundCurtain by remember { mutableStateOf(false) }

    LaunchedEffect(isBlackoutPrivacyShieldEnabled, screenshotTempUnlockUntil) {
        onSyncWindowSecureFlag()
    }

    DisposableEffect(lifecycleOwner, isBlackoutPrivacyShieldEnabled) {
        if (!isBlackoutPrivacyShieldEnabled) {
            isAppInBackgroundCurtain = false
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    isAppInBackgroundCurtain = isBlackoutPrivacyShieldEnabled
                }
                Lifecycle.Event.ON_RESUME -> {
                    isAppInBackgroundCurtain = false
                    onSyncWindowSecureFlag()
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(openPanicModeExternal) {
        if (openPanicModeExternal) {
            showPanicModeDialog = true
            onConsumePanicModeExternal()
        }
    }

    // Shake-to-report (#22): a hard shake (detected in MainActivity while
    // resumed) opens the report box — unless the PIN gate or the
    // first-launch blocklist gate is covering the app, in which case the
    // request is simply dropped.
    LaunchedEffect(shakeReportExternal) {
        if (shakeReportExternal) {
            if (!isPinSessionLocked && blocklistGatePassed) {
                showReportBugDialog = true
            }
            onConsumeShakeReportExternal()
        }
    }

    val streakStartTimestamp by preferences.streakStartTimestamp.collectAsStateWithLifecycle()
    val longestStreakDays by preferences.longestStreakDays.collectAsStateWithLifecycle()
    val slipsCount by preferences.slipsCount.collectAsStateWithLifecycle()
    val urgesDefeatedCount by preferences.urgesDefeatedCount.collectAsStateWithLifecycle()
    val personalPledge by preferences.personalPledge.collectAsStateWithLifecycle()
    val usageRefreshTrigger by preferences.usageRefreshTrigger.collectAsStateWithLifecycle()

    val keywords by repository.allKeywords.collectAsStateWithLifecycle(initialValue = emptyList())
    val incidents by repository.allIncidents.collectAsStateWithLifecycle(initialValue = emptyList())
    val incidentCount by repository.incidentCount.collectAsStateWithLifecycle(initialValue = 0)

    val appLimits by repository.allAppUsageLimits.collectAsStateWithLifecycle(initialValue = emptyList())
    val sectionRules by repository.allSectionRules.collectAsStateWithLifecycle(initialValue = emptyList())
    val focusSlots by repository.allFocusSlots.collectAsStateWithLifecycle(initialValue = emptyList())

    val streakDays = remember(streakStartTimestamp, incidents) { preferences.getStreakDays() }

    // Periodic Smart Focus Deep Work schedule evaluator
    LaunchedEffect(focusSlots, isSmartFocusEnabled, isProtectionEnabled) {
        while (true) {
            if (isProtectionEnabled && isSmartFocusEnabled && focusSlots.isNotEmpty()) {
                val activeMatch = SmartFocusEngine.checkAndFindActiveSlotToTrigger(
                    slots = focusSlots,
                    preferences = preferences
                )
                if (activeMatch != null) {
                    val (slot, remainingMinutes) = activeMatch
                    preferences.markFocusSlotTriggeredToday(slot.id)
                    coroutineScope.launch {
                        repository.recordIncident(
                            matchedWord = "Smart Focus: ${slot.title} (${slot.formattedTimeRange()})",
                            sourceApp = "Smart Focus Deep Work",
                            durationMinutes = remainingMinutes
                        )
                    }
                    onTriggerLockdown(
                        "Smart Focus: ${slot.title} (${slot.formattedTimeRange()})",
                        remainingMinutes
                    )
                }
            }
            delay(15_000L)
        }
    }

    BackHandler(enabled = drawerPage != null) {
        drawerPage = null
    }

    BackHandler(enabled = drawerPage == null && currentTab != ScreenTab.DASHBOARD) {
        currentTab = ScreenTab.DASHBOARD
    }

    // #69 (batch 6): the navigation drawer wraps the whole shell.
    // Its entries open dedicated pages for the secondary sections
    // (Block Log, Section Guard, Per-App Internet, Smart Focus).
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = ObsidianCard,
                modifier = Modifier.width(300.dp)
            ) {
                Text(
                    text = tr("More", "بیشتر"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 8.dp)
                )
                NavigationDrawerItem(
                    label = { Text(tr("Block Log", "گزارش مسدودی‌ها")) },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null
                        )
                    },
                    selected = drawerPage == DrawerPage.BLOCK_LOG,
                    onClick = {
                        drawerPage = DrawerPage.BLOCK_LOG
                        coroutineScope.launch { drawerState.close() }
                    },
                    modifier = Modifier
                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                        .testTag("drawer_item_block_log")
                )
                NavigationDrawerItem(
                    label = {
                        Text(tr("Section Guard", "محافظ بخش‌های برنامه"))
                    },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.VisibilityOff,
                            contentDescription = null
                        )
                    },
                    selected = drawerPage == DrawerPage.SECTION_GUARD,
                    onClick = {
                        drawerPage = DrawerPage.SECTION_GUARD
                        coroutineScope.launch { drawerState.close() }
                    },
                    modifier = Modifier
                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                        .testTag("drawer_item_section_guard")
                )
                NavigationDrawerItem(
                    label = {
                        Text(tr("Per-App Internet", "اینترنت برنامه‌ها"))
                    },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.WifiOff,
                            contentDescription = null
                        )
                    },
                    selected = drawerPage == DrawerPage.PER_APP_INTERNET,
                    onClick = {
                        drawerPage = DrawerPage.PER_APP_INTERNET
                        coroutineScope.launch { drawerState.close() }
                    },
                    modifier = Modifier
                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                        .testTag("drawer_item_per_app_internet")
                )
                NavigationDrawerItem(
                    label = { Text(tr("Smart Focus", "تمرکز هوشمند")) },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = null
                        )
                    },
                    selected = drawerPage == DrawerPage.SMART_FOCUS,
                    onClick = {
                        drawerPage = DrawerPage.SMART_FOCUS
                        coroutineScope.launch { drawerState.close() }
                    },
                    modifier = Modifier
                        .padding(NavigationDrawerItemDefaults.ItemPadding)
                        .testTag("drawer_item_smart_focus")
                )
                Text(
                    text = tr(
                        "Secondary tools live here; the main tabs below stay as they are.",
                        "ابزارهای فرعی اینجاست؛ زبانه‌های اصلی پایین مثل قبل می‌مانند."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianTextSecondary,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp)
                )
            }
        }
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Liquid Glass: ambient purple glows live behind the whole UI;
        // translucent surfaces above them read as real glass.
        GlassGlowBackground()
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                XBlockerCompactTopBar(
                    isDarkTheme = isDarkTheme,
                    isPersianLanguage = isPersianLanguage,
                    onToggleTheme = { preferences.setDarkTheme(!isDarkTheme) },
                    onToggleLanguage = { preferences.setPersianLanguage(!isPersianLanguage) },
                    onOpenDrawer = { coroutineScope.launch { drawerState.open() } }
                )
            },
            bottomBar = {
                // Minimal floating tab bar (#23): a slim Liquid Glass pill
                // detached from the screen edges, replacing the stock
                // Material3 NavigationBar. Only the selected destination
                // shows its label, inside a soft accent pill; the other
                // four are quiet icons. Same five destinations, same
                // navigation logic — visuals/UX only.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .shadow(
                                elevation = 14.dp,
                                shape = RoundedCornerShape(36.dp),
                                clip = false
                            )
                            .liquidGlass(
                                shape = RoundedCornerShape(36.dp),
                                fillAlpha = 0.72f
                            )
                            .height(62.dp)
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        XBlockerNavItem(
                            tab = ScreenTab.DASHBOARD,
                            currentTab = currentTab,
                            icon = Icons.Default.Shield,
                            label = tr("Shield", "محافظ"),
                            testTag = "nav_tab_dashboard",
                            onSelect = {
                                // #96 (batch 8): bottom nav must work
                                // from drawer-opened pages too — clear
                                // the drawer page so the tapped main
                                // section actually shows.
                                drawerPage = null
                                currentTab = it
                            }
                        )
                        XBlockerNavItem(
                            tab = ScreenTab.STREAK,
                            currentTab = currentTab,
                            icon = Icons.Default.Whatshot,
                            label = tr("Streak", "پاک‌زیستی"),
                            testTag = "nav_tab_streak",
                            onSelect = {
                                // #96 (batch 8): bottom nav must work
                                // from drawer-opened pages too — clear
                                // the drawer page so the tapped main
                                // section actually shows.
                                drawerPage = null
                                currentTab = it
                            }
                        )
                        XBlockerNavItem(
                            tab = ScreenTab.LIMITS,
                            currentTab = currentTab,
                            icon = Icons.Default.HourglassBottom,
                            label = tr("Limits", "محدودیت"),
                            testTag = "nav_tab_limits",
                            onSelect = {
                                // #96 (batch 8): bottom nav must work
                                // from drawer-opened pages too — clear
                                // the drawer page so the tapped main
                                // section actually shows.
                                drawerPage = null
                                currentTab = it
                            }
                        )
                        XBlockerNavItem(
                            tab = ScreenTab.KEYWORDS,
                            currentTab = currentTab,
                            icon = Icons.Default.Block,
                            label = tr("Rules", "قوانین"),
                            testTag = "nav_tab_keywords",
                            onSelect = {
                                // #96 (batch 8): bottom nav must work
                                // from drawer-opened pages too — clear
                                // the drawer page so the tapped main
                                // section actually shows.
                                drawerPage = null
                                currentTab = it
                            }
                        )
                        XBlockerNavItem(
                            tab = ScreenTab.INFO,
                            currentTab = currentTab,
                            icon = Icons.Default.Info,
                            label = tr("Info", "اطلاعات"),
                            testTag = "nav_tab_info",
                            onSelect = {
                                // #96 (batch 8): bottom nav must work
                                // from drawer-opened pages too — clear
                                // the drawer page so the tapped main
                                // section actually shows.
                                drawerPage = null
                                currentTab = it
                            }
                        )
                    }
                }
            }
        ) { innerPadding ->
            // #69 (batch 6): while a drawer page is open it replaces
            // the tab content (the bottom tab bar stays visible; Back
            // returns to the tabs).
            val openDrawerPage = drawerPage
            if (openDrawerPage != null) {
                when (openDrawerPage) {
                    DrawerPage.BLOCK_LOG -> BlockLogView(
                        incidents = incidents,
                        streakDays = streakDays,
                        appLimits = appLimits,
                        preferences = preferences,
                        usageRefreshTrigger = usageRefreshTrigger,
                        onBack = { drawerPage = null },
                        onDeleteIncidents = { toDelete ->
                            coroutineScope.launch { repository.deleteIncidents(toDelete) }
                        },
                        onClearHistory = {
                            coroutineScope.launch { repository.clearHistory() }
                        },
                        modifier = Modifier.padding(innerPadding)
                    )

                    DrawerPage.SECTION_GUARD -> DrawerSectionPage(
                        titleEn = "Section Guard",
                        titleFa = "محافظ بخش‌های برنامه",
                        onBack = { drawerPage = null },
                        modifier = Modifier.padding(innerPadding)
                    ) {
                        MiddleSectionBlockerCard(
                            sectionRules = sectionRules,
                            onToggleSectionRule = { rule ->
                                coroutineScope.launch { repository.toggleSectionRule(rule) }
                            },
                            onAddSectionRule = { rule ->
                                coroutineScope.launch { repository.saveSectionRule(rule) }
                            }
                        )
                    }

                    DrawerPage.PER_APP_INTERNET -> DrawerSectionPage(
                        titleEn = "Per-App Internet",
                        titleFa = "اینترنت برنامه‌ها",
                        onBack = { drawerPage = null },
                        modifier = Modifier.padding(innerPadding)
                    ) {
                        PerAppInternetCard(
                            preferences = preferences,
                            vpnGuardEnabled = isVpnConfigBlockEnabled
                        )
                    }

                    DrawerPage.SMART_FOCUS -> DrawerSectionPage(
                        titleEn = "Smart Focus",
                        titleFa = "تمرکز هوشمند",
                        onBack = { drawerPage = null },
                        modifier = Modifier.padding(innerPadding)
                    ) {
                        SmartFocusDashboardCard(
                            focusSlots = focusSlots,
                            isSmartFocusEnabled = isSmartFocusEnabled,
                            onToggleSmartFocusMaster = {
                                preferences.setSmartFocusEnabled(it)
                            },
                            onToggleFocusSlot = { slot ->
                                coroutineScope.launch { repository.toggleFocusSlot(slot) }
                            },
                            onAddFocusSlot = { slot ->
                                coroutineScope.launch { repository.saveFocusSlot(slot) }
                            },
                            onStartFocusSessionNow = { title, durationMins ->
                                coroutineScope.launch {
                                    repository.recordIncident(
                                        matchedWord = "Smart Focus: $title (${durationMins}m)",
                                        sourceApp = "Smart Focus Deep Work",
                                        durationMinutes = durationMins
                                    )
                                }
                                onTriggerLockdown(
                                    "Smart Focus: $title (${durationMins}m)",
                                    durationMins
                                )
                            }
                        )
                    }
                }
            } else {
            AnimatedContent(
                targetState = currentTab,
                transitionSpec = {
                    if (targetState.ordinal > initialState.ordinal) {
                        (slideInHorizontally(animationSpec = tween(240)) { width -> width / 4 } +
                            fadeIn(animationSpec = tween(220)) +
                            scaleIn(initialScale = 0.96f, animationSpec = tween(220)))
                            .togetherWith(
                                slideOutHorizontally(animationSpec = tween(200)) { width -> -width / 5 } +
                                    fadeOut(animationSpec = tween(180))
                            )
                    } else {
                        (slideInHorizontally(animationSpec = tween(240)) { width -> -width / 4 } +
                            fadeIn(animationSpec = tween(220)) +
                            scaleIn(initialScale = 0.96f, animationSpec = tween(220)))
                            .togetherWith(
                                slideOutHorizontally(animationSpec = tween(200)) { width -> width / 5 } +
                                    fadeOut(animationSpec = tween(180))
                            )
                    }
                },
                label = "main_tab_animated_transition"
            ) { selectedTab ->
                when (selectedTab) {
                ScreenTab.DASHBOARD -> {
                    DashboardScreen(
                        isProtectionEnabled = isProtectionEnabled,
                        lockDurationMinutes = lockDurationMinutes,
                        strictModeEnabled = strictModeEnabled,
                        streakDays = streakDays,
                        incidentCount = incidentCount,
                        totalKeywordsCount = keywords.size,
                        incidents = incidents,
                        appLimits = appLimits,
                        sectionRules = sectionRules,
                        focusSlots = focusSlots,
                        isSmartFocusEnabled = isSmartFocusEnabled,
                        isBlackoutPrivacyShieldEnabled = isBlackoutPrivacyShieldEnabled,
                        preferences = preferences,
                        usageRefreshTrigger = usageRefreshTrigger,
                        onToggleProtection = { enable ->
                            // #50 (batch 3): activation is the one place
                            // the blocklist update is demanded — while no
                            // real update has ever landed (list = fallback
                            // seed only), refuse and route to the
                            // update/add UI instead of switching on.
                            // Turning OFF is never gated.
                            if (enable && BlocklistActivationGate.isActivationBlocked(
                                    preferences.getAdultBlocklistLastUpdatedMs()
                                )
                            ) {
                                showBlocklistGateDialog = true
                            } else {
                                preferences.setProtectionEnabled(enable)
                            }
                        },
                        onChangeDuration = { preferences.setLockDurationMinutes(it) },
                        onToggleStrictMode = { preferences.setStrictModeEnabled(it) },
                        onToggleSectionRule = { rule ->
                            coroutineScope.launch { repository.toggleSectionRule(rule) }
                        },
                        onAddSectionRule = { rule ->
                            coroutineScope.launch { repository.saveSectionRule(rule) }
                        },
                        onToggleSmartFocusMaster = { preferences.setSmartFocusEnabled(it) },
                        onToggleFocusSlot = { slot ->
                            coroutineScope.launch { repository.toggleFocusSlot(slot) }
                        },
                        onAddFocusSlot = { slot ->
                            coroutineScope.launch { repository.saveFocusSlot(slot) }
                        },
                        onStartFocusSessionNow = { title, durationMins ->
                            coroutineScope.launch {
                                repository.recordIncident(
                                    matchedWord = "Smart Focus: $title (${durationMins}m)",
                                    sourceApp = "Smart Focus Deep Work",
                                    durationMinutes = durationMins
                                )
                            }
                            onTriggerLockdown("Smart Focus: $title (${durationMins}m)", durationMins)
                        },
                        onLockAppNow = {
                            isPinSessionLocked = true
                        },
                        onToggleBlackoutShield = { enabled ->
                            preferences.setBlackoutPrivacyShieldEnabled(enabled)
                            if (enabled) {
                                preferences.clearTemporaryPersonalScreenshotWindow()
                            }
                            onSyncWindowSecureFlag()
                        },
                        onOpenTestSandbox = {},
                        onOpenPanicMode = { showPanicModeDialog = true },
                        onResetAppFromScratch = {},
                        modifier = Modifier.padding(innerPadding)
                    )
                }

                ScreenTab.STREAK -> {
                    NoBeepStreakScreen(
                        streakStartTimestamp = streakStartTimestamp,
                        longestStreakDays = longestStreakDays,
                        slipsCount = slipsCount,
                        urgesDefeatedCount = urgesDefeatedCount,
                        onResetStreak = { reason ->
                            preferences.resetStreak(reason)
                        },
                        onOpenPanicMode = { showPanicModeDialog = true },
                        modifier = Modifier.padding(innerPadding)
                    )
                }

                ScreenTab.LIMITS -> {
                    AppLimitsAndSectionsScreen(
                        appLimits = appLimits,
                        sectionRules = sectionRules,
                        focusSlots = focusSlots,
                        preferences = preferences,
                        onToggleAppLimit = { limit ->
                            coroutineScope.launch { repository.toggleAppUsageLimit(limit) }
                        },
                        onDeleteAppLimit = { pkg ->
                            com.example.deviceowner.DeviceOwnerManager
                                .setPackageSuspended(context, pkg, false)
                            coroutineScope.launch { repository.deleteAppUsageLimit(pkg) }
                        },
                        onSaveAppLimit = { limit ->
                            // #89 (batch 7): a NEW limit's timer starts
                            // at zero — baseline today's system usage
                            // so earlier use does not inflate it.
                            if (appLimits.none { it.packageName == limit.packageName }) {
                                preferences.resetTodayAppUsage(limit.packageName, limit.appName)
                            }
                            coroutineScope.launch { repository.saveAppUsageLimit(limit) }
                        },
                        onToggleSectionRule = { rule ->
                            coroutineScope.launch { repository.toggleSectionRule(rule) }
                        },
                        onDeleteSectionRule = { id ->
                            coroutineScope.launch { repository.deleteSectionRule(id) }
                        },
                        onAddSectionRule = { rule ->
                            coroutineScope.launch { repository.saveSectionRule(rule) }
                        },
                        onToggleFocusSlot = { slot ->
                            coroutineScope.launch { repository.toggleFocusSlot(slot) }
                        },
                        onDeleteFocusSlot = { id ->
                            coroutineScope.launch { repository.deleteFocusSlot(id) }
                        },
                        onAddFocusSlot = { slot ->
                            coroutineScope.launch { repository.saveFocusSlot(slot) }
                        },
                        onStartFocusSlotNow = { slot ->
                            val durationMins = slot.getDurationMinutes()
                            coroutineScope.launch {
                                repository.recordIncident(
                                    matchedWord = "Smart Focus: ${slot.title} (${slot.formattedTimeRange()})",
                                    sourceApp = "Smart Focus Deep Work",
                                    durationMinutes = durationMins
                                )
                            }
                            onTriggerLockdown(
                                "Smart Focus: ${slot.title} (${slot.formattedTimeRange()})",
                                durationMins
                            )
                        },
                        onTriggerUsageLockdown = { appName, limitMins ->
                            onTriggerLockdown(
                                "Daily Limit Reached: $appName (${limitMins}m/day)",
                                lockDurationMinutes
                            )
                        },
                        modifier = Modifier.padding(innerPadding)
                    )
                }

                ScreenTab.KEYWORDS -> {
                    KeywordManagerScreen(
                        keywords = keywords,
                        onToggleKeyword = { kw ->
                            coroutineScope.launch { repository.toggleKeyword(kw) }
                        },
                        onDeleteKeyword = { id ->
                            coroutineScope.launch { repository.deleteKeyword(id) }
                        },
                        onAddKeyword = { text, isDomain ->
                            coroutineScope.launch { repository.addCustomKeywordsBatch(text, isDomain) }
                        },
                        adultBlockEnabled = isAdultBlockEnabled,
                        onToggleAdultBlock = { enabled ->
                            preferences.setAdultBlockEnabled(enabled)
                        },
                        blocklistDomainCount = blocklistDomainCount,
                        blocklistLastUpdatedMs = blocklistLastUpdatedMs,
                        isBlocklistUpdating = isBlocklistUpdating,
                        onUpdateBlocklistNow = {
                            // #61 (batch 5): UPDATE ALL — the updater
                            // walks the repositories in order; each
                            // repo's spinner starts when its turn comes
                            // and its row turns red if it fails.
                            if (!isBlocklistUpdating) {
                                isBlocklistUpdating = true
                                val orderedSources = preferences.getBlocklistSources()
                                coroutineScope.launch {
                                    try {
                                        if (orderedSources.isNotEmpty()) {
                                            blocklistSourceUpdateStates =
                                                blocklistSourceUpdateStates +
                                                    (BlocklistSources.keyFor(orderedSources.first()) to SourceUpdateUiState.UPDATING)
                                        }
                                        app.adultBlocklistUpdater.updateNow { source, ok ->
                                            val finishedKey = BlocklistSources.keyFor(source)
                                            var next = blocklistSourceUpdateStates +
                                                (finishedKey to if (ok) SourceUpdateUiState.IDLE else SourceUpdateUiState.FAILED)
                                            val finishedIndex = orderedSources.indexOf(source)
                                            val nextSource = orderedSources.getOrNull(finishedIndex + 1)
                                            if (nextSource != null) {
                                                next = next +
                                                    (BlocklistSources.keyFor(nextSource) to SourceUpdateUiState.UPDATING)
                                            }
                                            blocklistSourceUpdateStates = next
                                        }
                                    } finally {
                                        isBlocklistUpdating = false
                                    }
                                }
                            }
                        },
                        sourceUpdateStates = blocklistSourceUpdateStates,
                        onUpdateBlocklistSource = { source ->
                            // #61: one repository's own update button.
                            val key = BlocklistSources.keyFor(source)
                            if (!isBlocklistUpdating &&
                                blocklistSourceUpdateStates[key] != SourceUpdateUiState.UPDATING
                            ) {
                                blocklistSourceUpdateStates =
                                    blocklistSourceUpdateStates + (key to SourceUpdateUiState.UPDATING)
                                coroutineScope.launch {
                                    val ok = app.adultBlocklistUpdater.updateSourceNow(source)
                                    blocklistSourceUpdateStates =
                                        blocklistSourceUpdateStates +
                                            (key to if (ok) SourceUpdateUiState.IDLE else SourceUpdateUiState.FAILED)
                                }
                            }
                        },
                        onSearchBlocklistDomains = { query ->
                            // #61: search across the whole merged list
                            // (the file the matcher reads), capped so
                            // the UI never renders thousands of rows.
                            withContext(Dispatchers.IO) {
                                app.adultBlocklistStore.readDomains()
                                    .filter { it.contains(query, ignoreCase = true) }
                                    .take(100)
                            }
                        },
                        userBlocklistDomains = userBlocklistDomains.toList(),
                        blocklistSources = blocklistSources,
                        onRemoveBlocklistSource = { source ->
                            preferences.setBlocklistSources(
                                preferences.getBlocklistSources() - source
                            )
                            // #61: the removed repository's domains
                            // leave the merged list with it.
                            coroutineScope.launch {
                                app.adultBlocklistUpdater.onSourceRemoved(source)
                            }
                        },
                        onAddBlocklistSource = { source ->
                            val current = preferences.getBlocklistSources()
                            // One entry per list URL: adding the same
                            // repository twice is a no-op, not a duplicate.
                            if (current.none { it.urls.first() == source.urls.first() }) {
                                preferences.setBlocklistSources(current + source)
                            }
                        },
                        onRestoreDefaultBlocklistSources = {
                            preferences.setBlocklistSources(BlocklistSources.SOURCES)
                        },
                        onAddUserBlocklistDomain = { domain ->
                            // A re-added domain must not inherit a stale gate.
                            preferences.clearRuleDisableRequest(
                                com.example.ui.keywords.ruleGateKeyForSite(domain)
                            )
                            val previous = preferences.getUserBlocklistDomains()
                            val updated = previous + domain
                            preferences.setUserBlocklistDomains(updated)
                            app.adultBlocklistStore.rebuildWithUserDomains(updated, previous)
                            preferences.setAdultBlocklistDomainCount(
                                app.adultBlocklistStore.readDomains().size
                            )
                        },
                        onRemoveUserBlocklistDomain = { domain ->
                            // #94 (batch 8): enforced here too — the
                            // site's own 15m wait + 15m window must be
                            // open before removal actually happens.
                            val gateKey = com.example.ui.keywords
                                .ruleGateKeyForSite(domain)
                            val requestAt = preferences
                                .getRuleDisableRequests()[gateKey] ?: 0L
                            if (com.example.util.DelayedDisableGate.ruleState(
                                    requestAt, System.currentTimeMillis()
                                ) !is com.example.util.DelayedDisableGate.State.WindowOpen
                            ) return@KeywordManagerScreen
                            preferences.clearRuleDisableRequest(gateKey)
                            val previous = preferences.getUserBlocklistDomains()
                            val updated = previous - domain
                            preferences.setUserBlocklistDomains(updated)
                            app.adultBlocklistStore.rebuildWithUserDomains(updated, previous)
                            preferences.setAdultBlocklistDomainCount(
                                app.adultBlocklistStore.readDomains().size
                            )
                        },
                        preferences = preferences,
                        modifier = Modifier.padding(innerPadding)
                    )
                }

                ScreenTab.INFO -> {
                    InfoAndUpdateScreen(
                        onExportBackupJson = {
                            repository.exportFullBackupJson()
                        },
                        onImportBackupJson = { rawJson ->
                            repository.importFullBackupJson(rawJson)
                        },
                        preferences = preferences,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
                }
            }
            }

            if (showPanicModeDialog) {
                PanicModeDialog(
                    streakDays = streakDays,
                    urgesDefeatedCount = urgesDefeatedCount,
                    personalPledge = personalPledge,
                    onSavePersonalPledge = { pledge ->
                        preferences.setPersonalPledge(pledge)
                    },
                    onUrgeDefeated = {
                        preferences.incrementUrgesDefeated()
                    },
                    onTriggerEmergencyLockdown = { emergencyMinutes ->
                        showPanicModeDialog = false
                        coroutineScope.launch {
                            repository.recordIncident(
                                matchedWord = "Emergency Panic Shield (${emergencyMinutes}m Voluntary Lock)",
                                sourceApp = "Emergency Panic SOS",
                                durationMinutes = emergencyMinutes
                            )
                        }
                        onTriggerLockdown(
                            "Emergency Panic Shield (${emergencyMinutes}m Voluntary Lock)",
                            emergencyMinutes
                        )
                    },
                    onDismiss = { showPanicModeDialog = false }
                )
            }

            // Shake-to-report box (#22)
            if (showReportBugDialog) {
                ReportBugDialog(
                    onDismiss = { showReportBugDialog = false }
                )
            }
        }

        // PIN Security Gate Overlay (#7: PIN-only, mandatory)
        if (isPinSessionLocked) {
            PinLockOverlay(
                preferences = preferences,
                onUnlocked = { isPinSessionLocked = false }
            )
        }

        // First-launch blocklist gate (#13): drawn last so it covers
        // everything — including the PIN gate — until the first domain
        // list exists. #50 (batch 3): it is a first-launch affair only —
        // once the user leaves it without a list (Skip / starter seed)
        // the persisted dismissal keeps it from ever covering the app
        // again, so nobody can get stuck looping on the download page.
        if (!blocklistGatePassed) {
            BlocklistWaitScreen(
                isFailed = blocklistDownloadFailed,
                onRetry = { startBlocklistDownload() },
                onContinueWithSeed = {
                    coroutineScope.launch {
                        app.adultBlocklistUpdater.writeFallbackSeed()
                        // #50: the starter seed is not a real update, but
                        // the user still walks into the app — and this
                        // screen never covers it again (persisted
                        // dismissal). The missing update is demanded
                        // only at activation (see the gate dialog).
                        preferences.setBlocklistGateDismissed(true)
                        blocklistGatePassed = true
                    }
                },
                onSkip = {
                    // #50: skipping lets the user into the app for good;
                    // the list update is demanded at activation time,
                    // not by trapping them on this page.
                    preferences.setBlocklistGateDismissed(true)
                    blocklistGatePassed = true
                }
            )
        }

        // #50 (batch 3): the activation gate dialog — shown when the
        // master switch is flipped ON while the on-disk list is still
        // only the fallback seed. Its button routes to the Rules tab,
        // where the Adult Block card holds the update button and the
        // repository add/remove UI.
        if (showBlocklistGateDialog) {
            AlertDialog(
                onDismissRequest = { showBlocklistGateDialog = false },
                title = {
                    Text(
                        text = tr("Blocklist update needed", "به‌روزرسانی فهرست لازم است"),
                        color = ObsidianTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = tr(
                            "Update or add a blocklist repository before activating",
                            "قبل از فعال‌سازی، یه مخزن فهرست رو به‌روز یا اضافه کن"
                        ),
                        color = ObsidianTextSecondary
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showBlocklistGateDialog = false
                            currentTab = ScreenTab.KEYWORDS
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CrimsonPrimary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("blocklist_gate_update_button")
                    ) {
                        Text(
                            text = tr("Update / add repository", "به‌روزرسانی / افزودن مخزن"),
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBlocklistGateDialog = false }) {
                        Text(
                            text = tr("Not now", "فعلاً نه"),
                            color = ObsidianTextSecondary
                        )
                    }
                },
                containerColor = ObsidianSurface,
                modifier = Modifier.testTag("blocklist_gate_dialog")
            )
        }

        // Background Privacy Blackout Curtain
        if (isAppInBackgroundCurtain && isBlackoutPrivacyShieldEnabled) {
            BlackoutPrivacyCurtain()
        }
    }
    }
}

@Composable
private fun XBlockerCompactTopBar(
    isDarkTheme: Boolean,
    isPersianLanguage: Boolean,
    onToggleTheme: () -> Unit,
    onToggleLanguage: () -> Unit,
    onOpenDrawer: () -> Unit
) {
    val themeIconRotation by animateFloatAsState(
        targetValue = if (isDarkTheme) 0f else 180f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "theme_icon_rotation"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianSurface.copy(alpha = 0.82f))
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // #69 (batch 6): opens the navigation drawer.
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier.testTag("topbar_drawer_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = tr("More", "بیشتر"),
                        tint = ObsidianTextPrimary
                    )
                }
                Image(
                    painter = painterResource(id = R.drawable.ic_stop_sign_x_blocker_1794123976741),
                    contentDescription = "usafe Minimal Icon",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, EmeraldShield, RoundedCornerShape(10.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = tr("usafe", "usafe"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = ObsidianTextPrimary
                    )
                    Text(
                        text = "v${AppInfo.CURRENT_APP_VERSION} • @mehdisrmd",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        color = ObsidianTextSecondary
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Tiny Button 1: Persian RTL / English LTR Switch
                Surface(
                    onClick = onToggleLanguage,
                    shape = RoundedCornerShape(8.dp),
                    color = ObsidianCard,
                    border = BorderStroke(1.dp, CyanTelemetry.copy(alpha = 0.55f)),
                    modifier = Modifier.testTag("tiny_language_toggle_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = "Switch Language FA/EN",
                            tint = CyanTelemetry,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isPersianLanguage) "FA | فارسی" else "EN | FA",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = ObsidianTextPrimary
                        )
                    }
                }

                // Tiny Button 2: Dark / White Theme Switch (Icon ONLY — no "Dark"/"White" text!)
                Surface(
                    onClick = onToggleTheme,
                    shape = RoundedCornerShape(8.dp),
                    color = ObsidianCard,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.testTag("tiny_theme_toggle_button")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Switch Dark/White Theme",
                            tint = if (isDarkTheme) AmberWarning else CrimsonPrimary,
                            modifier = Modifier
                                .size(15.dp)
                                .rotate(themeIconRotation)
                        )
                    }
                }
            }
        }
    }
}

/**
 * One destination of the minimal floating bottom bar (#23).
 *
 * Unselected items are icon-only; the selected item expands — animated —
 * into a soft accent pill (seasonal shield accent at low alpha, the same
 * indicator color the old Material3 bar used) showing icon + label. The
 * item's touch target stays 48dp tall even though the visible pill is
 * smaller, and the label doubles as the icon's content description so
 * screen readers announce every destination, selected or not.
 */
@Composable
private fun RowScope.XBlockerNavItem(
    tab: ScreenTab,
    currentTab: ScreenTab,
    icon: ImageVector,
    label: String,
    testTag: String,
    onSelect: (ScreenTab) -> Unit
) {
    val selected = currentTab == tab
    val interactionSource = remember { MutableInteractionSource() }
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "nav_icon_scale_$testTag"
    )
    val pillColor by animateColorAsState(
        targetValue = if (selected) {
            EmeraldShield.copy(alpha = 0.22f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(250),
        label = "nav_pill_color_$testTag"
    )
    Box(
        modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { onSelect(tab) }
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
                .clip(RoundedCornerShape(24.dp))
                .background(pillColor)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) EmeraldShield else ObsidianTextSecondary,
                modifier = Modifier
                    .size(22.dp)
                    .scale(iconScale)
            )
            if (selected) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    color = ObsidianTextPrimary
                )
            }
        }
    }
}

/**
 * #69 (batch 6): shell for a navigation-drawer page — a back row with
 * the page title over a vertically scrolling content column. (The
 * Block Log page does not use this shell: BlockLogView carries its
 * own back row.)
 */
@Composable
private fun DrawerSectionPage(
    titleEn: String,
    titleFa: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 20.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("drawer_page_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                )
            }
            Text(
                text = tr(titleEn, titleFa),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            content()
        }
    }
}
