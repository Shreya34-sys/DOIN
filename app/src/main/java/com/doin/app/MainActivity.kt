package com.doin.app

import com.doin.app.auth.AuthViewModel
import com.doin.app.auth.AuthScreen
import com.doin.app.auth.DeletionDialog
import com.doin.app.auth.DeletionStep
import com.doin.app.model.DoinTab
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import android.content.Intent
import androidx.compose.runtime.mutableStateOf
import com.doin.app.focus.FocusAlerts
import com.doin.app.focus.FocusAlarm
import com.doin.app.reminders.TaskReminders
import com.doin.app.model.DoinDate
import com.doin.app.model.PlannerViewMode
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import com.doin.app.screentime.rememberScreenTimeControl
import com.doin.app.calendar.rememberCalendarControl
import com.doin.app.ui.DoinApp
import com.doin.app.ui.theme.DOINTheme

class MainActivity : ComponentActivity() {

    private val auth by viewModels<AuthViewModel>()

    private val openTask = mutableStateOf<String?>(null)
    private fun taskToken(intent: Intent) =
        intent.data?.lastPathSegment?.takeIf { intent.action == TaskReminders.OPEN }

    private val openFocus = mutableStateOf(false)
    private val refresh = androidx.compose.runtime.mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openTask.value = taskToken(intent)
        openFocus.value = intent.action == FocusAlerts.OPEN
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) openTask.value = taskToken(intent)
        openFocus.value = savedInstanceState == null && intent.action == FocusAlerts.OPEN
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            val session by auth.controller.state.collectAsState()
            val workspace by auth.workspace.collectAsState()
            val deletion by auth.deletion.state.collectAsState()
            val active = workspace?.takeIf { !session.showForm && it.uid == session.account?.uid }
            val lastTheme = remember(session.account?.uid) { mutableStateOf(true) }
            key(active?.uid, session.showForm) {
                val model = active?.model
                val state = model?.uiState?.collectAsState()?.value
                val scope = rememberCoroutineScope()
                val darkTheme = state?.data?.preferences?.darkMode ?: if (deletion.locked) lastTheme.value else true
                LaunchedEffect(darkTheme) { lastTheme.value = darkTheme }
                val use24Hour = DateFormat.is24HourFormat(this)
                val plannerTarget = remember { mutableStateOf<String?>(null) }
                LaunchedEffect(active, openTask.value) {
                    val token = openTask.value ?: return@LaunchedEffect
                    if (active == null) return@LaunchedEffect
                    openTask.value = null
                    if (auth.workspace.value !== active || auth.current?.uid != active.uid) return@LaunchedEffect
                    val task = active.reminders.target(token, active.model.uiState.value.data) ?: return@LaunchedEffect
                    active.model.selectDate(DoinDate.fromIsoString(task.dateIso) ?: return@LaunchedEffect)
                    active.model.selectPlannerMode(PlannerViewMode.DAY)
                    active.model.selectTab(DoinTab.PLANNER)
                    plannerTarget.value = task.id
                }
                LaunchedEffect(model, openFocus.value) {
                    if (model != null && openFocus.value) {
                        openFocus.value = false
                        model.selectTab(DoinTab.FOCUS)
                    }
                }

                LaunchedEffect(darkTheme) {
                    if (darkTheme) {
                        enableEdgeToEdge(
                            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        )
                    } else {
                        enableEdgeToEdge(
                            statusBarStyle = SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT
                            ),
                            navigationBarStyle = SystemBarStyle.light(
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT
                            )
                        )
                    }
                }

                DOINTheme(darkTheme = darkTheme, dynamicColor = false) {
                    if (session.showForm) {
                        AuthScreen(session, auth.controller) {
                            scope.launch { auth.pickGoogle(this@MainActivity) }
                        }
                        return@DOINTheme
                    }
                    val user = session.account
                    if (user != null && deletion.uid == user.uid) {
                        if (deletion.step != DeletionStep.Idle) {
                            DeletionDialog(user, deletion, auth.deletion::cancel, auth::confirmDeletion,
                                verify = { provider, password ->
                                    auth.verifyDeletion(this@MainActivity, provider, password)
                                },
                                retryCleanup = { auth.deletion.retryLocalCleanup(user.uid) },
                                reconnect = auth::resumeMonitoring,
                                close = { finish() })
                            if (deletion.locked) return@DOINTheme
                        }
                    }
                    val viewModel = model ?: return@DOINTheme
                    if (state == null) return@DOINTheme
                    // Overlay the account only for display. Never persist it to the device workspace.
                    val displayState = session.account?.let { user ->
                        val profile = state.data.profile.copy(
                            displayName = user.name?.takeIf { it.isNotBlank() }
                                ?: user.email?.substringBefore('@').orEmpty().ifBlank { "DOIN user" },
                            subtitle = user.email.orEmpty(),
                            isSignedIn = true
                        )
                        state.copy(data = state.data.copy(profile = profile))
                    } ?: state.copy(data = state.data.copy(profile = state.data.profile.copy(isSignedIn = false)))
                    val reminderOptIn = remember(active) { mutableStateOf(active.reminders.enabled) }
                    val screenTime = when (state.selectedTab) {
                        DoinTab.PROFILE, DoinTab.INSIGHTS ->
                            rememberScreenTimeControl(active.uid, lifecycle, refresh.intValue)
                        else -> null
                    }
                    val calendar = when (state.selectedTab) {
                        DoinTab.PROFILE, DoinTab.PLANNER ->
                            rememberCalendarControl(active.uid, state, lifecycle, refresh.intValue)
                        else -> null
                    }
                    DoinApp(
                        onDeleteAccount = { active.uid?.let(auth.deletion::open) },
                        calendar = calendar,
                        screenTime = screenTime,
                        plannerTarget = plannerTarget.value,
                        onTargetShown = { plannerTarget.value = null },
                        taskReminders = reminderOptIn.value,
                        onTaskReminders = {
                            active.reminders.setEnabled(it, viewModel.uiState.value.data)
                            reminderOptIn.value = active.reminders.enabled
                        },
                        state = displayState,
                        sync = viewModel.sync.collectAsState().value,
                        deviceSummary = viewModel::deviceSummary,
                        configureSync = viewModel::configureSync,
                        onAccountAction = {
                            viewModel.selectTab(DoinTab.HOME)
                            auth.controller.profileAction()
                        },
                        nowWallMsFlow = viewModel.nowWallMs,
                        use24Hour = use24Hour,
                        notificationRefresh = refresh.intValue,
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

    override fun onResume() {
        super.onResume()
        auth.resumeMonitoring()
        refresh.intValue++
        auth.workspace.value?.let {
            it.model.refreshClock()
            it.reminders.reconcile(it.model.uiState.value.data)
            val timer = it.model.uiState.value.data.activeTimer
            if (timer.status == com.doin.app.model.FocusTimerStatus.RUNNING)
                FocusAlarm(applicationContext, it.uid).schedule(timer)
        }
    }
}
