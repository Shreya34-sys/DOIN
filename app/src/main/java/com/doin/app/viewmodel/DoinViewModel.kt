package com.doin.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.doin.app.data.DoinStore
import com.doin.app.data.AccountStore
import com.doin.app.data.SyncStatus
import com.doin.app.domain.DoinCalculators
import com.doin.app.domain.RecurrenceEngine
import com.doin.app.domain.TimerEngine
import com.doin.app.model.ActiveTimerState
import com.doin.app.model.DoinDate
import com.doin.app.model.DoinPersistentState
import com.doin.app.model.DoinTab
import com.doin.app.model.FocusMode
import com.doin.app.model.FocusTimerStatus
import com.doin.app.model.InsightsPeriod
import com.doin.app.model.NotificationItem
import com.doin.app.model.PlannerViewMode
import com.doin.app.model.RecurrenceEditScope
import com.doin.app.model.RecurrenceEndType
import com.doin.app.model.RecurrenceRule
import com.doin.app.data.DEVICE_PREFIX
import com.doin.app.data.deviceOnly
import com.doin.app.model.RoutineTemplate
import com.doin.app.model.SubtaskItem
import com.doin.app.model.TaskBlock
import com.doin.app.model.TaskCategory
import com.doin.app.model.TaskPriority
import com.doin.app.model.TaskSortMode
import com.doin.app.model.TemplateBlockSpec
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.UUID
import com.doin.app.focus.FocusAlarm
import com.doin.app.focus.deadline
import java.lang.ref.WeakReference

interface DoinClock {
    fun today(): DoinDate
    fun nowWallMs(): Long
    fun dateAt(wallMs: Long): DoinDate = today()
    fun currentHourOfDay(): Int
    fun currentMinuteOfDay(): Int
}

object SystemDoinClock : DoinClock {
    override fun today(): DoinDate = DoinDate.today()
    override fun nowWallMs(): Long = System.currentTimeMillis()
    override fun dateAt(wallMs: Long): DoinDate = Calendar.getInstance().run {
        timeInMillis = wallMs
        DoinDate(get(Calendar.YEAR), get(Calendar.MONTH) + 1, get(Calendar.DAY_OF_MONTH))
    }
    override fun currentHourOfDay(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    override fun currentMinuteOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }
}

sealed interface PendingSessionAction {
    data class SwitchTask(val newTaskId: String?, val autoStart: Boolean) : PendingSessionAction
    data class SwitchMode(val newMode: FocusMode) : PendingSessionAction
}

data class DoinUiState(
    val selectedTab: DoinTab = DoinTab.HOME,
    val selectedDate: DoinDate = DoinDate.today(),
    val today: DoinDate = DoinDate.today(),
    val currentHourOfDay: Int = 9,
    val currentMinuteOfDay: Int = 9 * 60,
    val plannerViewMode: PlannerViewMode = PlannerViewMode.DAY,
    val insightsPeriod: InsightsPeriod = InsightsPeriod.WEEKLY,
    val taskSortMode: TaskSortMode = TaskSortMode.CHRONOLOGICAL,
    val priorityFilter: TaskPriority? = null,
    val data: DoinPersistentState = DoinPersistentState(),
    val notifications: List<NotificationItem> = emptyList(),
    val unreadNotificationCount: Int = 0,
    val pendingSessionAction: PendingSessionAction? = null,
    val statusBannerMessage: String? = null
)

