package com.chrittershomelab.aquarium

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.chrittershomelab.aquarium.reminders.ReminderNotificationHelper
import com.chrittershomelab.aquarium.ui.navigation.AquaTrackRoot
import com.chrittershomelab.aquarium.ui.theme.AquaTrackTheme
import com.chrittershomelab.aquarium.updater.AppUpdateNotificationHelper

class MainActivity : ComponentActivity() {

    private var deepLinkTab by mutableStateOf<String?>(null)
    private var deepLinkTankId by mutableStateOf<Long?>(null)
    private var deepLinkReminderId by mutableStateOf<Long?>(null)
    private var deepLinkStepIndex by mutableStateOf<Int?>(null)
    private var deepLinkOpenGuided by mutableStateOf(false)
    private var openUpdateSettings by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        window.isNavigationBarContrastEnforced = false
        extractLaunchExtras(intent)

        val container = (application as AquaTrackApp).container
        setContent {
            AquaTrackTheme {
                AquaTrackRoot(
                    container = container,
                    initialTabKey = deepLinkTab,
                    initialTankId = deepLinkTankId,
                    initialReminderId = deepLinkReminderId,
                    initialStepIndex = deepLinkStepIndex,
                    openGuidedOnLaunch = deepLinkOpenGuided,
                    onConsumeOpenGuided = {
                        deepLinkOpenGuided = false
                        deepLinkReminderId = null
                        deepLinkStepIndex = null
                    },
                    openUpdateSettingsOnLaunch = openUpdateSettings,
                    onConsumeOpenUpdateSettings = { openUpdateSettings = false }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val manager = (application as? AquaTrackApp)?.container?.appUpdateManager ?: return
        if (manager.preferences.isAutoCheckEnabled()) {
            manager.startCheckForUpdates(userInitiated = false)
        }
    }

    override fun onResume() {
        super.onResume()
        (application as? AquaTrackApp)?.container?.appUpdateManager?.resumePendingInstallIfAllowed()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractLaunchExtras(intent)
    }

    private fun extractLaunchExtras(intent: Intent?) {
        val tab = intent?.getStringExtra(ReminderNotificationHelper.EXTRA_START_TAB)
        val tankId = intent?.getLongExtra(ReminderNotificationHelper.EXTRA_TANK_ID, -1L)
            ?.takeIf { it > 0L }
        val openGuided = intent?.getBooleanExtra(ReminderNotificationHelper.EXTRA_OPEN_GUIDED, false) == true
        val reminderId = intent?.getLongExtra(ReminderNotificationHelper.EXTRA_REMINDER_ID, -1L)
            ?.takeIf { it >= 0L }
        val stepIndex = intent?.takeIf { it.hasExtra(ReminderNotificationHelper.EXTRA_STEP_INDEX) }
            ?.getIntExtra(ReminderNotificationHelper.EXTRA_STEP_INDEX, 0)
            ?.coerceIn(0, 3)
        val openUpdates = intent?.getBooleanExtra(AppUpdateNotificationHelper.EXTRA_OPEN_UPDATE_SETTINGS, false) == true
        if (tab != null) deepLinkTab = tab
        if (tankId != null) deepLinkTankId = tankId
        if (openGuided) {
            deepLinkTab = ReminderNotificationHelper.TAB_REMINDERS
            deepLinkOpenGuided = true
            deepLinkReminderId = reminderId ?: 0L
            deepLinkStepIndex = stepIndex ?: 0
        }
        if (openUpdates) openUpdateSettings = true
    }
}
