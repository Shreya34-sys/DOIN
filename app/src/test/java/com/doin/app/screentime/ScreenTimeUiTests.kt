package com.doin.app.screentime

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.doin.app.model.FocusMode
import com.doin.app.model.FocusSessionRecord
import com.doin.app.ui.screens.ScreenTimeCard
import com.doin.app.ui.theme.DOINTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ScreenTimeUiTests {
    @get:Rule val compose = createComposeRule()

    private val owner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }

    @Test fun androidAccessAloneDoesNotConnectAProfile() {
        var clicked = false
        val control = ScreenTimeControl(false, true, owner.lifecycle, 0) { clicked = true }
        compose.setContent { DOINTheme(darkTheme = true) { ScreenTimeCard(control, emptyList()) } }
        compose.onNodeWithText("Connect").performClick()
        compose.runOnIdle { check(clicked) }
        compose.onNodeWithText("Most used today").assertDoesNotExist()
    }

    @Test fun deniedAccessDoesNotDisplayUsage() {
        val control = ScreenTimeControl(true, false, owner.lifecycle, 0) {}
        compose.setContent { DOINTheme(darkTheme = false) { ScreenTimeCard(control, emptyList()) } }
        compose.onNodeWithText("Usage access is off", substring = true).assertIsDisplayed()
        compose.onNodeWithText("DOIN focus").assertDoesNotExist()
    }

    @Test fun changingProfilesAndTurningOffDoesNotLeakConsent() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("screen_time", 0)
        prefs.edit().clear().putBoolean("enabled/uid:first", true).commit()
        val uid = mutableStateOf<String?>("first")
        compose.setContent {
            DOINTheme(darkTheme = true) {
                val control = rememberScreenTimeControl(uid.value, owner.lifecycle, 0)
                TextButton(onClick = control.manage) { Text(if (control.enabled) "Enabled" else "Disabled") }
            }
        }
        compose.onNodeWithText("Enabled").assertIsDisplayed()
        compose.runOnIdle { uid.value = null }
        compose.onNodeWithText("Disabled").assertIsDisplayed()
        compose.runOnIdle { uid.value = "second" }
        compose.onNodeWithText("Disabled").assertIsDisplayed()
        compose.runOnIdle { uid.value = "first" }
        compose.onNodeWithText("Enabled").performClick()
        compose.onNodeWithText("Turn off for this profile").performScrollTo().performClick()
        compose.onNodeWithText("Disabled").assertIsDisplayed()
        compose.runOnIdle { check(!prefs.getBoolean("enabled/uid:first", true)) }
    }

    @Test fun sameDayFocusExcludesBreaksAndOtherDays() {
        val date = "2026-12-19"
        val session = FocusSessionRecord("a", null, "work", date, 0, 90_000L, 90_000L, FocusMode.POMODORO)
        val usage = DayUsage(date, listOf(AppTime("Study", 60_000L), AppTime("Notes", 15_000L)))
        assertEquals(75_000L, usage.total)
        assertEquals(90_000L, usage.focusMillis(listOf(
            session, session.copy(id = "b", mode = FocusMode.SHORT_BREAK),
            session.copy(id = "c", dateIso = "2026-12-18")
        )))
    }
}
