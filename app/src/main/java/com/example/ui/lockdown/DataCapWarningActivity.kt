package com.example.ui.lockdown

import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.SignalWifiOff
import androidx.compose.material.icons.filled.SwipeDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ShieldApplication
import com.example.service.OverlayDisplayGate
import com.example.ui.i18n.AppStrings.tr
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianTextPrimary
import com.example.ui.theme.ObsidianTextSecondary
import com.example.ui.theme.SeasonalTheme
import com.example.util.DataCapEnforcer
import com.example.util.TransportStateReader

/**
 * #46 (batch 3): the daily data-cap warning page.
 *
 * This is NOT a lockdown: it has no timer and no lock state. Its state
 * is the data-cap warning set in preferences — the transports whose
 * daily cap was reached and that are still on. The page persists while
 * any of them is on (the accessibility service relaunches it, and this
 * activity pulls itself back), and it finishes itself the moment the
 * set empties, which happens as the service observes each transport
 * switch off — by the app's own background attempts or by the user.
 *
 * The one deliberate exit is the trip to the system Settings: the
 * buttons below open the transport's Settings screen (recording a
 * short trip window in preferences) so the user can win the race by
 * hand without the page fighting them.
 */
class DataCapWarningActivity : ComponentActivity() {

    private var warningTransportsState by mutableStateOf<Set<DataCapEnforcer.Transport>>(emptySet())
    private var transportStatesState by mutableStateOf<Map<DataCapEnforcer.Transport, Boolean?>>(emptyMap())

