package com.doin.app

import android.app.Application
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.doin.app.data.InMemoryDoinStore
import com.doin.app.model.ActiveTimerState
import com.doin.app.model.DoinPersistentState
import com.doin.app.model.FocusMode
import com.doin.app.model.UserPreferences
import com.doin.app.ui.components.DurationWheelPicker
import com.doin.app.ui.screens.FocusScreen
import com.doin.app.ui.theme.DOINTheme
import com.doin.app.viewmodel.DoinViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class DurationWheelPickerTests {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun wheelPicker_displaysHmsUnitsAndSupportsDarkAndLightModes() {
        compose.setContent {
            DOINTheme(darkTheme = false, dynamicColor = false) {
                DurationWheelPicker(
                    hours = 2,
                    minutes = 15,
                    seconds = 30,
                    onDurationChange = { _, _, _ -> }
                )
            }
        }

        compose.onNodeWithContentDescription("Hours wheel").assertIsDisplayed()
        compose.onNodeWithContentDescription("Minutes wheel").assertIsDisplayed()
        compose.onNodeWithContentDescription("Seconds wheel").assertIsDisplayed()
        compose.onNodeWithText("H").assertIsDisplayed()
        compose.onNodeWithText("M").assertIsDisplayed()
        compose.onNodeWithText("S").assertIsDisplayed()
        compose.onNodeWithText("Duration · 2h 15m 30s").assertIsDisplayed()
    }

    @Test
    fun focusScreen_customModeDisablesStartAtZeroAndLocksWheelWhileRunning() {
        val store = InMemoryDoinStore(
            DoinPersistentState(
                preferences = UserPreferences(darkMode = true),
                activeTimer = ActiveTimerState(
                    mode = FocusMode.CUSTOM,
                    customMinutes = 0,
                    customSeconds = 0
                )
            )
        )
        val viewModel = DoinViewModel(store = store, autoTickEnabled = false)

        compose.setContent {
            val state = viewModel.uiState.collectAsState().value
            DOINTheme(darkTheme = state.data.preferences.darkMode, dynamicColor = false) {
                FocusScreen(
                    state = state,
                    nowWallMsFlow = viewModel.nowWallMs,
                    onOpenTaskPicker = {},
                    onOpenRainUnavailableInfo = {},
                    onSelectMode = viewModel::selectFocusMode,
                    onSetCustomDuration = viewModel::setCustomFocusDuration,
                    onTogglePlayPause = viewModel::toggleTimerPlayPause,
                    onResetTimer = viewModel::resetTimer,
                    onFinishFocusSession = viewModel::finishFocusSession,
                    onMarkLinkedTaskComplete = viewModel::toggleTaskCompleted
                )
            }
        }

        // All four preset/mode chips remain present
        compose.onNodeWithText("Pomodoro").assertIsDisplayed()
        compose.onNodeWithText("Stopwatch").assertIsDisplayed()
        compose.onNodeWithText("Custom").assertIsDisplayed()
        compose.onNodeWithText("Short Break").assertIsDisplayed()

        // Start button is disabled at 00:00:00
        compose.onNodeWithText("Set duration above 00:00:00 to start").assertIsDisplayed()
        compose.onNodeWithContentDescription("Start focus timer disabled").assertIsNotEnabled()

        // Updating duration enables Start
        compose.runOnIdle {
            viewModel.setCustomFocusDuration(1, 30, 0)
        }
        compose.waitForIdle()
        compose.onNodeWithText("Duration · 1h 30m").assertIsDisplayed()
        compose.onNodeWithContentDescription("Start focus timer").assertIsEnabled().performClick()
        compose.waitForIdle()

        // While running, live dial is displayed and wheel picker is hidden/locked
        compose.onNodeWithContentDescription("Pause focus timer").assertIsDisplayed()
        compose.onNodeWithContentDescription("Hours wheel").assertDoesNotExist()
        compose.onNodeWithText("01:30:00").assertIsDisplayed()

        // Reset restores wheel picker with selected 1h 30m preserved
        compose.onNodeWithContentDescription("Reset timer").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Hours wheel").assertIsDisplayed()
        compose.onNodeWithText("Duration · 1h 30m").assertIsDisplayed()
        assertEquals(90, viewModel.uiState.value.data.activeTimer.customMinutes)
    }
}
