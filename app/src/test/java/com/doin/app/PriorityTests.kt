package com.doin.app

import android.app.Application
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import com.doin.app.viewmodel.DoinClock
import com.doin.app.data.InMemoryDoinStore
import com.doin.app.data.StateJson
import com.doin.app.domain.RecurrenceEngine
import com.doin.app.model.DoinDate
import com.doin.app.model.DoinPersistentState
import com.doin.app.model.RecurrenceEditScope
import com.doin.app.model.RecurrenceFrequency
import com.doin.app.model.RecurrenceRule
import com.doin.app.model.RoutineTemplate
import com.doin.app.model.TaskBlock
import com.doin.app.model.TaskCategory
import com.doin.app.model.TaskPriority
import com.doin.app.model.TaskSortMode
import com.doin.app.model.TemplateBlockSpec
import com.doin.app.ui.components.TaskEditorInitial
import com.doin.app.ui.components.TaskEditorSheet
import com.doin.app.ui.screens.HomeScreen
import com.doin.app.ui.screens.PlannerScreen
import com.doin.app.ui.theme.DOINTheme
import com.doin.app.viewmodel.DoinUiState
import com.doin.app.viewmodel.DoinViewModel
import com.doin.app.widgets.DoinWidgets
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PriorityTests {

    @get:Rule
    val composeRule = createComposeRule()

    private val baseDate = DoinDate(2026, 12, 18)

    private val fakeClock = object : DoinClock {
        var date = baseDate
        var wall = 1_797_584_400_000L
        override fun today(): DoinDate = date
        override fun nowWallMs(): Long = wall
        override fun dateAt(wallMs: Long): DoinDate = date
        override fun currentHourOfDay(): Int = 9
        override fun currentMinuteOfDay(): Int = 9 * 60
    }

    @Before
    fun setUp() {
        DoinWidgets.disableUpdateForTests = true
    }

    @After
    fun tearDown() {
        DoinWidgets.disableUpdateForTests = false
    }

    private fun createViewModel(initial: DoinPersistentState = DoinPersistentState()): DoinViewModel {
        return DoinViewModel(
            store = InMemoryDoinStore(initial),
            clock = fakeClock,
            autoTickEnabled = false
        )
    }

    @Test
    fun priorityLevels_defaultToNone_andRoundTripInStateJson() {
        val defaultTask = TaskBlock(
            id = "t1",
            title = "Default task",
            dateIso = baseDate.toIsoString(),
            startMinute = 9 * 60,
            endMinute = 10 * 60,
            categoryId = "study"
        )
        assertEquals(TaskPriority.NONE, defaultTask.priority)

        val tasks = listOf(
            defaultTask,
            defaultTask.copy(id = "t2", title = "High task", priority = TaskPriority.HIGH),
            defaultTask.copy(id = "t3", title = "Med task", priority = TaskPriority.MEDIUM),
            defaultTask.copy(id = "t4", title = "Low task", priority = TaskPriority.LOW)
        )
        val template = RoutineTemplate(
            id = "tpl1",
            name = "Priority Routine",
            blocks = listOf(
                TemplateBlockSpec(
                    title = "Deep Work",
                    startMinute = 8 * 60,
                    endMinute = 9 * 60,
                    categoryId = "work",
                    priority = TaskPriority.HIGH
                )
            )
        )
        val encoded = StateJson.encode(
            DoinPersistentState(tasks = tasks, templates = listOf(template))
        )
        val decoded = StateJson.decode(encoded)
        assertNotNull(decoded)
        assertEquals(TaskPriority.NONE, decoded!!.tasks[0].priority)
        assertEquals(TaskPriority.HIGH, decoded.tasks[1].priority)
        assertEquals(TaskPriority.MEDIUM, decoded.tasks[2].priority)
        assertEquals(TaskPriority.LOW, decoded.tasks[3].priority)
        assertEquals(TaskPriority.HIGH, decoded.templates.first().blocks.first().priority)
    }

    @Test
    fun stateJson_backwardCompatible_whenPriorityMissing() {
        val legacyJson = """
            {
              "tasks": [
                {
                  "id": "legacy1",
                  "title": "Legacy Task",
                  "dateIso": "2026-12-18",
                  "startMinute": 540,
                  "endMinute": 600,
                  "categoryId": "study",
                  "isCompleted": false,
                  "isRecurring": false
                }
              ],
              "templates": [
                {
                  "id": "tpl_legacy",
                  "name": "Legacy Template",
                  "blocks": [
                    {
                      "title": "Block",
                      "startMinute": 600,
                      "endMinute": 660,
                      "categoryId": "work"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val decoded = StateJson.decode(legacyJson)
        assertNotNull(decoded)
        assertEquals(TaskPriority.NONE, decoded!!.tasks.first().priority)
        assertEquals(TaskPriority.NONE, decoded.templates.first().blocks.first().priority)
    }

    @Test
    fun viewModel_sortAndFilterState_defaultsChronological_andUpdates() {
        val vm = createViewModel()
        assertEquals(TaskSortMode.CHRONOLOGICAL, vm.uiState.value.taskSortMode)
        assertEquals(null, vm.uiState.value.priorityFilter)

        vm.setTaskSortMode(TaskSortMode.PRIORITY)
        assertEquals(TaskSortMode.PRIORITY, vm.uiState.value.taskSortMode)

        vm.setPriorityFilter(TaskPriority.HIGH)
        assertEquals(TaskPriority.HIGH, vm.uiState.value.priorityFilter)

        vm.setPriorityFilter(null)
        assertEquals(null, vm.uiState.value.priorityFilter)
    }

    @Test
    fun recurringTaskPriority_isolatedPerOccurrence_andUpdatedAcrossSeries() {
        val vm = createViewModel()
        val seriesMaster = vm.addTask(
            title = "Daily Study",
            date = baseDate,
            startMinute = 9 * 60,
            endMinute = 10 * 60,
            categoryId = "study",
            isRecurring = true,
            recurrence = RecurrenceRule(frequency = RecurrenceFrequency.DAILY),
            priority = TaskPriority.MEDIUM
        )!!

        val day1Iso = baseDate.toIsoString()
        val day2Iso = baseDate.plusDays(1).toIsoString()
        val occ1 = RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, baseDate).first()
        val occ2 = RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, baseDate.plusDays(1)).first()
        assertEquals(TaskPriority.MEDIUM, occ1.priority)
        assertEquals(TaskPriority.MEDIUM, occ2.priority)

        // Override only occurrence 1 to HIGH
        vm.updateTask(occ1.copy(priority = TaskPriority.HIGH), RecurrenceEditScope.THIS_OCCURRENCE)
        val occ1After = RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, baseDate).first()
        val occ2After = RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, baseDate.plusDays(1)).first()
        assertEquals(day1Iso, occ1After.dateIso)
        assertEquals(day2Iso, occ2After.dateIso)
        assertEquals(TaskPriority.HIGH, occ1After.priority)
        assertEquals(TaskPriority.MEDIUM, occ2After.priority)

        // Update entire series to LOW -> series master becomes LOW
        vm.updateTask(seriesMaster.copy(priority = TaskPriority.LOW), RecurrenceEditScope.ENTIRE_SERIES)
        val occ2SeriesAfter = RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, baseDate.plusDays(1)).first()
        assertEquals(TaskPriority.LOW, occ2SeriesAfter.priority)
    }

    @Test
    fun copyDayAndTemplates_preserveTaskPriority() {
        val vm = createViewModel()
        vm.addTask(
            title = "Critical Review",
            date = baseDate,
            startMinute = 10 * 60,
            endMinute = 11 * 60,
            categoryId = "work",
            priority = TaskPriority.HIGH
        )
        val targetDate = baseDate.plusDays(2)
        vm.copyDayTasks(fromDate = baseDate, toDate = targetDate, replaceExisting = true)
        val copied = vm.uiState.value.data.tasks.first { it.dateIso == targetDate.toIsoString() }
        assertEquals(TaskPriority.HIGH, copied.priority)

        vm.saveDayAsTemplate("High Prio Day", baseDate)
        val savedTemplate = vm.uiState.value.data.templates.last()
        assertEquals(TaskPriority.HIGH, savedTemplate.blocks.first().priority)

        val templateTarget = baseDate.plusDays(3)
        vm.applyRoutineTemplate(savedTemplate.id, templateTarget, replaceExisting = true)
        val applied = vm.uiState.value.data.tasks.first { it.dateIso == templateTarget.toIsoString() }
        assertEquals(TaskPriority.HIGH, applied.priority)
    }

    @Test
    fun taskEditorSheet_selectsPriority_andPassesToOnSaveNew_lightMode() {
        var savedPriority: TaskPriority? = null
        composeRule.setContent {
            DOINTheme(darkTheme = false) {
                TaskEditorSheet(
                    initial = TaskEditorInitial(initialDate = baseDate),
                    categories = TaskCategory.DEFAULT_CATEGORIES,
                    use24Hour = true,
                    onDismiss = {},
                    onSaveNew = { _, _, _, _, _, _, _, _, priority -> savedPriority = priority },
                    onSaveEdit = { _, _ -> },
                    onToggleComplete = {},
                    onDelete = { _, _ -> }
                )
            }
        }

        composeRule.onNodeWithText("Task title").performTextInput("Exam Prep")
        composeRule.onNodeWithText("High Priority").performScrollTo().performClick()
        composeRule.onNodeWithText("Save Task").performScrollTo().performClick()
        assertEquals(TaskPriority.HIGH, savedPriority)
    }

    @Test
    fun homeScreen_displaysPriorityBadges_andSupportsSortAndFilter() {
        val tasks = listOf(
            TaskBlock(
                id = "t_low",
                title = "Low Morning Task",
                dateIso = baseDate.toIsoString(),
                startMinute = 8 * 60,
                endMinute = 9 * 60,
                categoryId = "health",
                priority = TaskPriority.LOW
            ),
            TaskBlock(
                id = "t_high",
                title = "High Afternoon Task",
                dateIso = baseDate.toIsoString(),
                startMinute = 14 * 60,
                endMinute = 15 * 60,
                categoryId = "study",
                priority = TaskPriority.HIGH
            )
        )
        val vm = createViewModel(DoinPersistentState(tasks = tasks))
        composeRule.setContent {
            DOINTheme(darkTheme = true) {
                val collected by vm.uiState.collectAsState()
                val uiState = collected.copy(
                    selectedDate = baseDate,
                    today = baseDate
                )
                HomeScreen(
                    state = uiState,
                    nowWallMsFlow = MutableStateFlow(1_797_584_400_000L),
                    use24Hour = true,
                    onSelectDate = {},
                    onOpenNotifications = {},
                    onOpenProfile = {},
                    onOpenFullPlanner = {},
                    onOpenFocus = {},
                    onTogglePlayPause = {},
                    onCompleteActiveTask = {},
                    onStartTaskFocus = {},
                    onToggleTaskCompleted = {},
                    onSetTaskSortMode = vm::setTaskSortMode,
                    onSetPriorityFilter = vm::setPriorityFilter,
                    onEditTask = {},
                    onAddTaskClick = {}
                )
            }
        }

        val verticalList = hasScrollToIndexAction() and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        composeRule.onNode(verticalList).performSemanticsAction(SemanticsActions.ScrollToIndex) { it.invoke(5) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sort: Time").assertIsDisplayed()
        composeRule.onNodeWithText("Low Morning Task").assertIsDisplayed()
        composeRule.onNodeWithText("High Afternoon Task").assertIsDisplayed()
    }

    @Test
    fun plannerScreen_displaysPriorityBadge_andFilterEmptyState() {
        val tasks = listOf(
            TaskBlock(
                id = "p1",
                title = "Urgent Milestone",
                dateIso = baseDate.toIsoString(),
                startMinute = 10 * 60,
                endMinute = 11 * 60,
                categoryId = "work",
                priority = TaskPriority.HIGH
            )
        )
        val state = DoinUiState(
            data = DoinPersistentState(tasks = tasks),
            selectedDate = baseDate,
            today = baseDate,
            taskSortMode = TaskSortMode.PRIORITY,
            priorityFilter = TaskPriority.LOW
        )
        composeRule.setContent {
            DOINTheme(darkTheme = true) {
                PlannerScreen(
                    state = state,
                    use24Hour = true,
                    onSelectDate = {},
                    onSelectMode = {},
                    onOpenCopyDay = {},
                    onOpenTemplates = {},
                    onEditTask = {},
                    onAddTaskAtSlot = { _, _ -> },
                    onRescheduleTaskByMinutes = { _, _ -> },
                    onOpenRescheduleSheet = {}
                )
            }
        }

        composeRule.onNodeWithText("Sort: Priority").assertIsDisplayed()
        composeRule.onNodeWithText("No Low Priority blocks").assertIsDisplayed()
        composeRule.onNodeWithText("Show all blocks").assertIsDisplayed()
    }
}
