package com.doin.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import com.doin.app.data.AccountStore
import com.doin.app.data.InMemoryDoinStore
import com.doin.app.data.SharedPreferencesDoinStore
import com.doin.app.data.documents
import com.doin.app.domain.DoinCalculators
import com.doin.app.domain.RecurrenceEngine
import com.doin.app.model.DoinDate
import com.doin.app.model.DoinPersistentState
import com.doin.app.model.InsightsPeriod
import com.doin.app.model.RecurrenceEditScope
import com.doin.app.model.RecurrenceFrequency
import com.doin.app.model.RecurrenceRule
import com.doin.app.model.SubtaskItem
import com.doin.app.model.TaskBlock
import com.doin.app.model.TaskCategory
import com.doin.app.ui.components.TaskEditorInitial
import com.doin.app.ui.components.TaskEditorSheet
import com.doin.app.ui.screens.HomeScreen
import com.doin.app.ui.theme.DOINTheme
import com.doin.app.viewmodel.DoinClock
import com.doin.app.viewmodel.DoinUiState
import com.doin.app.viewmodel.DoinViewModel
import com.doin.app.widgets.DoinWidgets
import com.doin.app.widgets.WidgetDataGateway
import com.doin.app.widgets.WidgetSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SubtaskTests {

    @get:Rule
    val compose = createComposeRule()

    private val app: Application get() = RuntimeEnvironment.getApplication()

    private val fakeClock = object : DoinClock {
        var date = DoinDate(2026, 12, 21)
        var wall = 1_797_850_000_000L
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

    @Test
    fun subtaskCrudReorderProgressAndInsightsIsolation() {
        val store = InMemoryDoinStore()
        val vm = DoinViewModel(store, clock = fakeClock, autoTickEnabled = false)
        val today = fakeClock.today()

        val initialSubs = listOf(
            SubtaskItem("s1", "Read notes", false),
            SubtaskItem("s2", "Solve 10 problems", false),
            SubtaskItem("s3", "Review mistakes", false)
        )
        val task = vm.addTask(
            title = "GATE Prep",
            date = today,
            startMinute = 9 * 60,
            endMinute = 11 * 60,
            categoryId = "study",
            subtasks = initialSubs
        )!!

        // Toggle 2 of 3 subtasks -> 67%
        vm.toggleSubtaskCompleted(task.id, "s1")
        vm.toggleSubtaskCompleted(task.id, "s2")
        var current = vm.uiState.value.data.tasks.single()
        assertEquals(2, current.completedSubtasksCount)
        assertEquals(67, current.subtaskProgressPercent)
        assertTrue(current.hasIncompleteSubtasks)
        assertFalse(current.isCompleted)

        // Reorder s3 from index 2 to index 0
        vm.reorderSubtask(task.id, 2, 0)
        current = vm.uiState.value.data.tasks.single()
        assertEquals(listOf("s3", "s1", "s2"), current.subtasks.map { it.id })

        // Edit & delete a subtask via updateTask
        vm.updateTask(
            current.copy(
                subtasks = current.subtasks
                    .filterNot { it.id == "s3" }
                    .map { if (it.id == "s1") it.copy(title = "Read summary") else it }
            ),
            RecurrenceEditScope.THIS_OCCURRENCE
        )
        current = vm.uiState.value.data.tasks.single()
        assertEquals(2, current.subtasks.size)
        assertEquals("Read summary", current.subtasks.first().title)
        assertEquals(100, current.subtaskProgressPercent)

        // DailyProgress & Insights count only main tasks (1), never subtasks
        val progress = DoinCalculators.computeDailyProgress(today, today, listOf(current), emptyList())
        assertEquals(1, progress.totalCount)
        assertEquals(0, progress.completedCount)

        val report = DoinCalculators.computeInsightsReport(
            period = InsightsPeriod.DAILY,
            anchorDate = today,
            today = today,
            nowMinuteOfDay = 12 * 60,
            wakeUpMinute = 6 * 60 + 30,
            tasks = listOf(current),
            sessions = emptyList(),
            categories = TaskCategory.DEFAULT_CATEGORIES,
            dailyGoalMinutes = 240
        )
        assertEquals(1, report.totalTasksCount)
        assertEquals(0, report.completedTasksCount)
    }

    @Test
    fun recurringTaskSubtasks_haveIndependentCompletionPerOccurrence() {
        val store = InMemoryDoinStore()
        val vm = DoinViewModel(store, clock = fakeClock, autoTickEnabled = false)
        val day1 = DoinDate(2026, 12, 21)
        val day2 = day1.plusDays(1)
        val day3 = day1.plusDays(2)

        vm.addTask(
            title = "Morning Routine",
            date = day1,
            startMinute = 7 * 60,
            endMinute = 8 * 60,
            categoryId = "health",
            isRecurring = true,
            recurrence = RecurrenceRule(RecurrenceFrequency.DAILY),
            subtasks = listOf(
                SubtaskItem("sub_a", "Hydrate"),
                SubtaskItem("sub_b", "Stretch")
            )
        )

        val occDay1 = RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day1).single()
        val occDay2 = RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day2).single()

        vm.toggleSubtaskCompleted(occDay1.id, "sub_a")
        vm.toggleSubtaskCompleted(occDay2.id, "sub_b")

        val day1After = RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day1).single()
        val day2After = RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day2).single()
        val day3After = RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day3).single()

        assertTrue(day1After.subtasks.first { it.id == "sub_a" }.isCompleted)
        assertFalse(day1After.subtasks.first { it.id == "sub_b" }.isCompleted)

        assertFalse(day2After.subtasks.first { it.id == "sub_a" }.isCompleted)
        assertTrue(day2After.subtasks.first { it.id == "sub_b" }.isCompleted)

        assertFalse(day3After.subtasks.first { it.id == "sub_a" }.isCompleted)
        assertFalse(day3After.subtasks.first { it.id == "sub_b" }.isCompleted)
    }

    @Test
    fun copyDayTemplatesSyncPersistenceAndWidgets_preserveSubtasksSafely() = runBlocking {
        app.getSharedPreferences("doin_auth_route", Context.MODE_PRIVATE).edit().putBoolean("offline", true).apply()
        val store = SharedPreferencesDoinStore(app)
        val vm = DoinViewModel(store, clock = fakeClock, autoTickEnabled = false)
        val day1 = fakeClock.today()
        val day2 = day1.plusDays(1)

        val t = vm.addTask(
            title = "Project Build",
            date = day1,
            startMinute = 10 * 60,
            endMinute = 12 * 60,
            categoryId = "work",
            subtasks = listOf(
                SubtaskItem("s1", "Design", isCompleted = true),
                SubtaskItem("s2", "Implement", isCompleted = false)
            )
        )!!

        // Copy day resets subtask completion and creates distinct subtask IDs
        vm.copyDayTasks(day1, day2, replaceExisting = false)
        val copiedDay2 = vm.uiState.value.data.tasks.first { it.dateIso == day2.toIsoString() }
        assertEquals(2, copiedDay2.subtasks.size)
        assertTrue(copiedDay2.subtasks.none { it.isCompleted })
        assertNotEquals(t.subtasks.first().id, copiedDay2.subtasks.first().id)

        // Save as template & apply to day3 preserves subtasks
        vm.saveDayAsTemplate("Work Sprint", day1)
        val tpl = vm.uiState.value.data.templates.last()
        val day3 = day1.plusDays(2)
        vm.applyRoutineTemplate(tpl.id, day3, replaceExisting = false)
        val appliedDay3 = vm.uiState.value.data.tasks.first { it.dateIso == day3.toIsoString() }
        assertEquals(listOf("Design", "Implement"), appliedDay3.subtasks.map { it.title })
        assertTrue(appliedDay3.subtasks.none { it.isCompleted })

        // Persistence across restart
        val reloaded = SharedPreferencesDoinStore(app).load()
        assertEquals(2, reloaded.tasks.first { it.id == t.id }.subtasks.size)

        // Account isolation & Firestore document export
        val accA = AccountStore(app, "subA") { _, _ -> null }.also { it.attach {} }
        val accB = AccountStore(app, "subB") { _, _ -> null }.also { it.attach {} }
        accA.save(DoinPersistentState(tasks = listOf(t)))
        assertEquals(1, accA.load().tasks.size)
        assertTrue(accB.load().tasks.isEmpty())
        val docs = documents(accA.load())
        assertTrue(docs["tasks/${t.id}"]!!.contains("subtasks"))
        accA.close()
        accB.close()

        // Widget snapshot reads subtask counts
        val snap = WidgetDataGateway.loadSnapshot(app, fakeClock) as WidgetSnapshot.Ready
        val widgetTask = snap.todaysTasks.first { it.id == t.id }
        assertEquals(1, widgetTask.completedSubtasksCount)
        assertEquals(2, widgetTask.subtasks.size)
        assertEquals(50, widgetTask.subtaskProgressPercent)
    }

    @Test
    fun taskEditorSheet_addsSubtaskAndConfirmsParentCompletion() {
        var toggledParentId: String? = null
        val existing = TaskBlock(
            id = "e1",
            title = "Study OS",
            dateIso = "2026-12-21",
            startMinute = 9 * 60,
            endMinute = 10 * 60,
            categoryId = "study",
            subtasks = listOf(SubtaskItem("s1", "Chapters 1-2", isCompleted = false))
        )

        compose.setContent {
            DOINTheme(darkTheme = true, dynamicColor = false) {
                TaskEditorSheet(
                    initial = TaskEditorInitial(
                        existingTask = existing,
                        initialDate = DoinDate(2026, 12, 21)
                    ),
                    categories = TaskCategory.DEFAULT_CATEGORIES,
                    use24Hour = true,
                    onDismiss = {},
                    onSaveNew = { _, _, _, _, _, _, _, _, _ -> },
                    onSaveEdit = { _, _ -> },
                    onToggleComplete = { toggledParentId = it },
                    onDelete = { _, _ -> }
                )
            }
        }

        // Add a second subtask in editor
        compose.onNodeWithText("Add a subtask…").performScrollTo().performTextInput("Practice quiz")
        compose.onNodeWithContentDescription("Add subtask").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("0/2 · 0%").performScrollTo().assertIsDisplayed()

        // Tapping Mark Complete with incomplete subtasks opens confirmation dialog
        compose.onNodeWithText("Mark Complete").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Complete parent task?").assertIsDisplayed()
        compose.onNodeWithText("Complete Anyway").performClick()
        assertEquals("e1", toggledParentId)
    }

    @Test
    fun homeScreen_expandsAndTogglesSubtaskChecklist() {
        val store = InMemoryDoinStore(
            DoinPersistentState(
                tasks = listOf(
                    TaskBlock(
                        id = "h1",
                        title = "Backend API",
                        dateIso = fakeClock.today().toIsoString(),
                        startMinute = 10 * 60,
                        endMinute = 11 * 60,
                        categoryId = "coding",
                        subtasks = listOf(
                            SubtaskItem("hs1", "Write endpoints", isCompleted = true),
                            SubtaskItem("hs2", "Add tests", isCompleted = false)
                        )
                    )
                )
            )
        )
        val vm = DoinViewModel(store, clock = fakeClock, autoTickEnabled = false)

        compose.setContent {
            val vmState by vm.uiState.collectAsState()
            DOINTheme(darkTheme = false, dynamicColor = false) {
                val state = DoinUiState(
                    selectedDate = fakeClock.today(),
                    today = fakeClock.today(),
                    data = vmState.data
                )
                HomeScreen(
                    state = state,
                    nowWallMsFlow = MutableStateFlow(fakeClock.wall),
                    use24Hour = true,
                    onSelectDate = {},
                    onOpenNotifications = {},
                    onOpenProfile = {},
                    onOpenFullPlanner = {},
                    onOpenFocus = {},
                    onTogglePlayPause = {},
                    onCompleteActiveTask = {},
                    onStartTaskFocus = {},
                    onToggleTaskCompleted = vm::toggleTaskCompleted,
                    onToggleSubtaskCompleted = vm::toggleSubtaskCompleted,
                    onEditTask = {},
                    onAddTaskClick = {}
                )
            }
        }

        val verticalList = hasScrollToIndexAction() and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        compose.onNode(verticalList).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 5000f) }
        compose.waitForIdle()

        compose.onNodeWithText("1/2 · 50%").assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Add tests").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertTrue(vm.uiState.value.data.tasks.single().subtasks.all { it.isCompleted })
    }
}
