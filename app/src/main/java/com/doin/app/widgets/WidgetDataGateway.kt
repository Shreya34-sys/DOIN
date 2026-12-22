package com.doin.app.widgets

import android.content.Context
import android.text.format.DateFormat
import androidx.glance.appwidget.updateAll
import com.doin.app.data.AccountStore
import com.doin.app.data.DoinStore
import com.doin.app.data.SharedPreferencesDoinStore
import com.doin.app.domain.DailyProgressSummary
import com.doin.app.domain.DoinCalculators
import com.doin.app.domain.RecurrenceEngine
import com.doin.app.domain.TimerEngine
import com.doin.app.focus.FocusAlarm
import com.doin.app.model.DoinDate
import com.doin.app.model.DoinPersistentState
import com.doin.app.model.FocusMode
import com.doin.app.model.FocusTimerStatus
import com.doin.app.model.TaskBlock
import com.doin.app.model.TaskCategory
import com.doin.app.reminders.TaskReminders
import com.doin.app.viewmodel.DoinClock
import com.doin.app.viewmodel.DoinViewModel
import com.doin.app.viewmodel.SystemDoinClock
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

/**
 * Holds a weak reference to the active foreground [DoinViewModel] owned by [AuthViewModel]
 * so home screen widgets mutate and observe the exact same live workspace instance when present.
 */
internal object WidgetSessionBridge {
    private var liveUid: String? = null
    private var hasLiveWorkspace: Boolean = false
    private var liveModel: WeakReference<DoinViewModel> = WeakReference(null)
    private var liveReminders: WeakReference<TaskReminders> = WeakReference(null)

    fun attach(uid: String?, model: DoinViewModel, reminders: TaskReminders) {
        liveUid = uid
        hasLiveWorkspace = true
        liveModel = WeakReference(model)
        liveReminders = WeakReference(reminders)
    }

    fun detach() {
        liveUid = null
        hasLiveWorkspace = false
        liveModel = WeakReference(null)
        liveReminders = WeakReference(null)
    }

    fun activeModelFor(uid: String?): DoinViewModel? {
        if (!hasLiveWorkspace || liveUid != uid) return null
        return liveModel.get()
    }

    fun activeRemindersFor(uid: String?): TaskReminders? {
        if (!hasLiveWorkspace || liveUid != uid) return null
        return liveReminders.get()
    }
}

sealed interface WidgetSnapshot {
    data object SignedOut : WidgetSnapshot

    data class Ready(
        val uid: String?,
        val data: DoinPersistentState,
        val today: DoinDate,
        val nowWallMs: Long,
        val nowMinuteOfDay: Int,
        val use24Hour: Boolean
    ) : WidgetSnapshot {
        val todayIso: String get() = today.toIsoString()

        val categoriesById: Map<String, TaskCategory>
            get() = data.categories.associateBy { it.id }

        val todaysTasks: List<TaskBlock>
            get() = RecurrenceEngine.expandForDate(data.tasks, today)
                .sortedWith(compareBy<TaskBlock> { it.startMinute }.thenBy { it.endMinute })

        val dailyProgress: DailyProgressSummary
            get() = DoinCalculators.computeDailyProgress(
                date = today,
                today = today,
                blocksForDate = todaysTasks,
                sessionsForDate = data.sessions.filter { it.dateIso == todayIso }
            )

        val upcomingTask: Pair<TaskBlock, Boolean>?
            get() {
                val todayIncomplete = todaysTasks.filter { !it.isCompleted }
                val nextToday = todayIncomplete.firstOrNull { it.endMinute > nowMinuteOfDay }
                    ?: todayIncomplete.firstOrNull()
                if (nextToday != null) return nextToday to true

                val futureTask = RecurrenceEngine.expandForRange(data.tasks, today.plusDays(1), today.plusDays(30))
                    .filter { !it.isCompleted }
                    .sortedWith(compareBy<TaskBlock> { it.dateIso }.thenBy { it.startMinute }.thenBy { it.endMinute })
                    .firstOrNull()
                return futureTask?.let { it to false }
            }
    }
}

internal object DoinWidgets {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()
    internal var disableUpdateForTests: Boolean = false

    suspend fun updateAll(context: Context) {
        val app = context.applicationContext
        _revision.value += 1L
        if (disableUpdateForTests) return
        runCatching { TodaysTasksWidget().updateAll(app) }
        runCatching { DailyProgressWidget().updateAll(app) }
        runCatching { FocusTimerWidget().updateAll(app) }
        runCatching { UpcomingTaskWidget().updateAll(app) }
    }

    fun requestUpdateAll(context: Context) {
        val app = context.applicationContext
        scope.launch {
            updateAll(app)
        }
    }
}

internal object WidgetDataGateway {

    private const val AUTH_ROUTE_PREFS = "doin_auth_route"
    private const val KEY_OFFLINE = "offline"

    private fun resolveSession(context: Context): Pair<String?, Boolean> {
        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
        val offline = context.getSharedPreferences(AUTH_ROUTE_PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_OFFLINE, false)
        return uid to offline
    }