    // Polls once a second while resumed: yields to a call / the lock
    // screen like the block screen does, refreshes the rows' on/off
    // states, and finishes when the warning set has emptied.
    private val pollHandler = Handler(Looper.getMainLooper())
    private val pollRunnable = object : Runnable {
        override fun run() {
            if (shouldYieldToSystemSurface()) {
                finish()
                return
            }
            refreshState()
            if (warningTransportsState.isEmpty()) {
                finish()
                return
            }
            pollHandler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    private fun shouldYieldToSystemSurface(): Boolean {
        val keyguardLocked = try {
            (getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isKeyguardLocked == true
        } catch (_: Exception) {
            false
        }
        val audioMode = try {
            (getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.mode
                ?: AudioManager.MODE_NORMAL
        } catch (_: Exception) {
            AudioManager.MODE_NORMAL
        }
        return OverlayDisplayGate.decide(
            keyguardLocked = keyguardLocked,
            callActive = OverlayDisplayGate.isCallAudioMode(audioMode)
        ) != OverlayDisplayGate.Decision.SHOW
    }

    private fun refreshState() {
        val prefs = ShieldApplication.instance.preferences
        val transports = prefs.getDataCapWarningTransports().mapNotNull { name ->
            try {
                DataCapEnforcer.Transport.valueOf(name)
            } catch (e: IllegalArgumentException) {
                null
            }
        }.toSet()
        warningTransportsState = transports
        transportStatesState = transports.associateWith { transport ->
            TransportStateReader.isOn(this, transport)
        }
    }

    private fun hasActiveSettingsTrip(): Boolean {
        val prefs = ShieldApplication.instance.preferences
        return prefs.getDataCapSettingsTripUntil() > System.currentTimeMillis()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockscreenFlags()
        refreshState()

        val prefs = ShieldApplication.instance.preferences
        setContent {
            val isDarkTheme = prefs.isDarkTheme.collectAsStateWithLifecycle().value
            val isPersian = prefs.isPersianLanguage.collectAsStateWithLifecycle().value
            val seasonalThemeName = prefs.seasonalThemeName.collectAsStateWithLifecycle().value

            MyApplicationTheme(
                darkTheme = isDarkTheme,
                isPersianRtl = isPersian,
                seasonalTheme = SeasonalTheme.fromName(seasonalThemeName)
            ) {
                DataCapWarningScreen(
                    transports = warningTransportsState,
                    states = transportStatesState
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshState()
        if (warningTransportsState.isEmpty()) {
            finish()
            return
        }
        pollHandler.removeCallbacks(pollRunnable)
        pollHandler.postDelayed(pollRunnable, POLL_INTERVAL_MS)
    }

    override fun onPause() {
        pollHandler.removeCallbacks(pollRunnable)
        super.onPause()
        // Pull back when the user tries to leave mid-warning — except
        // on a deliberate Settings trip, which is the page's own exit.
        // (As in LockdownActivity, this is best-effort: the real
        // enforcement is the accessibility service's relaunch.)
        if (warningTransportsState.isNotEmpty() && !hasActiveSettingsTrip()) {
            try {
                val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                am?.moveTaskToFront(taskId, ActivityManager.MOVE_TASK_WITH_HOME)
            } catch (e: Exception) {
                Log.w(TAG, "moveTaskToFront failed", e)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (warningTransportsState.isNotEmpty() && !hasActiveSettingsTrip()) {
            val relaunch = Intent(this, DataCapWarningActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
            }
            try {
                startActivity(relaunch)
            } catch (e: Exception) {
                Log.w(TAG, "relaunch failed", e)
            }
        }
    }

    private fun configureLockscreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            // Like the block screen (#18): never draw over the lock
            // screen; the service relaunches after unlock.
            setShowWhenLocked(false)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    companion object {
        private const val TAG = "DataCapWarning"
        private const val POLL_INTERVAL_MS = 1000L
        private const val SETTINGS_TRIP_WINDOW_MS = 90_000L
    }
}

@Composable
private fun DataCapWarningScreen(
    transports: Set<DataCapEnforcer.Transport>,
    states: Map<DataCapEnforcer.Transport, Boolean?>
) {
    // The warning does not dismiss while a warned transport is on.
    BackHandler { }

    val ordered = listOf(DataCapEnforcer.Transport.MOBILE, DataCapEnforcer.Transport.WIFI)
        .filter { it in transports }

    // #83 (batch 7): polished redesign — gradient backdrop, glass
    // card, per-transport status pills. #82: no "Open settings"
    // button; the user toggles the transport from the notification
    // shade quick-settings only.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(CrimsonPrimary.copy(alpha = 0.28f), ObsidianBg, ObsidianBg)
                )
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = ObsidianCard),
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, CrimsonPrimary.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(CrimsonPrimary.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.DataUsage,
                        contentDescription = null,
                        tint = CrimsonPrimary,
                        modifier = Modifier.size(36.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = tr("Daily Data Limit Reached", "سقف داده روزانه پر شد"),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = ObsidianTextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = tr(
                        "Today's data budget is used up. Turn the connection off to continue — it resets tomorrow.",
                        "سهمیه‌ی داده‌ی امروز تموم شد. برای ادامه اتصال رو خاموش کن؛ فردا از نو شروع می‌شه."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ObsidianTextSecondary
                )
                Spacer(modifier = Modifier.height(20.dp))
                for (transport in ordered) {
                    val isOn = states[transport]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.SignalWifiOff,
                            contentDescription = null,
                            tint = if (isOn == false) ObsidianTextSecondary else CrimsonPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = when (transport) {
                                DataCapEnforcer.Transport.MOBILE -> tr("Mobile data", "داده همراه")
                                DataCapEnforcer.Transport.WIFI -> tr("Wi-Fi", "وای‌فای")
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = ObsidianTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isOn == false) ObsidianBorder.copy(alpha = 0.4f)
                            else CrimsonPrimary.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = if (isOn == false) tr("Off", "خاموش") else tr("On", "روشن"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isOn == false) ObsidianTextSecondary else CrimsonPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = CrimsonPrimary.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwipeDown,
                            contentDescription = null,
                            tint = CrimsonPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = tr(
                                "Swipe down from the top and turn it off from the notification panel.",
                                "از بالای صفحه بکش پایین و از قسمت نوتیفیکیشن خاموشش کن."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = ObsidianTextPrimary
                        )
                    }
                }
            }
        }
    }
}
