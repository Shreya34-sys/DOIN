package com.doin.app

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasText
import com.doin.app.data.AccountStore
import com.doin.app.data.InMemoryDoinStore
import com.doin.app.data.SharedPreferencesDoinStore
import com.doin.app.model.ActiveTimerState
import com.doin.app.model.DoinDate
import com.doin.app.model.DoinPersistentState
import com.doin.app.model.FocusMode
import com.doin.app.model.FocusTimerStatus
import com.doin.app.model.TaskBlock
import com.doin.app.model.UserPreferences
import com.doin.app.reminders.TaskReminders
import com.doin.app.ui.theme.DarkDoinPalette
import com.doin.app.ui.theme.LightDoinPalette
import com.doin.app.viewmodel.DoinClock
import com.doin.app.viewmodel.DoinViewModel
import com.doin.app.widgets.DailyProgressWidgetContent
import com.doin.app.widgets.DoinWidgets
import com.doin.app.widgets.FocusTimerWidgetContent
import com.doin.app.widgets.TodaysTasksWidgetContent
import com.doin.app.widgets.UpcomingTaskWidgetContent
import com.doin.app.widgets.WidgetDataGateway
import com.doin.app.widgets.WidgetProgressRing
import com.doin.app.widgets.WidgetSessionBridge
import com.doin.app.widgets.WidgetSnapshot
import com.doin.app.widgets.WidgetSystemReceiver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DoinWidgetsTests {

    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val fixedToday = DoinDate(2026, 12, 21)

    private val fakeClock = object : DoinClock {
        var wall = 1_797_850_000_000L
        override fun today(): DoinDate = fixedToday
        override fun nowWallMs(): Long = wall
        override fun dateAt(wallMs: Long): DoinDate = fixedToday
        override fun currentHourOfDay(): Int = 10
        override fun currentMinuteOfDay(): Int = 10 * 60
    }

    @Before
    fun setUp() {
        DoinWidgets.disableUpdateForTests = true
    }

    @After
    fun tearDown() {
        DoinWidgets.disableUpdateForTests = false
        WidgetSessionBridge.detach()
    }

    private fun sampleSnapshot(
        darkMode: Boolean = true,
        timer: ActiveTimerState = ActiveTimerState(),
        tasks: List<TaskBlock> = listOf(
            TaskBlock("t1", "Morning Workout", fixedToday.toIsoString(), 7 * 60, 7 * 60 + 45, "health", isCompleted = true),
            TaskBlock("t2", "DBMS Revision", fixedToday.toIsoString(), 11 * 60, 12 * 60 + 30, "study", isCompleted = false),
            TaskBlock("t3", "Coding Practice", fixedToday.toIsoString(), 14 * 60, 15 * 60, "coding", isCompleted = false)
        )
    ): WidgetSnapshot.Ready {
        return WidgetSnapshot.Ready(
            uid = null,
            data = DoinPersistentState(
                tasks = tasks,
                preferences = UserPreferences(darkMode = darkMode),
                activeTimer = timer
            ),
            today = fixedToday,
            nowWallMs = fakeClock.wall,
            nowMinuteOfDay = 10 * 60,
            use24Hour = true
        )
    }

    @Test
    fun todaysTasksWidget_rendersTasksAndCounts() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(310.dp, 180.dp))
        provideComposable {
            TodaysTasksWidgetContent(
                snapshot = sampleSnapshot(darkMode = true),
                size = DpSize(310.dp, 180.dp),
                context = app
            )
        }
        onNode(hasText("Today")).assertExists()
        onNode(hasText("1/3")).assertExists()
        onNode(hasText("Add")).assertExists()
        onNode(hasText("Morning Workout")).assertExists()
        onNode(hasText("DBMS Revision")).assertExists()
        onNode(hasContentDescription("Quick Add Task")).assertExists()
    }

    @Test
    fun todaysTasksWidget_rendersSignedOutState() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(310.dp, 180.dp))
        provideComposable {
            TodaysTasksWidgetContent(
                snapshot = WidgetSnapshot.SignedOut,
                size = DpSize(310.dp, 180.dp),
                context = app
            )
        }
        onNode(hasText("Open DOIN")).assertExists()
        onNode(hasText("DBMS Revision")).assertDoesNotExist()
    }

    @Test
    fun dailyProgressWidget_rendersCircularRingPercentageAndCounts() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(180.dp, 140.dp))
        val tasks = List(6) { idx ->
            TaskBlock("p_$idx", "Task $idx", fixedToday.toIsoString(), 480 + idx * 60, 520 + idx * 60, "study", isCompleted = idx < 4)
        }
        provideComposable {
            DailyProgressWidgetContent(
                snapshot = sampleSnapshot(darkMode = false, tasks = tasks),
                size = DpSize(180.dp, 140.dp),
                context = app
            )
        }
        onNode(hasText("67%")).assertExists()
        onNode(hasText("Done")).assertExists()
        onNode(hasText("4 / 6")).assertExists()
        onNode(hasContentDescription("67% complete")).assertExists()
    }

    @Test
    fun focusTimerWidget_rendersIdleState() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(180.dp, 140.dp))
        provideComposable {
            FocusTimerWidgetContent(
                snapshot = sampleSnapshot(timer = ActiveTimerState(status = FocusTimerStatus.IDLE, mode = FocusMode.POMODORO)),
                size = DpSize(180.dp, 140.dp),
                context = app
            )
        }
        onNode(hasText("25:00")).assertExists()
        onNode(hasText("Start")).assertExists()
    }

    @Test
    fun focusTimerWidget_rendersPausedState() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(180.dp, 140.dp))
        provideComposable {
            FocusTimerWidgetContent(
                snapshot = sampleSnapshot(
                    timer = ActiveTimerState(
                        status = FocusTimerStatus.PAUSED,
                        mode = FocusMode.POMODORO,
                        taskId = "t2",
                        accumulatedActiveMs = 60_000L
                    )
                ),
                size = DpSize(180.dp, 140.dp),
                context = app
            )
        }
        onNode(hasText("DBMS Revision")).assertExists()
        onNode(hasText("24:00")).assertExists()
        onNode(hasText("Resume")).assertExists()
        onNode(hasContentDescription("Stop focus session")).assertExists()
    }

    @Test
    fun focusTimerWidget_rendersZeroCustomState() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(180.dp, 140.dp))
        provideComposable {
            FocusTimerWidgetContent(
                snapshot = sampleSnapshot(
                    timer = ActiveTimerState(
                        status = FocusTimerStatus.IDLE,
                        mode = FocusMode.CUSTOM,
                        customMinutes = 0,
                        customSeconds = 0
                    )
                ),
                size = DpSize(180.dp, 140.dp),
                context = app
            )
        }
        onNode(hasText("00:00")).assertExists()
        onNode(hasText("Set time")).assertExists()
    }

    @Test
    fun upcomingTaskWidget_rendersNextTask() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(310.dp, 150.dp))
        provideComposable {
            UpcomingTaskWidgetContent(
                snapshot = sampleSnapshot(),
                size = DpSize(310.dp, 150.dp),
                context = app
            )
        }
        onNode(hasText("DBMS Revision")).assertExists()
        onNode(hasText("UP NEXT · STUDY")).assertExists()
        onNode(hasText("Start Focus")).assertExists()
    }

    @Test
    fun upcomingTaskWidget_rendersEmptyState() = runGlanceAppWidgetUnitTest {
        setAppWidgetSize(DpSize(310.dp, 150.dp))
        provideComposable {
            UpcomingTaskWidgetContent(
                snapshot = sampleSnapshot(tasks = emptyList()),
                size = DpSize(310.dp, 150.dp),
                context = app
            )
        }
        onNode(hasText("No upcoming tasks")).assertExists()
        onNode(hasText("Add Task")).assertExists()
    }

    @Test
    fun gateway_supportsOfflineGuestMutationsFocusAndSignedOutPrivacy() = runBlocking {
        // Logged out initially (offline = false, uid = null) -> SignedOut
        app.getSharedPreferences("doin_auth_route", Context.MODE_PRIVATE).edit().putBoolean("offline", false).apply()
        assertTrue(WidgetDataGateway.loadSnapshot(app, fakeClock) is WidgetSnapshot.SignedOut)

        // Enable offline guest mode with seeded task
        app.getSharedPreferences("doin_auth_route", Context.MODE_PRIVATE).edit().putBoolean("offline", true).apply()
        val guestStore = SharedPreferencesDoinStore(app)
        guestStore.save(
            DoinPersistentState(
                tasks = listOf(
                    TaskBlock("g1", "Guest Task", fixedToday.toIsoString(), 11 * 60, 12 * 60, "study")
                )
            )
        )

        val ready = WidgetDataGateway.loadSnapshot(app, fakeClock) as WidgetSnapshot.Ready
        assertEquals(1, ready.todaysTasks.size)
        assertEquals(0, ready.dailyProgress.completedCount)

        // Toggle completion from widget gateway
        WidgetDataGateway.toggleTaskCompleted(app, "g1", fakeClock)
        val afterToggle = WidgetDataGateway.loadSnapshot(app, fakeClock) as WidgetSnapshot.Ready
        assertEquals(1, afterToggle.dailyProgress.completedCount)
        assertEquals(100, afterToggle.dailyProgress.completionPercent)

        // Start, advance, and stop Focus from widget gateway
        val started = WidgetDataGateway.startTaskFocus(app, "g1", fakeClock)
        assertTrue(started)
        val runningSnap = WidgetDataGateway.loadSnapshot(app, fakeClock) as WidgetSnapshot.Ready
        assertEquals(FocusTimerStatus.RUNNING, runningSnap.data.activeTimer.status)
        assertEquals("g1", runningSnap.data.activeTimer.taskId)

        // Attempting to start another task while active must return false rather than overwriting
        assertFalse(WidgetDataGateway.startTaskFocus(app, "g2", fakeClock))

        fakeClock.wall += 120_000L
        WidgetDataGateway.stopFocusSession(app, fakeClock)
        val stoppedSnap = WidgetDataGateway.loadSnapshot(app, fakeClock) as WidgetSnapshot.Ready
        assertEquals(FocusTimerStatus.IDLE, stoppedSnap.data.activeTimer.status)
        assertEquals(1, stoppedSnap.data.sessions.size)
        assertEquals(120_000L, stoppedSnap.data.sessions.single().durationMs)

        // Signing out clears widget visibility immediately
        app.getSharedPreferences("doin_auth_route", Context.MODE_PRIVATE).edit().putBoolean("offline", false).apply()
        assertTrue(WidgetDataGateway.loadSnapshot(app, fakeClock) is WidgetSnapshot.SignedOut)
    }

    @Test
    fun widgetSessionBridge_isolatesAccountsAcrossSwitch() {
        val storeA = InMemoryDoinStore(
            DoinPersistentState(
                tasks = listOf(TaskBlock("a1", "Account A Task", fixedToday.toIsoString(), 600, 660, "work"))
            )
        )
        val vmA = DoinViewModel(storeA, clock = fakeClock, autoTickEnabled = false)
        val remindersA = TaskReminders(app, "uidA")
        WidgetSessionBridge.attach("uidA", vmA, remindersA)

        assertEquals(vmA, WidgetSessionBridge.activeModelFor("uidA"))
        assertEquals(null, WidgetSessionBridge.activeModelFor("uidB"))

        WidgetSessionBridge.detach()
        assertEquals(null, WidgetSessionBridge.activeModelFor("uidA"))
    }

    @Test
    fun progressRingBitmapAndSystemReceiver_workInDarkAndLightMode() {
        val darkBmp = WidgetProgressRing.createBitmap(67, DarkDoinPalette)
        val lightBmp = WidgetProgressRing.createBitmap(100, LightDoinPalette)
        assertEquals(216, darkBmp.width)
        assertEquals(216, lightBmp.height)

        val receiver = WidgetSystemReceiver()
        receiver.onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        receiver.onReceive(app, Intent(Intent.ACTION_TIMEZONE_CHANGED))
    }
}
