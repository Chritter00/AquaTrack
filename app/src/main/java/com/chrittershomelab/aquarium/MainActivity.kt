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

class MainActivity : ComponentActivity() {

    private var deepLinkTab by mutableStateOf<String?>(null)
    private var deepLinkTankId by mutableStateOf<Long?>(null)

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
                    initialTankId = deepLinkTankId
                )
            }
        }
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
        if (tab != null) deepLinkTab = tab
        if (tankId != null) deepLinkTankId = tankId
    }
}
