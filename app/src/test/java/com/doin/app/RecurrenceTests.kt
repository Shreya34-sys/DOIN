package com.doin.app

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import com.doin.app.model.RecurrenceEndType
import com.doin.app.model.RecurrenceFrequency
import com.doin.app.model.RecurrenceRule
import com.doin.app.model.TaskBlock
import com.doin.app.model.TaskCategory
import com.doin.app.ui.components.TaskEditorInitial
import com.doin.app.ui.components.TaskEditorSheet
import com.doin.app.ui.theme.DOINTheme
import com.doin.app.viewmodel.DoinClock
import com.doin.app.viewmodel.DoinViewModel
import com.doin.app.widgets.DoinWidgets
import com.doin.app.widgets.WidgetDataGateway
import com.doin.app.widgets.WidgetSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class RecurrenceTests {

    @get:Rule
    val compose = createComposeRule()

    private val app: Application get() = RuntimeEnvironment.getApplication()

    private val fakeClock = object : DoinClock {
        var date = DoinDate(2026, 12, 21) // Monday
        var wall = 1_797_850_000_000L
        override fun today(): DoinDate = date
        override fun nowWallMs(): Long = wall
        override fun dateAt(wallMs: Long): DoinDate = date
        override fun currentHourOfDay(): Int = 8
        override fun currentMinuteOfDay(): Int = 8 * 60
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
    fun recurrenceEngine_expandsAllFrequenciesAndEndConditions() {
        val mon = DoinDate(2026, 12, 21) // Monday
        val sun = DoinDate(2026, 12, 27) // Sunday

        fun master(id: String, rule: RecurrenceRule, anchor: DoinDate = mon) = TaskBlock(
            id = id,
            title = id,
            dateIso = anchor.toIsoString(),
            startMinute = 9 * 60,
            endMinute = 10 * 60,
            categoryId = "study",
            isRecurring = rule.isRepeating,
            seriesId = if (rule.isRepeating) id else null,
            recurrence = rule
        )

        // NONE
        assertEquals(1, RecurrenceEngine.expandForRange(listOf(master("none", RecurrenceRule())), mon, sun).size)

        // DAILY
        assertEquals(7, RecurrenceEngine.expandForRange(listOf(master("daily", RecurrenceRule(RecurrenceFrequency.DAILY))), mon, sun).size)

        // WEEKLY
        assertEquals(2, RecurrenceEngine.expandForRange(listOf(master("weekly", RecurrenceRule(RecurrenceFrequency.WEEKLY))), mon, mon.plusDays(10)).size)

        // WEEKDAYS (Mon..Sun has 5 weekdays)
        assertEquals(5, RecurrenceEngine.expandForRange(listOf(master("wd", RecurrenceRule(RecurrenceFrequency.WEEKDAYS))), mon, sun).size)

        // WEEKENDS (Mon..Sun has 2 weekend days)
        assertEquals(2, RecurrenceEngine.expandForRange(listOf(master("we", RecurrenceRule(RecurrenceFrequency.WEEKENDS))), mon, sun).size)

        // CUSTOM: every 2 weeks on Mon & Wed across 3 weeks -> Week 1 (2) + Week 3 (2) = 4
        val customRule = RecurrenceRule(
            frequency = RecurrenceFrequency.CUSTOM,
            interval = 2,
            daysOfWeek = setOf(1, 3)
        )
        assertEquals(4, RecurrenceEngine.expandForRange(listOf(master("cust", customRule)), mon, mon.plusDays(20)).size)

        // ON_DATE end condition
        val onDateRule = RecurrenceRule(
            frequency = RecurrenceFrequency.DAILY,
            endType = RecurrenceEndType.ON_DATE,
            endDateIso = mon.plusDays(2).toIsoString()
        )
        assertEquals(3, RecurrenceEngine.expandForRange(listOf(master("endDate", onDateRule)), mon, sun).size)

        // AFTER_COUNT end condition
        val afterCountRule = RecurrenceRule(
            frequency = RecurrenceFrequency.DAILY,
            endType = RecurrenceEndType.AFTER_COUNT,
            endCount = 4
        )
        assertEquals(4, RecurrenceEngine.expandForRange(listOf(master("endCount", afterCountRule)), mon, sun).size)
    }

    @Test
    fun recurrenceEngine_handlesMonthBoundariesAndLeapYears() {
        val jan31 = DoinDate(2024, 1, 31) // 2024 is a leap year
        val monthly = TaskBlock(
            id = "m1",
            title = "Monthly Bill",
            dateIso = jan31.toIsoString(),
            startMinute = 10 * 60,
            endMinute = 10 * 60 + 30,
            categoryId = "work",
            isRecurring = true,
            seriesId = "m1",
            recurrence = RecurrenceRule(RecurrenceFrequency.MONTHLY)
        )

        val expandedLeap = RecurrenceEngine.expandForRange(listOf(monthly), jan31, DoinDate(2024, 4, 30))
        assertEquals(
            listOf("2024-01-31", "2024-02-29", "2024-03-31", "2024-04-30"),
            expandedLeap.map { it.dateIso }
        )

        val jan31NonLeap = DoinDate(2025, 1, 31)
        val nonLeap = monthly.copy(dateIso = jan31NonLeap.toIsoString())
        val expandedNonLeap = RecurrenceEngine.expandForRange(listOf(nonLeap), jan31NonLeap, DoinDate(2025, 3, 31))
        assertEquals(
            listOf("2025-01-31", "2025-02-28", "2025-03-31"),
            expandedNonLeap.map { it.dateIso }
        )
    }

    @Test
    fun viewModel_supportsIndependentCompletionSkipEditScopesAndDeleteScopes() {
        val store = InMemoryDoinStore()
        val vm = DoinViewModel(store, clock = fakeClock, autoTickEnabled = false)
        val day1 = DoinDate(2026, 12, 21)
        val day2 = day1.plusDays(1)
        val day3 = day1.plusDays(2)

        val created = vm.addTask(
            title = "Daily Reading",
            date = day1,
            startMinute = 8 * 60,
            endMinute = 8 * 60 + 30,
            categoryId = "growth",
            isRecurring = true,
            recurrence = RecurrenceRule(RecurrenceFrequency.DAILY)
        )!!

        // Independent completion on day2
        val day2Occ = RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day2).single()
        vm.toggleTaskCompleted(day2Occ.id)

        val day1After = RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day1).single()
        val day2After = RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day2).single()
        val day3After = RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day3).single()
        assertFalse(day1After.isCompleted)
        assertTrue(day2After.isCompleted)
        assertFalse(day3After.isCompleted)

        // Edit ONLY day2 occurrence
        vm.updateTask(day2After.copy(title = "Special Reading"), RecurrenceEditScope.THIS_OCCURRENCE)
        assertEquals("Daily Reading", RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day1).single().title)
        assertEquals("Special Reading", RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day2).single().title)
        assertEquals("Daily Reading", RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day3).single().title)

        // Skip day3 occurrence
        vm.skipTaskOccurrence(day3After.id)
        assertTrue(RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day3).isEmpty())

        // Edit THIS_AND_FUTURE starting day4
        val day4 = day1.plusDays(3)
        val day4Occ = RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day4).single()
        vm.updateTask(day4Occ.copy(title = "Evening Reading"), RecurrenceEditScope.THIS_AND_FUTURE)
        assertEquals("Daily Reading", RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day1).single().title)
        assertEquals("Evening Reading", RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day4).single().title)
        assertEquals("Evening Reading", RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day4.plusDays(1)).single().title)

        // Edit ENTIRE_SERIES on day1
        val day1Curr = RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day1).single()
        vm.updateTask(day1Curr.copy(title = "Morning Reading"), RecurrenceEditScope.ENTIRE_SERIES)
        assertEquals("Morning Reading", RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day1).single().title)
        assertEquals("Morning Reading", RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day2).single().title)

        // Delete ENTIRE_SERIES
        vm.deleteTask(created.id, RecurrenceEditScope.ENTIRE_SERIES)
        assertTrue(RecurrenceEngine.expandForDate(vm.uiState.value.data.tasks, day1).isEmpty())
    }

    @Test
    fun persistenceSyncInsightsAndWidgets_workWithRecurringTasks() = runBlocking {
        // Legacy backward compatibility: task without recurrence JSON keys decodes cleanly
        val legacyStore = SharedPreferencesDoinStore(app)
        app.getSharedPreferences("doin_app_store", Context.MODE_PRIVATE).edit()
            .putString(
                "persistent_state_v1",
                """{"tasks":[{"id":"leg1","title":"Legacy","dateIso":"2026-12-21","startMinute":540,"endMinute":600,"categoryId":"study"}]}"""
            )
            .apply()
        val decodedLegacy = legacyStore.load()
        assertEquals(1, decodedLegacy.tasks.size)
        assertEquals(RecurrenceFrequency.NONE, decodedLegacy.tasks.single().recurrence.frequency)

        // Enable guest mode and save a daily recurring task
        app.getSharedPreferences("doin_auth_route", Context.MODE_PRIVATE).edit().putBoolean("offline", true).apply()
        val recTask = TaskBlock(
            id = "rec_sync_1",
            title = "Standup",
            dateIso = "2026-12-20",
            startMinute = 9 * 60,
            endMinute = 9 * 60 + 30,
            categoryId = "work",
            isRecurring = true,
            seriesId = "rec_sync_1",
            recurrence = RecurrenceRule(RecurrenceFrequency.DAILY),
            completedDates = setOf("2026-12-20", "2026-12-21")
        )
        legacyStore.save(DoinPersistentState(tasks = listOf(recTask)))
        val reloaded = legacyStore.load().tasks.single()
        assertEquals(RecurrenceFrequency.DAILY, reloaded.recurrence.frequency)
        assertEquals(setOf("2026-12-20", "2026-12-21"), reloaded.completedDates)

        // Insights includes recurring occurrences across days
        val report = DoinCalculators.computeInsightsReport(
            period = InsightsPeriod.WEEKLY,
            anchorDate = fakeClock.today(),
            today = fakeClock.today(),
            nowMinuteOfDay = 12 * 60,
            wakeUpMinute = 6 * 60 + 30,
            tasks = listOf(reloaded),
            sessions = emptyList(),
            categories = TaskCategory.DEFAULT_CATEGORIES,
            dailyGoalMinutes = 240
        )
        assertEquals(7, report.totalTasksCount)
        assertEquals(1, report.completedTasksCount)

        // Widget gateway sees today's recurring task and toggles completion without duplicating
        val snap = WidgetDataGateway.loadSnapshot(app, fakeClock) as WidgetSnapshot.Ready
        assertEquals(1, snap.todaysTasks.size)
        val todayOcc = snap.todaysTasks.single()
        assertTrue(todayOcc.isCompleted)
        WidgetDataGateway.toggleTaskCompleted(app, todayOcc.id, fakeClock)
        val afterWidget = WidgetDataGateway.loadSnapshot(app, fakeClock) as WidgetSnapshot.Ready
        assertEquals(0, afterWidget.dailyProgress.completedCount)

        // Deterministic occurrence ID prevents duplicate documents across AccountStore sync
        val accA = AccountStore(app, "syncA") { _, _ -> null }.also { it.attach {} }
        val accB = AccountStore(app, "syncB") { _, _ -> null }.also { it.attach {} }
        val occIdA = RecurrenceEngine.occurrenceId("rec_sync_1", "2026-12-21")
        val occIdB = RecurrenceEngine.occurrenceId("rec_sync_1", "2026-12-21")
        assertEquals(occIdA, occIdB)
        val docs = documents(DoinPersistentState(tasks = listOf(reloaded)))
        assertEquals(1, docs.keys.count { it.startsWith("tasks/") })
        accA.close()
        accB.close()
    }

    @Test
    fun taskEditorSheet_displaysRepeatAndEndsOptions() {
        var savedRule: RecurrenceRule? = null
        compose.setContent {
            DOINTheme(darkTheme = false, dynamicColor = false) {
                TaskEditorSheet(
                    initial = TaskEditorInitial(
                        initialDate = DoinDate(2026, 12, 21)
                    ),
                    categories = TaskCategory.DEFAULT_CATEGORIES,
                    use24Hour = true,
                    onDismiss = {},
                    onSaveNew = { _, _, _, _, _, _, rule, _, _ -> savedRule = rule },
                    onSaveEdit = { _, _ -> },
                    onToggleComplete = {},
                    onDelete = { _, _ -> }
                )
            }
        }

        compose.onNodeWithText("REPEAT").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Does not repeat").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Every day").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Weekdays").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Custom").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("ENDS").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("After count").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("After 10 occurrences").performScrollTo().assertIsDisplayed()
    }
}
