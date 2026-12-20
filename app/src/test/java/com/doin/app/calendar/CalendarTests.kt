package com.doin.app.calendar

import android.Manifest.permission.READ_CALENDAR
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.*
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.doin.app.domain.DoinCalculators
import com.doin.app.domain.FreeTimeSlot
import com.doin.app.model.*
import com.doin.app.ui.screens.PlannerScreen
import com.doin.app.ui.theme.DOINTheme
import com.doin.app.viewmodel.DoinUiState
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.TimeZone

class SyntheticProvider : ContentProvider() {
    @Volatile var rows = emptyList<Array<Any>>()
    @Volatile var reads = 0
    var coreOnly = false
    override fun onCreate() = true
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri = error("Read only")
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = error("Read only")
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int =
        error("Read only")

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       args: Array<out String>?, sort: String?): MatrixCursor {
        reads++
        val cursor = MatrixCursor(requireNotNull(projection))
        if (uri == Calendars.CONTENT_URI) {
            check(args?.single() == "com.google" && selection!!.contains(Calendars.SYNC_EVENTS))
            cursor.addRow(arrayOf<Any>(1L, "test@example.com", "Study"))
            cursor.addRow(arrayOf<Any>(2L, "test@example.com", "Work"))
        } else {
            check(uri.toString().startsWith(Instances.CONTENT_URI.toString() + "/"))
            check(uri.pathSegments.takeLast(2).all { it.toLongOrNull() != null })
            check(selection!!.contains(Instances.CALENDAR_ID) && !args.isNullOrEmpty())
            if (coreOnly) require(Events.UID_2445 !in projection && Events.DELETED !in projection)
            rows.forEach { cursor.addRow(it.copyOfRange(0, projection.size)) }
        }
        return cursor
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w390dp-h844dp-mdpi")
class CalendarTests {
    @get:Rule val compose = createComposeRule()
    private val app get() = RuntimeEnvironment.getApplication()
    private lateinit var provider: SyntheticProvider
    private val day = DoinDate(2026, 12, 14)
    private val midnight = day.toEpochDay() * 86400000L
    private val owner = object : LifecycleOwner { override val lifecycle = LifecycleRegistry(this) }

    @Before fun setup() {
        provider = Robolectric.setupContentProvider(SyntheticProvider::class.java, CalendarContract.AUTHORITY)
        compose.runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
    }

    private fun row(start: Int, end: Int, title: String = "Seminar", id: Long = 1, allDay: Boolean = false,
                    status: Int = Events.STATUS_CONFIRMED, deleted: Int = 0, uid: String = "series") =
        arrayOf<Any>(id, 10L, midnight + start * 60000L, midnight + end * 60000L, if (allDay) 1 else 0,
            title, "Room 3", status, deleted, uid)

    @Test fun recurringInstancesDeduplicationAndFiltering() {
        val reader = DeviceCalendars(app.contentResolver)
        assertEquals(listOf("Study", "Work"), reader.choices().map { it.name })
        provider.rows = listOf(row(60,120), row(60,120), row(1500,1560),
            row(90,120,id = 2), row(200,260,deleted = 1), row(300,360,status = Events.STATUS_CANCELED))
        val events = reader.events(day.weekDates(), setOf(1L), TimeZone.getTimeZone("UTC"))
        assertEquals(2, events.size)
        assertEquals("Room 3", events.getValue(day).single().location)
        assertEquals(60, events.getValue(day.plusDays(1)).single().startMinute)
        provider.rows = listOf(row(60,120), row(60,120,id = 2))
        assertEquals(1, reader.events(day.weekDates(), setOf(1L,2L), TimeZone.getTimeZone("UTC")).getValue(day).size)
    }

    @Test fun providerWithCoreColumnsDeduplicatesByEventAndStart() {
        provider.coreOnly = true
        provider.rows = listOf(row(60,120), row(60,120), row(1500,1560))
        val events = DeviceCalendars(app.contentResolver).events(day.weekDates(), setOf(1L), TimeZone.getTimeZone("UTC"))
        assertEquals(2, events.values.flatten().size)
        assertEquals(2, provider.reads)
    }

    @Test fun allDayUsesUtcAndTimedUsesLocalExclusiveEnd() {
        val reader = DeviceCalendars(app.contentResolver)
        provider.rows = listOf(row(0,2880,allDay = true), row(1080,1110), row(1110,1200))
        val events = reader.events(day.weekDates(), setOf(1L), TimeZone.getTimeZone("Asia/Kolkata"))
        assertEquals(2, events.size)
        val today = events.getValue(day)
        assertTrue(today.first().allDay)
        assertEquals(1410, today[1].startOn(day))
        assertEquals(1440, today[1].endOn(day))
        assertEquals(2, events.getValue(day.plusDays(1)).size)
        val west = reader.events(day.weekDates(), setOf(1L), TimeZone.getTimeZone("America/Los_Angeles"))
        assertTrue(west.getValue(day.plusDays(1)).single().allDay)
    }

    @Test fun calendarAvailabilityDoesNotCreateTasks() {
        val blocks = listOf(TaskBlock("a","A",day.toIsoString(),540,600,"study"),
            TaskBlock("b","B",day.toIsoString(),720,750,"work"))
        assertEquals(listOf(FreeTimeSlot(600,630),FreeTimeSlot(690,720)),
            DoinCalculators.computeFreeGaps(blocks, busyIntervals = listOf(630 to 690)))
    }

    private fun waitFor(text: String) {
        compose.waitUntil(5000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun onlyConnectRequestsReadPermissionAndDenialLeavesDataHidden() {
        shadowOf(app).denyPermissions(READ_CALENDAR)
        lateinit var activity: androidx.activity.ComponentActivity
        val state = DoinUiState(selectedTab = DoinTab.PROFILE)
        compose.setContent {
            activity = androidx.compose.ui.platform.LocalContext.current as androidx.activity.ComponentActivity
            DOINTheme(darkTheme = true, dynamicColor = false) {
                val control = rememberCalendarControl(null, state, owner.lifecycle, 0)
                TextButton(onClick = control.manage) { Text(if (control.connected) "Connected" else "Not connected") }
            }
        }
        compose.onNodeWithText("Not connected").performClick()
        assertNull(shadowOf(activity).lastRequestedPermission)
        compose.onNodeWithText("Connect").performClick()
        compose.runOnIdle {
            val request = shadowOf(activity).lastRequestedPermission
            assertArrayEquals(arrayOf(READ_CALENDAR), request.requestedPermissions)
            activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions,
                intArrayOf(android.content.pm.PackageManager.PERMISSION_DENIED))
        }
        compose.onNodeWithText("Open settings").assertExists()
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.onNodeWithText("Not connected").assertIsDisplayed()
        assertEquals(0, provider.reads)
    }

    @Test fun profileOptInChangesRevocationAndDisconnect() {
        shadowOf(app).grantPermissions(READ_CALENDAR)
        val uid = mutableStateOf<String?>("owner")
        val refresh = mutableIntStateOf(0)
        val state = DoinUiState(selectedTab = DoinTab.PLANNER, selectedDate = day)
        provider.rows = listOf(row(600,660), row(700,750,"Other", id = 2))
        compose.setContent {
            DOINTheme(darkTheme = true, dynamicColor = false) {
                val control = rememberCalendarControl(uid.value, state, owner.lifecycle, refresh.intValue)
                androidx.compose.foundation.layout.Column {
                    TextButton(onClick = control.manage) { Text(if (control.connected) "Connected" else "Not connected") }
                    control.events.values.flatten().forEach { Text(it.title) }
                }
            }
        }
        compose.onNodeWithText("Not connected").performClick()
        assertEquals(0,provider.reads)
        compose.onNodeWithText("Connect").performClick()
        waitFor("Study")
        compose.onNodeWithText("Study").performClick()
        compose.onNodeWithText("Save selection").performScrollTo().performClick()
        waitFor("Seminar")
        compose.onNodeWithText("Other").assertDoesNotExist()
        provider.rows = listOf(row(600,660,"Updated"))
        app.contentResolver.notifyChange(Events.CONTENT_URI, null)
        waitFor("Updated")
        compose.onNodeWithText("Seminar").assertDoesNotExist()
        provider.rows = emptyList()
        app.contentResolver.notifyChange(Events.CONTENT_URI, null)
        compose.waitUntil(5000) { compose.onAllNodesWithText("Updated").fetchSemanticsNodes().isEmpty() }
        compose.runOnIdle { uid.value = null }
        compose.onNodeWithText("Not connected").assertExists()
        compose.runOnIdle { uid.value = "owner" }
        waitFor("Connected")
        compose.runOnIdle { shadowOf(app).denyPermissions(READ_CALENDAR); refresh.intValue++ }
        compose.onNodeWithText("Not connected").performClick()
        compose.onNodeWithText("Open settings").assertExists()
        compose.onNodeWithText("Disconnect").performScrollTo().performClick()
        compose.runOnIdle { shadowOf(app).grantPermissions(READ_CALENDAR); refresh.intValue++ }
        compose.onNodeWithText("Not connected").assertExists()
        assertTrue(app.getSharedPreferences("calendar_selection",0).all.isEmpty())
    }

    @Test fun plannerShowsReadOnlyEventsInAllThreeModes() {
        val mode = mutableStateOf(PlannerViewMode.DAY)
        val events = mapOf(day to listOf(PlannerEvent("1", "Seminar", "Room 3", false, day, day, 600, 660)))
        compose.setContent {
            DOINTheme(darkTheme = true, dynamicColor = false) {
                PlannerScreen(DoinUiState(selectedDate = day, plannerViewMode = mode.value), true,
                    {}, {}, {}, {}, { error("No editing") }, { _,_ -> }, { _,_ -> }, {}, calendarEvents = events)
            }
        }
        PlannerViewMode.entries.forEach { view ->
            compose.runOnIdle { mode.value = view }
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Seminar"))
            compose.onNodeWithText("Seminar").assertIsDisplayed()
            compose.onNodeWithText("10:00 – 11:00", substring = true).assertExists()
            compose.onNodeWithText("Room 3").assertExists()
            compose.onNodeWithContentDescription("Google Calendar").assertExists()
        }
    }
}