class DoinViewModel(
    private val store: DoinStore,
    private val clock: DoinClock = SystemDoinClock,
    private val autoTickEnabled: Boolean = true,
    private val alarm: FocusAlarm? = null
) : ViewModel() {

    private val initialToday = clock.today()
    private val initialData = store.load()

    private val _nowWallMs = MutableStateFlow(clock.nowWallMs())
    val nowWallMs: StateFlow<Long> = _nowWallMs.asStateFlow()

    private val _uiState = MutableStateFlow(
        buildUiState(
            tab = DoinTab.HOME,
            selectedDate = initialToday,
            plannerViewMode = PlannerViewMode.DAY,
            insightsPeriod = InsightsPeriod.WEEKLY,
            data = initialData,
            pendingAction = null,
            bannerMessage = null
        )
    )
    val uiState: StateFlow<DoinUiState> = _uiState.asStateFlow()

    private var tickerJob: Job? = null

    private val account = store as? AccountStore
    val sync: StateFlow<SyncStatus> = account?.status ?: MutableStateFlow(SyncStatus())
    fun deviceSummary() = account?.summary().orEmpty()
    fun configureSync(enabled: Boolean, copy: Boolean) = account?.configure(enabled, copy) ?: Unit

    init {
        if (alarm != null && autoTickEnabled) FocusAlarm.live = WeakReference(this)
        account?.attach { data ->
            if (data.activeTimer != _uiState.value.data.activeTimer) alarm?.schedule(data.activeTimer)
            if (data.activeTimer.status != FocusTimerStatus.RUNNING) stopTickerLoop()
            _uiState.update { prev ->
                buildUiState(prev.selectedTab, prev.selectedDate, prev.plannerViewMode,
                    prev.insightsPeriod, data, prev.pendingSessionAction, prev.statusBannerMessage,
                    prev.taskSortMode, prev.priorityFilter)
            }
        }
        reconcileTimerIfExpired()
        alarm?.schedule(_uiState.value.data.activeTimer)
        if (autoTickEnabled && _uiState.value.data.activeTimer.status == FocusTimerStatus.RUNNING) {
            startTickerLoop()
        }
    }

    private fun reconcileTimerIfExpired() {
        val current = _uiState.value.data
        val now = clock.nowWallMs()
        if (TimerEngine.shouldAutoFinish(current.activeTimer, now)) {
            finishTimerInternal(current.activeTimer.deadline ?: now)
            alarm?.completed(current.preferences.notificationsEnabled, current.activeTimer.mode.isBreak)
        }
    }

    private fun startTickerLoop() {
        if (!autoTickEnabled) return
        if (tickerJob?.isActive == true) return
        tickerJob = viewModelScope.launch {
            while (true) {
                val now = clock.nowWallMs()
                _nowWallMs.value = now
                val currentTimer = _uiState.value.data.activeTimer
                if (currentTimer.status != FocusTimerStatus.RUNNING) {
                    break
                }
                if (TimerEngine.shouldAutoFinish(currentTimer, now)) {
                    reconcileTimerIfExpired()
                    break
                }
                delay(250L)
            }
        }
    }

    private fun stopTickerLoop() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun buildUiState(
        tab: DoinTab,
        selectedDate: DoinDate,
        plannerViewMode: PlannerViewMode,
        insightsPeriod: InsightsPeriod,
        data: DoinPersistentState,
        pendingAction: PendingSessionAction?,
        bannerMessage: String?,
        taskSortMode: TaskSortMode = TaskSortMode.CHRONOLOGICAL,
        priorityFilter: TaskPriority? = null
    ): DoinUiState {
        val today = clock.today()
        val notifications = computeLocalNotifications(today, data)
        val unreadCount = notifications.count { !it.isRead }
        return DoinUiState(
            selectedTab = tab,
            selectedDate = selectedDate,
            today = today,
            currentHourOfDay = clock.currentHourOfDay(),
            currentMinuteOfDay = clock.currentMinuteOfDay(),
            plannerViewMode = plannerViewMode,
            insightsPeriod = insightsPeriod,
            taskSortMode = taskSortMode,
            priorityFilter = priorityFilter,
            data = data,
            notifications = notifications,
            unreadNotificationCount = unreadCount,
            pendingSessionAction = pendingAction,
            statusBannerMessage = bannerMessage
        )
    }

    private fun computeLocalNotifications(
        today: DoinDate,
        data: DoinPersistentState
    ): List<NotificationItem> {
        val items = mutableListOf<NotificationItem>()
        val todayIso = today.toIsoString()
        val todayBlocks = RecurrenceEngine.expandForDate(data.tasks, today)
        val conflicts = DoinCalculators.analyzeDayConflicts(todayBlocks)
        if (conflicts.conflictPairCount > 0) {
            val id = "conflict_${todayIso}_${conflicts.conflictPairCount}"
            items.add(
                NotificationItem(
                    id = id,
                    title = "Schedule conflict today",
                    body = "${conflicts.conflictPairCount} overlapping block(s) in Planner.",
                    isRead = id in data.readNotificationIds
                )
            )
        }
        val incompleteToday = todayBlocks.count { !it.isCompleted }
        if (incompleteToday > 0) {
            val id = "remaining_${todayIso}_$incompleteToday"
            items.add(
                NotificationItem(
                    id = id,
                    title = "Today's plan",
                    body = "$incompleteToday task(s) remaining for ${today.shortMonthName()} ${today.dayOfMonth}.",
                    isRead = id in data.readNotificationIds
                )
            )
        }
        if (data.activeTimer.status == FocusTimerStatus.PAUSED) {
            val id = "paused_${data.activeTimer.taskId ?: "none"}"
            items.add(
                NotificationItem(
                    id = id,
                    title = "Focus session paused",
                    body = "Resume or finish your active ${data.activeTimer.mode.label} session.",
                    isRead = id in data.readNotificationIds
                )
            )
        }
        return items
    }

    private fun commitData(
        bannerMessage: String? = _uiState.value.statusBannerMessage,
        pendingAction: PendingSessionAction? = _uiState.value.pendingSessionAction,
        transform: (DoinPersistentState) -> DoinPersistentState
    ) {
        _uiState.update { prev ->
            val updatedData = transform(prev.data)
            store.save(updatedData)
            if (updatedData.activeTimer != prev.data.activeTimer) alarm?.schedule(updatedData.activeTimer)
            buildUiState(
                tab = prev.selectedTab,
                selectedDate = prev.selectedDate,
                plannerViewMode = prev.plannerViewMode,
                insightsPeriod = prev.insightsPeriod,
                data = updatedData,
                pendingAction = pendingAction,
                bannerMessage = bannerMessage,
                taskSortMode = prev.taskSortMode,
                priorityFilter = prev.priorityFilter
            )
        }
    }

    fun refreshClock() {
        reconcileTimerIfExpired()
        _nowWallMs.value = clock.nowWallMs()
        _uiState.update { prev ->
            buildUiState(
                tab = prev.selectedTab,
                selectedDate = prev.selectedDate,
                plannerViewMode = prev.plannerViewMode,
                insightsPeriod = prev.insightsPeriod,
                data = prev.data,
                pendingAction = prev.pendingSessionAction,
                bannerMessage = prev.statusBannerMessage,
                taskSortMode = prev.taskSortMode,
                priorityFilter = prev.priorityFilter
            )
        }
    }

    fun clearBannerMessage() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }

    fun selectTab(tab: DoinTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun selectDate(date: DoinDate) {
        _uiState.update { it.copy(selectedDate = date) }
    }

    fun selectPlannerMode(mode: PlannerViewMode) {
        _uiState.update { it.copy(plannerViewMode = mode) }
    }

    fun selectInsightsPeriod(period: InsightsPeriod) {
        _uiState.update { it.copy(insightsPeriod = period) }
    }

    fun setTaskSortMode(mode: TaskSortMode) {
        _uiState.update { it.copy(taskSortMode = mode) }
    }

    fun setPriorityFilter(priority: TaskPriority?) {
        _uiState.update { it.copy(priorityFilter = priority) }
    }

    fun markAllNotificationsRead() {
        val currentIds = _uiState.value.notifications.map { it.id }.toSet()
        commitData { data ->
            data.copy(readNotificationIds = data.readNotificationIds + currentIds)
        }
    }

    // ---- Task CRUD ----

    fun addTask(
        title: String,
        date: DoinDate,
        startMinute: Int,
        endMinute: Int,
        categoryId: String,
        isRecurring: Boolean = false,
        recurrence: RecurrenceRule = RecurrenceRule(),
        subtasks: List<SubtaskItem> = emptyList(),
        priority: TaskPriority = TaskPriority.NONE
    ): TaskBlock? {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return null
        val safeStart = startMinute.coerceIn(0, 23 * 60 + 45)
        val safeEnd = endMinute.coerceIn(safeStart + 15, 24 * 60)
        val id = "task_${UUID.randomUUID()}"
        val repeating = recurrence.isRepeating
        val cleanSubtasks = sanitizeSubtasks(subtasks)
        val newBlock = TaskBlock(
            id = id,
            title = cleanTitle,
            dateIso = date.toIsoString(),
            startMinute = safeStart,
            endMinute = safeEnd,
            categoryId = categoryId,
            isCompleted = false,
            isRecurring = isRecurring || repeating,
            priority = priority,
            seriesId = if (repeating) id else null,
            recurrence = recurrence,
            subtasks = cleanSubtasks
        )
        commitData(bannerMessage = "Added \"$cleanTitle\"") { data ->
            data.copy(tasks = data.tasks + newBlock)
        }
        return newBlock
    }

    private fun sanitizeSubtasks(subtasks: List<SubtaskItem>): List<SubtaskItem> {
        val seenIds = mutableSetOf<String>()
        return subtasks.mapNotNull { sub ->
            val clean = sub.title.trim()
            if (clean.isEmpty()) null else {
                val uniqueId = if (sub.id.isNotBlank() && seenIds.add(sub.id)) {
                    sub.id
                } else {
                    val generated = "sub_${UUID.randomUUID()}"
                    seenIds.add(generated)
                    generated
                }
                sub.copy(id = uniqueId, title = clean)
            }
        }
    }

    fun updateTask(
        updated: TaskBlock,
        scope: RecurrenceEditScope = RecurrenceEditScope.THIS_OCCURRENCE
    ) {
        val cleanTitle = updated.title.trim()
        if (cleanTitle.isEmpty()) return
        val safeStart = updated.startMinute.coerceIn(0, 23 * 60 + 45)
        val safeEnd = updated.endMinute.coerceIn(safeStart + 15, 24 * 60)
        val normalized = updated.copy(
            title = cleanTitle,
            startMinute = safeStart,
            endMinute = safeEnd,
            isRecurring = updated.isRecurring || updated.recurrence.isRepeating || updated.seriesId != null,
            subtasks = sanitizeSubtasks(updated.subtasks)
        )
        commitData(bannerMessage = "Updated \"$cleanTitle\"") { data ->
            val updatedTasks = applyTaskUpdate(data.tasks, normalized, scope)
            data.copy(tasks = updatedTasks)
        }
    }

    private fun applyTaskUpdate(
        tasks: List<TaskBlock>,
        normalized: TaskBlock,
        scope: RecurrenceEditScope
    ): List<TaskBlock> {
        val sId = normalized.seriesId
        if (sId == null) {
            val directExists = tasks.any { it.id == normalized.id }
            if (!directExists) return tasks
            val promoted = if (normalized.recurrence.isRepeating) {
                normalized.copy(seriesId = normalized.id, isRecurring = true)
            } else {
                normalized
            }
            return tasks.map { if (it.id == normalized.id) promoted else it }
        }

        val master = tasks.firstOrNull { (it.seriesId == sId || it.id == sId) && it.recurrence.isRepeating }
        if (master == null) {
            return tasks.map { if (it.id == normalized.id) normalized else it }
        }

        val occIso = normalized.effectiveOccurrenceDateIso
        return when (scope) {
            RecurrenceEditScope.THIS_OCCURRENCE -> {
                val overrideId = RecurrenceEngine.occurrenceId(sId, occIso)
                val overrideBlock = normalized.copy(
                    id = overrideId,
                    seriesId = sId,
                    occurrenceDateIso = occIso,
                    recurrence = RecurrenceRule(),
                    isRecurring = true,
                    skippedDates = emptySet(),
                    completedDates = emptySet()
                )
                val withoutOldOverride = tasks.filterNot { it.id == overrideId }
                withoutOldOverride + overrideBlock
            }

            RecurrenceEditScope.ENTIRE_SERIES -> {
                val validSubIds = normalized.subtasks.map { it.id }.toSet()
                val prunedSubMap = master.subtaskCompletedByDate.mapValues { (_, ids) ->
                    ids.intersect(validSubIds)
                }.filterValues { it.isNotEmpty() }
                val masterUpdated = master.copy(
                    title = normalized.title,
                    startMinute = normalized.startMinute,
                    endMinute = normalized.endMinute,
                    categoryId = normalized.categoryId,
                    isRecurring = normalized.recurrence.isRepeating,
                    recurrence = if (normalized.recurrence.isRepeating) normalized.recurrence else master.recurrence,
                    notes = normalized.notes,
                    priority = normalized.priority,
                    subtasks = normalized.subtasks.map { it.copy(isCompleted = false) },
                    subtaskCompletedByDate = prunedSubMap
                )
                // Remove detached overrides so series edits propagate cleanly, preserving master completions/skips
                tasks.filterNot { it.seriesId == sId && it.id != master.id }
                    .map { if (it.id == master.id) masterUpdated else it }
            }

            RecurrenceEditScope.THIS_AND_FUTURE -> {
                val occDate = DoinDate.fromIsoString(occIso) ?: return tasks
                val masterAnchor = DoinDate.fromIsoString(master.dateIso) ?: return tasks
                if (occDate <= masterAnchor) {
                    val validSubIds = normalized.subtasks.map { it.id }.toSet()
                    val prunedSubMap = master.subtaskCompletedByDate.mapValues { (_, ids) ->
                        ids.intersect(validSubIds)
                    }.filterValues { it.isNotEmpty() }
                    val masterUpdated = master.copy(
                        title = normalized.title,
                        dateIso = occIso,
                        startMinute = normalized.startMinute,
                        endMinute = normalized.endMinute,
                        categoryId = normalized.categoryId,
                        recurrence = if (normalized.recurrence.isRepeating) normalized.recurrence else master.recurrence,
                        isRecurring = normalized.recurrence.isRepeating,
                        notes = normalized.notes,
                        priority = normalized.priority,
                        subtasks = normalized.subtasks.map { it.copy(isCompleted = false) },
                        subtaskCompletedByDate = prunedSubMap
                    )
                    return tasks.filterNot { it.seriesId == sId && it.id != master.id }
                        .map { if (it.id == master.id) masterUpdated else it }
                }

                val prevDay = occDate.minusDays(1)
                val oldRule = master.recurrence
                val truncatedRule = oldRule.copy(
                    endType = RecurrenceEndType.ON_DATE,
                    endDateIso = prevDay.toIsoString(),
                    endCount = null
                )
                val truncatedMaster = master.copy(
                    recurrence = truncatedRule,
                    skippedDates = master.skippedDates.filter { it < occIso }.toSet(),
                    completedDates = master.completedDates.filter { it < occIso }.toSet(),
                    subtaskCompletedByDate = master.subtaskCompletedByDate.filterKeys { it < occIso }
                )

                val nextRuleRaw = if (normalized.recurrence.isRepeating) normalized.recurrence else oldRule
                val nextRule = if (nextRuleRaw.endType == RecurrenceEndType.AFTER_COUNT && nextRuleRaw.endCount != null) {
                    val priorCount = RecurrenceEngine.countOccurrencesUpTo(master, prevDay)
                    val remaining = (nextRuleRaw.endCount - priorCount).coerceAtLeast(1)
                    nextRuleRaw.copy(endCount = remaining)
                } else {
                    nextRuleRaw
                }

                val newSeriesId = if (master.id.deviceOnly()) {
                    "${com.doin.app.data.DEVICE_PREFIX}${UUID.randomUUID()}"
                } else {
                    "task_${UUID.randomUUID()}"
                }
                val newSeriesMaster = TaskBlock(
                    id = newSeriesId,
                    title = normalized.title,
                    dateIso = occIso,
                    startMinute = normalized.startMinute,
                    endMinute = normalized.endMinute,
                    categoryId = normalized.categoryId,
                    isCompleted = normalized.isCompleted,
                    isRecurring = nextRule.isRepeating,
                    notes = normalized.notes,
                    priority = normalized.priority,
                    seriesId = if (nextRule.isRepeating) newSeriesId else null,
                    recurrence = nextRule,
                    subtasks = normalized.subtasks.map { it.copy(isCompleted = false) }
                )

                val kept = tasks
                    .filterNot { it.seriesId == sId && it.id != master.id && it.effectiveOccurrenceDateIso >= occIso }
                    .map { if (it.id == master.id) truncatedMaster else it }
                kept + newSeriesMaster
            }
        }
    }

    fun skipTaskOccurrence(taskId: String) {
        deleteTask(taskId, RecurrenceEditScope.THIS_OCCURRENCE, banner = "Occurrence skipped")
    }

    fun deleteTask(
        taskId: String,
        scope: RecurrenceEditScope = RecurrenceEditScope.THIS_OCCURRENCE,
        banner: String = "Task deleted"
    ) {
        val now = clock.nowWallMs()
        val wasActive = _uiState.value.data.activeTimer.taskId == taskId
        if (wasActive) stopTickerLoop()
        commitData(bannerMessage = banner) { data ->
            val nextTimer = if (data.activeTimer.taskId == taskId) {
                TimerEngine.reset(data.activeTimer).copy(taskId = null)
            } else {
                data.activeTimer
            }
            val expandedMatch = findExpandedOrStoredTask(data.tasks, taskId)
            val sId = expandedMatch?.seriesId
            val updatedTasks = if (sId == null) {
                data.tasks.filterNot { it.id == taskId }
            } else {
                val master = data.tasks.firstOrNull { (it.seriesId == sId || it.id == sId) && it.recurrence.isRepeating }
                val occIso = expandedMatch.effectiveOccurrenceDateIso
                when (scope) {
                    RecurrenceEditScope.ENTIRE_SERIES -> {
                        data.tasks.filterNot { it.seriesId == sId || it.id == sId }
                    }
                    RecurrenceEditScope.THIS_AND_FUTURE -> {
                        val occDate = DoinDate.fromIsoString(occIso)
                        if (master == null || occDate == null) {
                            data.tasks.filterNot { it.seriesId == sId || it.id == sId }
                        } else {
                            val anchor = DoinDate.fromIsoString(master.dateIso)
                            if (anchor == null || occDate <= anchor) {
                                data.tasks.filterNot { it.seriesId == sId || it.id == sId }
                            } else {
                                val truncated = master.copy(
                                    recurrence = master.recurrence.copy(
                                        endType = RecurrenceEndType.ON_DATE,
                                        endDateIso = occDate.minusDays(1).toIsoString(),
                                        endCount = null
                                    ),
                                    skippedDates = master.skippedDates.filter { it < occIso }.toSet(),
                                    completedDates = master.completedDates.filter { it < occIso }.toSet()
                                )
                                data.tasks
                                    .filterNot { it.seriesId == sId && it.id != master.id && it.effectiveOccurrenceDateIso >= occIso }
                                    .map { if (it.id == master.id) truncated else it }
                            }
                        }
                    }
                    RecurrenceEditScope.THIS_OCCURRENCE -> {
                        val overrideId = RecurrenceEngine.occurrenceId(sId, occIso)
                        val withoutOverride = data.tasks.filterNot { it.id == overrideId }
                        if (master != null) {
                            withoutOverride.map {
                                if (it.id == master.id) it.copy(skippedDates = it.skippedDates + occIso) else it
                            }
                        } else {
                            withoutOverride.filterNot { it.id == taskId }
                        }
                    }
                }
            }
            data.copy(
                tasks = updatedTasks,
                activeTimer = nextTimer
            )
        }
        _nowWallMs.value = now
    }

    private fun findExpandedOrStoredTask(tasks: List<TaskBlock>, taskId: String): TaskBlock? {
        tasks.firstOrNull { it.id == taskId }?.let { return it }
        // Parse deterministic occurrence ID: "<seriesId>_occ_<yyyy-MM-dd>"
        val marker = "_occ_"
        val idx = taskId.lastIndexOf(marker)
        if (idx > 0) {
            val datePart = taskId.substring(idx + marker.length)
            val date = DoinDate.fromIsoString(datePart)
            if (date != null) {
                return RecurrenceEngine.expandForDate(tasks, date).firstOrNull { it.id == taskId }
            }
        }
        return null
    }

    fun toggleTaskCompleted(taskId: String) {
        val now = clock.nowWallMs()
        val tasks = _uiState.value.data.tasks
        val target = findExpandedOrStoredTask(tasks, taskId) ?: return
        val markingComplete = !target.isCompleted
        val timerMatchesTask = _uiState.value.data.activeTimer.taskId == taskId &&
            _uiState.value.data.activeTimer.hasUnfinishedProgress

        val (nextTimer, record) = if (markingComplete && timerMatchesTask) {
            stopTickerLoop()
            TimerEngine.finish(
                timer = _uiState.value.data.activeTimer,
                nowWallMs = now,
                tasks = tasks,
                newSessionId = "sess_${UUID.randomUUID()}",
                dateIso = clock.today().toIsoString()
            )
        } else {
            _uiState.value.data.activeTimer to null
        }

        commitData { data ->
            val storedDirect = data.tasks.firstOrNull { it.id == taskId }
            val updatedTasks = if (storedDirect != null && !storedDirect.recurrence.isRepeating) {
                data.tasks.map { if (it.id == taskId) it.copy(isCompleted = markingComplete) else it }
            } else if (target.seriesId != null) {
                val sId = target.seriesId
                val occIso = target.effectiveOccurrenceDateIso
                data.tasks.map { item ->
                    if ((item.seriesId == sId || item.id == sId) && item.recurrence.isRepeating) {
                        val nextCompleted = if (markingComplete) item.completedDates + occIso else item.completedDates - occIso
                        item.copy(
                            completedDates = nextCompleted,
                            isCompleted = if (occIso == item.dateIso) markingComplete else item.isCompleted
                        )
                    } else {
                        item
                    }
                }
            } else {
                data.tasks.map { if (it.id == taskId) it.copy(isCompleted = markingComplete) else it }
            }
            data.copy(
                tasks = updatedTasks,
                sessions = if (record != null) data.sessions + record else data.sessions,
                activeTimer = nextTimer
            )
        }
        _nowWallMs.value = now
    }

    fun toggleSubtaskCompleted(taskId: String, subtaskId: String) {
        val target = findExpandedOrStoredTask(_uiState.value.data.tasks, taskId) ?: return
        if (target.subtasks.none { it.id == subtaskId }) return

        commitData { data ->
            val storedDirect = data.tasks.firstOrNull { it.id == taskId }
            val updatedTasks = if (storedDirect != null && !storedDirect.recurrence.isRepeating) {
                data.tasks.map { task ->
                    if (task.id == taskId) {
                        task.copy(
                            subtasks = task.subtasks.map { sub ->
                                if (sub.id == subtaskId) sub.copy(isCompleted = !sub.isCompleted) else sub
                            }
                        )
                    } else {
                        task
                    }
                }
            } else if (target.seriesId != null) {
                val sId = target.seriesId
                val occIso = target.effectiveOccurrenceDateIso
                data.tasks.map { item ->
                    if ((item.seriesId == sId || item.id == sId) && item.recurrence.isRepeating) {
                        val baseDone = item.subtaskCompletedByDate[occIso] ?: if (occIso == item.dateIso) {
                            item.subtasks.filter { it.isCompleted }.map { it.id }.toSet()
                        } else {
                            emptySet()
                        }
                        val nextDone = if (subtaskId in baseDone) baseDone - subtaskId else baseDone + subtaskId
                        item.copy(
                            subtaskCompletedByDate = item.subtaskCompletedByDate + (occIso to nextDone)
                        )
                    } else {
                        item
                    }
                }
            } else {
                data.tasks.map { task ->
                    if (task.id == taskId) {
                        task.copy(
                            subtasks = task.subtasks.map { sub ->
                                if (sub.id == subtaskId) sub.copy(isCompleted = !sub.isCompleted) else sub
                            }
                        )
                    } else {
                        task
                    }
                }
            }
            data.copy(tasks = updatedTasks)
        }
    }

    fun reorderSubtask(taskId: String, fromIndex: Int, toIndex: Int) {
        val target = findExpandedOrStoredTask(_uiState.value.data.tasks, taskId) ?: return
        if (fromIndex == toIndex) return
        if (fromIndex !in target.subtasks.indices || toIndex !in target.subtasks.indices) return

        commitData { data ->
            val storedDirect = data.tasks.firstOrNull { it.id == taskId }
            val updatedTasks = if (storedDirect != null && !storedDirect.recurrence.isRepeating) {
                data.tasks.map { task ->
                    if (task.id == taskId) {
                        val mutable = task.subtasks.toMutableList()
                        val moved = mutable.removeAt(fromIndex)
                        mutable.add(toIndex, moved)
                        task.copy(subtasks = mutable)
                    } else {
                        task
                    }
                }
            } else if (target.seriesId != null) {
                val sId = target.seriesId
                data.tasks.map { item ->
                    if ((item.seriesId == sId || item.id == sId) && item.recurrence.isRepeating) {
                        val mutable = item.subtasks.toMutableList()
                        if (fromIndex in mutable.indices && toIndex in mutable.indices) {
                            val moved = mutable.removeAt(fromIndex)
                            mutable.add(toIndex, moved)
                        }
                        item.copy(subtasks = mutable)
                    } else {
                        item
                    }
                }
            } else {
                data.tasks
            }
            data.copy(tasks = updatedTasks)
        }
    }

    fun rescheduleTaskByMinutes(taskId: String, deltaMinutes: Int) {
        val task = findExpandedOrStoredTask(_uiState.value.data.tasks, taskId) ?: return
        val duration = task.durationMinutes.coerceAtLeast(15)
        val newStart = (task.startMinute + deltaMinutes).coerceIn(0, 24 * 60 - duration)
        val newEnd = (newStart + duration).coerceAtMost(24 * 60)
        val updated = task.copy(startMinute = newStart, endMinute = newEnd)
        updateTask(updated, RecurrenceEditScope.THIS_OCCURRENCE)
    }

    fun copyDayTasks(fromDate: DoinDate, toDate: DoinDate, replaceExisting: Boolean) {
        if (fromDate == toDate) return
        val toIso = toDate.toIsoString()
        val sourceBlocks = RecurrenceEngine.expandForDate(_uiState.value.data.tasks, fromDate)
        if (sourceBlocks.isEmpty()) {
            _uiState.update { it.copy(statusBannerMessage = "No blocks to copy from ${fromDate.shortMonthName()} ${fromDate.dayOfMonth}") }
            return
        }
        commitData(bannerMessage = "Copied ${sourceBlocks.size} block(s) to ${toDate.shortMonthName()} ${toDate.dayOfMonth}") { data ->
            val existingTarget = data.tasks.filter { it.dateIso == toIso }
            val keptOtherTasks = if (replaceExisting) {
                data.tasks.filterNot { it.dateIso == toIso }
            } else {
                data.tasks
            }
            val copied = sourceBlocks.mapNotNull { src ->
                val duplicate = !replaceExisting && existingTarget.any {
                    it.title.equals(src.title, ignoreCase = true) &&
                        it.startMinute == src.startMinute &&
                        it.endMinute == src.endMinute
                }
                if (duplicate) null else src.copy(
                    id = (if (src.id.deviceOnly()) DEVICE_PREFIX else "task_") + UUID.randomUUID(),
                    dateIso = toIso,
                    isCompleted = false,
                    isRecurring = false,
                    isCalendarImported = false,
                    priority = src.priority,
                    seriesId = null,
                    occurrenceDateIso = null,
                    recurrence = RecurrenceRule(),
                    skippedDates = emptySet(),
                    completedDates = emptySet(),
                    subtasks = src.subtasks.map {
                        SubtaskItem(id = "sub_${UUID.randomUUID()}", title = it.title, isCompleted = false)
                    },
                    subtaskCompletedByDate = emptyMap()
                )
            }
            data.copy(tasks = keptOtherTasks + copied)
        }
    }

    fun applyRoutineTemplate(templateId: String, targetDate: DoinDate, replaceExisting: Boolean) {
        val template = _uiState.value.data.templates.firstOrNull { it.id == templateId } ?: return
        val targetIso = targetDate.toIsoString()
        commitData(bannerMessage = "Applied \"${template.name}\"") { data ->
            val existingTarget = data.tasks.filter { it.dateIso == targetIso }
            val baseTasks = if (replaceExisting) {
                data.tasks.filterNot { it.dateIso == targetIso }
            } else {
                data.tasks
            }
            val added = template.blocks.mapNotNull { spec ->
                val isDup = !replaceExisting && existingTarget.any {
                    it.title.equals(spec.title, ignoreCase = true) &&
                        it.startMinute == spec.startMinute &&
                        it.endMinute == spec.endMinute
                }
                if (isDup) null else TaskBlock(
                    id = (if (template.id.deviceOnly()) DEVICE_PREFIX else "task_") + UUID.randomUUID(),
                    title = spec.title,
                    dateIso = targetIso,
                    startMinute = spec.startMinute,
                    endMinute = spec.endMinute,
                    categoryId = spec.categoryId,
                    isCompleted = false,
                    isRecurring = spec.isRecurring,
                    priority = spec.priority,
                    subtasks = spec.subtasks.map {
                        SubtaskItem(id = "sub_${UUID.randomUUID()}", title = it.title, isCompleted = false)
                    }
                )
            }
            data.copy(
                tasks = baseTasks + added,
                appliedDayRoutines = if (template.id.deviceOnly()) data.appliedDayRoutines - targetIso
                    else data.appliedDayRoutines + (targetIso to template.name)
            )
        }
    }

    fun saveDayAsTemplate(name: String, date: DoinDate) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val blocks = RecurrenceEngine.expandForDate(_uiState.value.data.tasks, date)
            .sortedBy { it.startMinute }
        if (blocks.isEmpty()) return
        val newTemplate = RoutineTemplate(
            id = (if (blocks.any { it.id.deviceOnly() }) DEVICE_PREFIX else "tpl_") + UUID.randomUUID(),
            name = cleanName,
            blocks = blocks.map {
                TemplateBlockSpec(
                    title = it.title,
                    startMinute = it.startMinute,
                    endMinute = it.endMinute,
                    categoryId = it.categoryId,
                    isRecurring = it.isRecurring,
                    subtasks = it.subtasks.map { sub -> sub.copy(isCompleted = false) },
                    priority = it.priority
                )
            }
        )
        commitData(bannerMessage = "Saved template \"$cleanName\"") { data ->
            data.copy(templates = data.templates + newTemplate)
        }
    }

    fun deleteTemplate(templateId: String) {
        commitData(bannerMessage = "Template removed") { data ->
            data.copy(templates = data.templates.filterNot { it.id == templateId })
        }
    }

    // ---- Shared Focus Timer ----

    fun startTaskFocus(taskId: String, navigateToFocus: Boolean = false) {
        val currentTimer = _uiState.value.data.activeTimer
        if (currentTimer.hasUnfinishedProgress && currentTimer.taskId != taskId) {
            _uiState.update {
                it.copy(pendingSessionAction = PendingSessionAction.SwitchTask(taskId, autoStart = true))
            }
            return
        }
        val now = clock.nowWallMs()
        _nowWallMs.value = now
        commitData { data ->
            val updatedTimer = if (data.activeTimer.taskId == taskId && data.activeTimer.status == FocusTimerStatus.PAUSED) {
                TimerEngine.startOrResume(data.activeTimer, now, taskId)
            } else if (data.activeTimer.taskId == taskId && data.activeTimer.status == FocusTimerStatus.RUNNING) {
                data.activeTimer
            } else {
                TimerEngine.startOrResume(
                    ActiveTimerState(
                        mode = when {
                            data.activeTimer.mode.isBreak -> FocusMode.POMODORO
                            data.activeTimer.mode == FocusMode.CUSTOM && !data.activeTimer.canStart -> FocusMode.POMODORO
                            else -> data.activeTimer.mode
                        },
                        customMinutes = data.activeTimer.customMinutes,
                        customSeconds = data.activeTimer.customSeconds,
                        sessionNumber = data.activeTimer.sessionNumber,
                        totalSessionsInCycle = data.activeTimer.totalSessionsInCycle
                    ),
                    nowWallMs = now,
                    taskId = taskId
                )
            }
            data.copy(activeTimer = updatedTimer)
        }
        startTickerLoop()
        if (navigateToFocus) {
            selectTab(DoinTab.FOCUS)
        }
    }

    fun selectFocusTask(taskId: String?) {
        val currentTimer = _uiState.value.data.activeTimer
        if (currentTimer.taskId == taskId) return
        if (currentTimer.hasUnfinishedProgress) {
            _uiState.update {
                it.copy(pendingSessionAction = PendingSessionAction.SwitchTask(taskId, autoStart = false))
            }
            return
        }
        commitData { data ->
            data.copy(activeTimer = data.activeTimer.copy(taskId = taskId))
        }
    }

    fun selectFocusMode(mode: FocusMode) {
        val currentTimer = _uiState.value.data.activeTimer
        if (currentTimer.mode == mode) return
        if (currentTimer.hasUnfinishedProgress) {
            _uiState.update {
                it.copy(pendingSessionAction = PendingSessionAction.SwitchMode(mode))
            }
            return
        }
        commitData { data ->
            data.copy(activeTimer = data.activeTimer.copy(mode = mode))
        }
    }

    fun setCustomFocusMinutes(minutes: Int) {
        val safe = minutes.coerceIn(0, 5999)
        val currentTimer = _uiState.value.data.activeTimer
        if (currentTimer.hasUnfinishedProgress && currentTimer.mode == FocusMode.CUSTOM) return
        commitData { data ->
            data.copy(
                activeTimer = data.activeTimer.copy(
                    customMinutes = safe,
                    customSeconds = 0
                )
            )
        }
    }

    fun setCustomFocusDuration(hours: Int, minutes: Int, seconds: Int) {
        val currentTimer = _uiState.value.data.activeTimer
        if (currentTimer.hasUnfinishedProgress && currentTimer.mode == FocusMode.CUSTOM) return
        val safeHours = hours.coerceIn(0, 99)
        val safeMinutes = minutes.coerceIn(0, 59)
        val safeSeconds = seconds.coerceIn(0, 59)
        val totalMinutes = safeHours * 60 + safeMinutes
        if (currentTimer.customMinutes == totalMinutes && currentTimer.customSeconds == safeSeconds) return
        commitData { data ->
            data.copy(
                activeTimer = data.activeTimer.copy(
                    customMinutes = totalMinutes,
                    customSeconds = safeSeconds
                )
            )
        }
    }

    fun confirmPendingSessionReplacement(saveElapsedBeforeSwitch: Boolean) {
        val pending = _uiState.value.pendingSessionAction ?: return
        val now = clock.nowWallMs()
        _nowWallMs.value = now
        stopTickerLoop()
        commitData(pendingAction = null) { data ->
            var workingData = data
            if (saveElapsedBeforeSwitch) {
                val expandedTask = data.activeTimer.taskId?.let { findExpandedOrStoredTask(data.tasks, it) }
                val (finishedTimer, record) = TimerEngine.finish(
                    timer = data.activeTimer,
                    nowWallMs = now,
                    tasks = listOfNotNull(expandedTask) + data.tasks,
                    newSessionId = "sess_${UUID.randomUUID()}",
                    dateIso = clock.today().toIsoString()
                )
                workingData = data.copy(
                    sessions = if (record != null) data.sessions + record else data.sessions,
                    activeTimer = finishedTimer
                )
            } else {
                workingData = data.copy(activeTimer = TimerEngine.reset(data.activeTimer))
            }

            val nextTimer = when (pending) {
                is PendingSessionAction.SwitchTask -> {
                    val base = workingData.activeTimer.copy(
                        taskId = pending.newTaskId,
                        mode = if (workingData.activeTimer.mode.isBreak) FocusMode.POMODORO else workingData.activeTimer.mode
                    )
                    if (pending.autoStart) TimerEngine.startOrResume(base, now, pending.newTaskId) else base
                }
                is PendingSessionAction.SwitchMode -> {
                    workingData.activeTimer.copy(mode = pending.newMode)
                }
            }
            workingData.copy(activeTimer = nextTimer)
        }
        if (_uiState.value.data.activeTimer.status == FocusTimerStatus.RUNNING) {
            startTickerLoop()
        }
    }

    fun dismissPendingSessionReplacement() {
        _uiState.update { it.copy(pendingSessionAction = null) }
    }

    fun toggleTimerPlayPause() {
        val now = clock.nowWallMs()
        _nowWallMs.value = now
        val currentStatus = _uiState.value.data.activeTimer.status
        when (currentStatus) {
            FocusTimerStatus.RUNNING -> {
                stopTickerLoop()
                commitData { data ->
                    data.copy(activeTimer = TimerEngine.pause(data.activeTimer, now))
                }
            }
            FocusTimerStatus.IDLE, FocusTimerStatus.PAUSED -> {
                val active = _uiState.value.data.activeTimer
                if (currentStatus == FocusTimerStatus.IDLE && !active.canStart) {
                    return
                }
                commitData { data ->
                    val defaultTaskId = data.activeTimer.taskId ?: RecurrenceEngine.expandForDate(data.tasks, clock.today())
                        .filter { !it.isCompleted }
                        .minByOrNull { it.startMinute }
                        ?.id
                    val nextTaskId = if (data.activeTimer.mode.isBreak) data.activeTimer.taskId else defaultTaskId
                    data.copy(
                        activeTimer = TimerEngine.startOrResume(data.activeTimer, now, nextTaskId)
                    )
                }
                startTickerLoop()
            }
        }
    }

    fun resetTimer() {
        val now = clock.nowWallMs()
        _nowWallMs.value = now
        stopTickerLoop()
        commitData { data ->
            data.copy(activeTimer = TimerEngine.reset(data.activeTimer))
        }
    }

    /**
     * Finishes the focus session without automatically marking the underlying task complete.
     */
    fun finishFocusSession() {
        val now = clock.nowWallMs()
        finishTimerInternal(now)
    }

    private fun finishTimerInternal(now: Long) {
        stopTickerLoop()
        _nowWallMs.value = now
        val active = _uiState.value.data.activeTimer
        if (active.status == FocusTimerStatus.IDLE && active.accumulatedActiveMs <= 0L) return

        val expandedTask = active.taskId?.let { findExpandedOrStoredTask(_uiState.value.data.tasks, it) }
        val (nextTimer, record) = TimerEngine.finish(
            timer = active,
            nowWallMs = now,
            tasks = listOfNotNull(expandedTask) + _uiState.value.data.tasks,
            newSessionId = "sess_${UUID.randomUUID()}",
            dateIso = clock.dateAt(now).toIsoString()
        )
        val banner = when {
            active.mode.isBreak -> "Break finished"
            record != null -> "Focus session saved (${DoinCalculators.formatDurationCompact((record.durationMs / 60_000L).toInt().coerceAtLeast(1))})"
            else -> "Session ended"
        }
        commitData(bannerMessage = banner) { data ->
            data.copy(
                sessions = if (record != null) data.sessions + record else data.sessions,
                activeTimer = nextTimer
            )
        }
    }

    /**
     * Used by Now Doing "Complete" CTA: finishes the active session (saving non-break tracked time)
     * AND marks the active task completed.
     */
    fun completeActiveTaskAndSession() {
        val now = clock.nowWallMs()
        _nowWallMs.value = now
        stopTickerLoop()
        val active = _uiState.value.data.activeTimer
        val activeTaskId = active.taskId
        val expandedForTimer = activeTaskId?.let { findExpandedOrStoredTask(_uiState.value.data.tasks, it) }
        val (nextTimer, record) = TimerEngine.finish(
            timer = active,
            nowWallMs = now,
            tasks = listOfNotNull(expandedForTimer) + _uiState.value.data.tasks,
            newSessionId = "sess_${UUID.randomUUID()}",
            dateIso = clock.today().toIsoString()
        )
        commitData(bannerMessage = "Task completed") { data ->
            val updatedTasks = if (activeTaskId != null) {
                val target = findExpandedOrStoredTask(data.tasks, activeTaskId)
                if (target?.seriesId != null && data.tasks.none { it.id == activeTaskId && !it.recurrence.isRepeating }) {
                    val sId = target.seriesId
                    val occIso = target.effectiveOccurrenceDateIso
                    data.tasks.map { item ->
                        if ((item.seriesId == sId || item.id == sId) && item.recurrence.isRepeating) {
                            item.copy(
                                completedDates = item.completedDates + occIso,
                                isCompleted = if (occIso == item.dateIso) true else item.isCompleted
                            )
                        } else item
                    }
                } else {
                    data.tasks.map { if (it.id == activeTaskId) it.copy(isCompleted = true) else it }
                }
            } else {
                data.tasks
            }
            data.copy(
                tasks = updatedTasks,
                sessions = if (record != null) data.sessions + record else data.sessions,
                activeTimer = nextTimer
            )
        }
    }

    // ---- Profile, Goals & Preferences ----

    fun updateProfileIdentity(displayName: String, subtitle: String) {
        commitData(bannerMessage = "Profile updated") { data ->
            data.copy(
                profile = data.profile.copy(
                    displayName = displayName.trim(),
                    subtitle = subtitle.trim().ifEmpty { "Local workspace" }
                )
            )
        }
    }

    fun updateScheduleAndGoal(focusGoalMinutes: Int, wakeUpMinute: Int, sleepMinute: Int) {
        commitData(bannerMessage = "Goals updated") { data ->
            data.copy(
                profile = data.profile.copy(
                    focusGoalMinutes = focusGoalMinutes.coerceIn(30, 12 * 60),
                    wakeUpMinute = wakeUpMinute.coerceIn(0, 23 * 60 + 59),
                    sleepMinute = sleepMinute.coerceIn(0, 23 * 60 + 59)
                )
            )
        }
    }

    fun togglePersonalGoal(goal: String) {
        commitData { data ->
            val current = data.profile.selectedGoals
            val next = if (goal in current) current - goal else current + goal
            data.copy(profile = data.profile.copy(selectedGoals = next))
        }
    }

    fun addCategory(name: String, colorHex: Long) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val newCat = TaskCategory(
            id = "cat_${UUID.randomUUID()}",
            name = clean,
            colorHex = colorHex
        )
        commitData(bannerMessage = "Added category \"$clean\"") { data ->
            data.copy(categories = data.categories + newCat)
        }
    }

    fun deleteCategory(categoryId: String) {
        if (_uiState.value.data.categories.size <= 1) return
        val fallbackId = _uiState.value.data.categories.first { it.id != categoryId }.id
        commitData(bannerMessage = "Category removed") { data ->
            data.copy(
                categories = data.categories.filterNot { it.id == categoryId },
                tasks = data.tasks.map {
                    if (it.categoryId == categoryId) it.copy(categoryId = fallbackId) else it
                }
            )
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        commitData { data ->
            data.copy(preferences = data.preferences.copy(notificationsEnabled = enabled))
        }
    }

    fun setDarkModeEnabled(enabled: Boolean) {
        commitData { data ->
            data.copy(preferences = data.preferences.copy(darkMode = enabled))
        }
    }

    fun pauseForAccountChange() {
        if (_uiState.value.data.activeTimer.status == FocusTimerStatus.RUNNING) toggleTimerPlayPause()
    }

    override fun onCleared() {
        stopTickerLoop()
        if (FocusAlarm.live.get() === this) FocusAlarm.live.clear()
        account?.close()
        super.onCleared()
    }

    class Factory(
        private val store: DoinStore,
        private val clock: DoinClock = SystemDoinClock,
        private val alarm: FocusAlarm? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DoinViewModel(store = store, clock = clock, alarm = alarm) as T
        }
    }
}
