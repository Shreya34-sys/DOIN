package com.doin.app.screentime

import android.app.AppOpsManager
import android.app.Application
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageStatsManager
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.doin.app.ui.screens.InsightsScreen
import com.doin.app.ui.theme.DOINTheme
import com.doin.app.viewmodel.DoinUiState
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowUsageStatsManager.EventBuilder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w390dp-h884dp-mdpi")
class ScreenTimeInsightsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun connectsThroughUsageSettingsAndHidesReportOnRevocation() {
        val app = RuntimeEnvironment.getApplication()
        val ops = shadowOf(app.getSystemService(AppOpsManager::class.java))
        val refresh = mutableIntStateOf(0)
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        fun access(mode: Int) {
            ops.setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName, mode)
            refresh.intValue++
        }
        // Keep synthetic events within a single local day, even around midnight.
        SystemClock.setCurrentTimeMillis(Calendar.getInstance().apply {
            add(Calendar.DATE, 1)
            set(Calendar.HOUR_OF_DAY, 12)
        }.timeInMillis)
        val now = System.currentTimeMillis()
        val usage = shadowOf(app.getSystemService(UsageStatsManager::class.java))
        for (index in 1..4) {
            val start = now - index * 300_000L
            fun event(time: Long, type: Int) {
                usage.addEvent(EventBuilder.buildEvent().setPackage("example.app$index")
                    .setClass("Main").setEventType(type).setTimeStamp(time).build())
            }
            event(start, Event.ACTIVITY_RESUMED)
            event(start + index * 60_000L, Event.ACTIVITY_PAUSED)
        }
        compose.runOnIdle {
            access(AppOpsManager.MODE_IGNORED)
            owner.lifecycle.currentState = Lifecycle.State.RESUMED
        }
        val state = DoinUiState()
        compose.setContent {
            DOINTheme(darkTheme = true, dynamicColor = false) {
                val control = rememberScreenTimeControl(null, owner.lifecycle, refresh.intValue)
                InsightsScreen(state, 0.dp, {}, {}, screenTime = control)
            }
        }
        compose.onNodeWithText("Screen time today").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Connect").performClick()
        compose.onNodeWithText("Continue to settings").performScrollTo().performClick()
        assertEquals(Settings.ACTION_USAGE_ACCESS_SETTINGS, shadowOf(app).nextStartedActivity.action)
        compose.onNodeWithText("Usage access is off", substring = true).assertExists()
        compose.runOnIdle { access(AppOpsManager.MODE_ALLOWED) }
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("Most used today").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("10m").assertExists()
        compose.onNodeWithText("DOIN focus").assertExists()
        compose.onNodeWithText("View all apps (4)").performScrollTo().performClick()
        compose.onNodeWithText("Apps used today").assertIsDisplayed()
        compose.runOnIdle { access(AppOpsManager.MODE_IGNORED) }
        compose.onNodeWithText("Apps used today").assertDoesNotExist()
        compose.onNodeWithText("Most used today").assertDoesNotExist()
        compose.onNodeWithText("Usage access is off", substring = true).assertExists()
    }
}
