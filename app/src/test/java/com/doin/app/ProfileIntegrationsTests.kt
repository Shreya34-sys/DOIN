package com.doin.app

import android.app.Application
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.doin.app.calendar.CalendarControl
import com.doin.app.screentime.ScreenTimeControl
import com.doin.app.ui.screens.ProfileScreen
import com.doin.app.ui.theme.DOINTheme
import com.doin.app.viewmodel.DoinUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w390dp-h850dp-mdpi")
class ProfileIntegrationsTests {
    @get:Rule val compose = createComposeRule()

    @Test fun connectedAccountsHasOnlyCalendarThenScreenTime() {
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        val clicks = mutableListOf<String>()
        val calendar = CalendarControl(true, emptyMap()) { clicks.add("calendar") }
        val time = ScreenTimeControl(false, false, owner.lifecycle, 0) { clicks.add("usage") }
        compose.setContent {
            DOINTheme(darkTheme = true) {
                ProfileScreen(
                    state = DoinUiState(), use24Hour = true, notificationRefresh = 0,
                    onAccountAction = {}, onEditIdentity = {},
                    onEditGoalsSchedule = {}, onTogglePersonalGoal = {}, onOpenManageCategories = {},
                    onOpenRoutineTemplates = {}, onToggleNotifications = {}, onToggleDarkMode = {},
                    calendar = calendar, screenTime = time
                )
            }
        }
        val group = hasTestTag("connected_accounts")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(group)
        val rows = compose.onAllNodes(hasAnyAncestor(group) and hasClickAction())
        rows.assertCountEquals(2)
        compose.onNodeWithText("Gmail", substring = true, ignoreCase = true).assertDoesNotExist()
        rows[0].assertTextEquals("Google Calendar", "Connected").performClick()
        rows[1].assertTextEquals("Screen Time Access", "Off for this profile").performClick()
        compose.runOnIdle { assertEquals(listOf("calendar", "usage"), clicks) }
    }
}
