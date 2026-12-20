package com.doin.app

import android.app.Application
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.doin.app.data.InMemoryDoinStore
import com.doin.app.model.DoinTab
import com.doin.app.model.NotificationItem
import com.doin.app.ui.DoinApp
import com.doin.app.ui.theme.DOINTheme
import com.doin.app.viewmodel.DoinViewModel
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h640dp-mdpi")
class NavigationLayoutTests {
    @get:Rule val compose = createComposeRule()
    private lateinit var view: View
    private val verticalList = hasScrollToIndexAction() and
        SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    private val tab = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected) and hasClickAction()

    private fun showApp(fontScale: Float, alerts: Int = 0, signedIn: Boolean = false, dark: Boolean = true) {
        val viewModel = DoinViewModel(InMemoryDoinStore(), autoTickEnabled = false)
        val messages = List(alerts) { NotificationItem("$it", "Notice $it", "Details $it") }
        compose.setContent {
            view = LocalView.current
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                DOINTheme(darkTheme = dark, dynamicColor = false) {
                    val current = viewModel.uiState.collectAsState().value
                    DoinApp(
                        state = current.copy(
                            data = current.data.copy(profile = current.data.profile.copy(isSignedIn = signedIn)),
                            notifications = messages, unreadNotificationCount = alerts
                        ),
                        nowWallMsFlow = viewModel.nowWallMs,
                        use24Hour = true,
                        notificationRefresh = 0,
                        onSelectTab = viewModel::selectTab,
                        onSelectDate = viewModel::selectDate,
                        onSelectPlannerMode = viewModel::selectPlannerMode,
                        onSelectInsightsPeriod = viewModel::selectInsightsPeriod,
                        onAddTask = viewModel::addTask,
                        onUpdateTask = viewModel::updateTask,
                        onDeleteTask = viewModel::deleteTask,
                        onToggleTaskCompleted = viewModel::toggleTaskCompleted,
                        onRescheduleTaskByMinutes = viewModel::rescheduleTaskByMinutes,
                        onCopyDayTasks = viewModel::copyDayTasks,
                        onApplyTemplate = viewModel::applyRoutineTemplate,
                        onSaveDayAsTemplate = viewModel::saveDayAsTemplate,
                        onDeleteTemplate = viewModel::deleteTemplate,
                        onStartTaskFocus = viewModel::startTaskFocus,
                        onSelectFocusTask = viewModel::selectFocusTask,
                        onSelectFocusMode = viewModel::selectFocusMode,
                        onAdjustCustomMinutes = viewModel::setCustomFocusMinutes,
                        onTogglePlayPause = viewModel::toggleTimerPlayPause,
                        onResetTimer = viewModel::resetTimer,
                        onFinishFocusSession = viewModel::finishFocusSession,
                        onCompleteActiveTaskAndSession = viewModel::completeActiveTaskAndSession,
                        onConfirmPendingSessionReplacement = viewModel::confirmPendingSessionReplacement,
                        onDismissPendingSessionReplacement = viewModel::dismissPendingSessionReplacement,
                        onMarkAllNotificationsRead = viewModel::markAllNotificationsRead,
                        onUpdateProfileIdentity = viewModel::updateProfileIdentity,
                        onUpdateScheduleAndGoal = viewModel::updateScheduleAndGoal,
                        onTogglePersonalGoal = viewModel::togglePersonalGoal,
                        onAddCategory = viewModel::addCategory,
                        onDeleteCategory = viewModel::deleteCategory,
                        onSetNotificationsEnabled = viewModel::setNotificationsEnabled,
                        onSetDarkModeEnabled = viewModel::setDarkModeEnabled,
                        onClearBannerMessage = viewModel::clearBannerMessage
                    )
                }
            }
        }
    }

    private fun navigationInset(bottom: Int, right: Int = 0) {
        compose.runOnIdle {
            ViewCompat.dispatchApplyWindowInsets(view, WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, right, bottom))
                .setVisible(WindowInsetsCompat.Type.navigationBars(), true)
                .build())
        }
        compose.waitForIdle()
    }

    @Test fun gestureNavigation() {
        showApp(1f)
        checkAllTabs(24)
    }

    @Test @Config(qualifiers = "w320dp-h568dp-mdpi")
    fun threeButtonsOnCompactScreenWithLargeText() {
        showApp(1.5f)
        checkAllTabs(48)
    }

    private fun checkAllTabs(bottom: Int) {
        navigationInset(bottom)
        val lastContent = mapOf(
            DoinTab.HOME to "Tap the + button",
            DoinTab.PLANNER to "Apply a reusable routine",
            DoinTab.FOCUS to " goal",
            DoinTab.INSIGHTS to "Last 30 days",
            DoinTab.PROFILE to "Offline tasks stay"
        )
        for ((screen, label) in lastContent) {
            val button = compose.onNode(tab and hasText(screen.label))
            button.performClick()
            compose.waitForIdle()
            val nav = button.fetchSemanticsNode().boundsInRoot
            val viewport = compose.onNode(verticalList)
            val bounds = viewport.fetchSemanticsNode().boundsInRoot
            assertTrue("$screen overlaps navigation", bounds.bottom < nav.top)
            assertTrue("$screen ignores system bar", nav.bottom <= view.height - bottom - 16)
            viewport.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10000f) }
            compose.waitForIdle()
            val last = compose.onNodeWithText(label, substring = true).assertIsDisplayed()
            val rect = last.getUnclippedBoundsInRoot()
            assertTrue("$screen last item clipped", rect.bottom.value <= bounds.bottom && rect.top.value >= bounds.top)
            if (screen == DoinTab.HOME) {
                val add = compose.onNodeWithContentDescription("Add task").fetchSemanticsNode()
                assertTrue(rect.bottom.value < add.boundsInRoot.top)
            }
        }
    }

    @Test fun changingToSideNavigationMovesTheContentAndPill() {
        showApp(1f)
        navigationInset(48)
        val list = compose.onNode(verticalList)
        val before = list.fetchSemanticsNode().boundsInRoot
        navigationInset(0, right = 48)
        val after = list.fetchSemanticsNode().boundsInRoot
        assertTrue(after.bottom >= before.bottom + 47)
        assertTrue(after.right <= view.width - 48)
        val profile = compose.onNode(tab and hasText("Profile")).fetchSemanticsNode()
        assertTrue(profile.boundsInRoot.right <= view.width - 48)
    }

    @Test fun lastNotificationCanBeScrolledIntoView() {
        showApp(1.5f, alerts = 20)
        compose.onNodeWithContentDescription("Notifications, 20 unread").performClick()
        compose.onNodeWithText("Details 19").performScrollTo().assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w320dp-h568dp-mdpi")
    fun signedInLightLargeText() = checkDeleteRow(true, false)

    @Test fun signedInDark() = checkDeleteRow(true, true)

    @Test fun guestHasNoDeleteAction() = checkDeleteRow(false, true)

    private fun checkDeleteRow(signedIn: Boolean, dark: Boolean) {
        showApp(1.5f, signedIn = signedIn, dark = dark)
        navigationInset(48)
        val profile = compose.onNode(tab and hasText("Profile"))
        profile.performClick()
        compose.onNode(verticalList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10000f) }
        val delete = compose.onNodeWithText("Delete Account")
        if (!signedIn) {
            compose.onNodeWithText("Sign in").assertIsDisplayed()
            delete.assertDoesNotExist()
            return
        }
        val signOut = compose.onNodeWithText("Sign out").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val row = delete.assertIsDisplayed().assertHasClickAction().fetchSemanticsNode().boundsInRoot
        assertTrue(row.top > signOut.bottom)
        assertTrue(row.bottom < profile.fetchSemanticsNode().boundsInRoot.top)
    }
}
