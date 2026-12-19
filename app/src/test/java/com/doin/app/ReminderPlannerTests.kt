package com.doin.app

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.doin.app.model.*
import com.doin.app.ui.screens.PlannerScreen
import com.doin.app.ui.theme.DOINTheme
import com.doin.app.viewmodel.DoinUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h640dp-mdpi")
class ReminderPlannerTests {
    @get:Rule val compose = createComposeRule()

    @Test fun scrollsToInitialAndSubsequentReminder() {
        val day = DoinDate.today().plusDays(1)
        val tasks = List(20) {
            TaskBlock("t$it", "Block $it", day.toIsoString(), it * 60, it * 60 + 30, "study")
        }
        val state = DoinUiState(selectedTab = DoinTab.PLANNER, selectedDate = day,
            data = DoinPersistentState(tasks = tasks))
        val target = mutableStateOf<String?>("t19")
        compose.setContent {
            DOINTheme(darkTheme = true, dynamicColor = false) {
                PlannerScreen(state, true, 0.dp, {}, {}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {},
                    targetTask = target.value, onTargetShown = { target.value = null })
            }
        }
        compose.onNodeWithText("Block 19").assertIsDisplayed()
        compose.runOnIdle { target.value = "t1" }
        compose.onNodeWithText("Block 1").assertIsDisplayed()
    }
}