    suspend fun loadSnapshot(
        context: Context,
        clock: DoinClock = SystemDoinClock
    ): WidgetSnapshot = withContext(Dispatchers.Main.immediate) {
        val app = context.applicationContext
        val (uid, offline) = resolveSession(app)
        if (uid == null && !offline) {
            return@withContext WidgetSnapshot.SignedOut
        }

        val use24Hour = runCatching { DateFormat.is24HourFormat(app) }.getOrDefault(false)
        val liveVm = WidgetSessionBridge.activeModelFor(uid)
        val data = if (liveVm != null) {
            liveVm.refreshClock()
            liveVm.uiState.value.data
        } else {
            loadColdStateAndReconcile(app, uid, clock)
        }

        WidgetSnapshot.Ready(
            uid = uid,
            data = data,
            today = clock.today(),
            nowWallMs = clock.nowWallMs(),
            nowMinuteOfDay = clock.currentMinuteOfDay(),
            use24Hour = use24Hour
        )
    }

    private fun loadColdStateAndReconcile(
        app: Context,
        uid: String?,
        clock: DoinClock
    ): DoinPersistentState {
        val store: DoinStore = if (uid == null) {
            SharedPreferencesDoinStore(app)
        } else {
            AccountStore(app, uid) { _, _ -> null }.also { it.attach {} }
        }
        return try {
            val loaded = store.load()
            if (TimerEngine.shouldAutoFinish(loaded.activeTimer, clock.nowWallMs())) {
                val alarm = FocusAlarm(app, uid)
                val vm = DoinViewModel(store = store, clock = clock, autoTickEnabled = false, alarm = alarm)
                vm.refreshClock()
                vm.uiState.value.data
            } else {
                loaded
            }
        } finally {
            (store as? AccountStore)?.close()
        }
    }

    suspend fun toggleTaskCompleted(
        context: Context,
        taskId: String,
        clock: DoinClock = SystemDoinClock
    ) {
        mutateWorkspace(context, clock, reconcileReminders = true) { vm ->
            vm.toggleTaskCompleted(taskId)
        }
    }

    suspend fun toggleTimerPlayPause(
        context: Context,
        clock: DoinClock = SystemDoinClock
    ) {
        mutateWorkspace(context, clock, reconcileReminders = false) { vm ->
            vm.toggleTimerPlayPause()
        }
    }

    suspend fun stopFocusSession(
        context: Context,
        clock: DoinClock = SystemDoinClock
    ) {
        mutateWorkspace(context, clock, reconcileReminders = false) { vm ->
            val timer = vm.uiState.value.data.activeTimer
            if (timer.hasUnfinishedProgress) {
                vm.finishFocusSession()
            }
        }
    }

    /**
     * Starts focus for [taskId]. Returns false if another active/paused session is already in
     * progress so the caller can open the app confirmation dialog instead of silently replacing it.
     */
    suspend fun startTaskFocus(
        context: Context,
        taskId: String,
        clock: DoinClock = SystemDoinClock
    ): Boolean {
        var startedImmediately = true
        mutateWorkspace(context, clock, reconcileReminders = false) { vm ->
            val current = vm.uiState.value.data.activeTimer
            if (current.hasUnfinishedProgress && current.taskId != taskId) {
                startedImmediately = false
            } else {
                vm.startTaskFocus(taskId, navigateToFocus = false)
                if (vm.uiState.value.pendingSessionAction != null) {
                    vm.dismissPendingSessionReplacement()
                    startedImmediately = false
                }
            }
        }
        return startedImmediately
    }

    private suspend fun mutateWorkspace(
        context: Context,
        clock: DoinClock,
        reconcileReminders: Boolean,
        action: (DoinViewModel) -> Unit
    ) = withContext(Dispatchers.Main.immediate) {
        val app = context.applicationContext
        val (uid, offline) = resolveSession(app)
        if (uid == null && !offline) {
            DoinWidgets.updateAll(app)
            return@withContext
        }

        val liveVm = WidgetSessionBridge.activeModelFor(uid)
        if (liveVm != null) {
            action(liveVm)
            if (reconcileReminders) {
                WidgetSessionBridge.activeRemindersFor(uid)?.reconcile(liveVm.uiState.value.data)
            }
        } else {
            val store: DoinStore = if (uid == null) {
                SharedPreferencesDoinStore(app)
            } else {
                AccountStore(app, uid) { _, _ -> null }.also { it.attach {} }
            }
            try {
                val alarm = FocusAlarm(app, uid)
                val vm = DoinViewModel(store = store, clock = clock, autoTickEnabled = false, alarm = alarm)
                action(vm)
                if (reconcileReminders) {
                    val reminders = TaskReminders(app, uid)
                    reminders.activate(vm.uiState.value.data)
                }
            } finally {
                (store as? AccountStore)?.close()
            }
        }

        DoinWidgets.updateAll(app)
    }

    fun formatStartClock(minuteOfDay: Int, use24Hour: Boolean): String {
        val clamped = minuteOfDay.coerceIn(0, 24 * 60)
        val normalized = if (clamped == 24 * 60) 0 else clamped
        val h24 = normalized / 60
        val m = normalized % 60
        return if (use24Hour) {
            "%02d:%02d".format(h24, m)
        } else {
            val period = if (h24 < 12) "AM" else "PM"
            val h12 = when {
                h24 == 0 -> 12
                h24 > 12 -> h24 - 12
                else -> h24
            }
            "%d:%02d %s".format(h12, m, period)
        }
    }

    fun formatModeLabel(mode: FocusMode): String = mode.label
}
