package com.doin.app

import android.app.AlarmManager
import android.app.Application
import com.doin.app.data.*
import com.doin.app.focus.FocusAlarm
import com.doin.app.model.*
import com.doin.app.reminders.TaskReminders
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LocalDeletionTests {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun prefs(name: String) = app.getSharedPreferences(name,0)
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private val state = DoinPersistentState(
        tasks = listOf("task_normal", "device_private").map {
            TaskBlock(it,"Synthetic",DoinDate.today().plusDays(1).toIsoString(),400,450,"study")
        },
        preferences = UserPreferences(notificationsEnabled = true)
    )
    private fun seed(uid: String) {
        val store = AccountStore(app,uid) { _,_ -> null }
        store.attach {}
        store.save(state)
        store.configure(true,false)
        assertTrue(store.hasPending())
        store.close()
        prefs("calendar_selection").edit().putStringSet("uid:$uid",setOf("calendar")).apply()
        prefs("screen_time").edit().putBoolean("enabled/uid:$uid",true).apply()
        prefs("task_reminders").edit().putBoolean("enabled/uid:$uid",true)
            .putStringSet("seen/uid:$uid",setOf("old")).apply()
    }
    private fun arm(uid: String) {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        TaskReminders(app,uid).activate(state)
        val now = System.currentTimeMillis()
        FocusAlarm(app,uid).schedule(ActiveTimerState(status = FocusTimerStatus.RUNNING,
            sessionStartedWallMs = now, activeRunStartWallMs = now))
        assertEquals(2,alarms.size)
    }
    @Test fun erasesOnlyTheTargetAcrossRestartAndStopsOwnedAlarms() {
        SharedPreferencesDoinStore(app).save(state)
        seed("a")
        seed("b")
        arm("a")
        repeat(2) { LocalDeletion(app).erase("a","pending") }
        assertTrue(alarms.isEmpty())
        assertEquals("pending", LocalDeletion(app).status("a"))
        assertTrue(prefs(accountFile("a")).all.isNotEmpty())
        assertTrue(prefs("device_planner").contains("user:a"))
        assertTrue(prefs("calendar_selection").contains("uid:a"))
        assertTrue(prefs("screen_time").contains("enabled/uid:a"))
        assertTrue(TaskReminders(app,"a").enabled)
        repeat(2) { assertTrue(LocalDeletion(app).erase("a","completed")) }
        assertTrue(prefs(accountFile("a")).all.isEmpty())
        assertFalse(prefs("device_planner").contains("user:a"))
        assertFalse(prefs("calendar_selection").contains("uid:a"))
        assertFalse(prefs("screen_time").contains("enabled/uid:a"))
        assertFalse(prefs("task_reminders").contains("seen/uid:a"))
        assertFalse(TaskReminders(app,"a").enabled)
        assertEquals("completed", LocalDeletion(app).status("a"))
        assertTrue(prefs("calendar_selection").contains("uid:b"))
        assertTrue(prefs("screen_time").contains("enabled/uid:b"))
        assertTrue(TaskReminders(app,"b").enabled)
        val other = AccountStore(app,"b") { _,_ -> null }
        assertTrue(other.hasPending())
        assertEquals(state.tasks, other.load().tasks)
        assertEquals(state.tasks, SharedPreferencesDoinStore(app).load().tasks)
    }

    @Test fun lateCleanupLeavesOtherOwnersAlarmsIntact() {
        seed("a")
        seed("b")
        arm("b")
        LocalDeletion(app).erase("a","completed")
        assertEquals(2, alarms.size)
        assertEquals("uid:b",prefs("focus_alarm").getString("owner",null))
        assertEquals("uid:b",prefs("task_reminders").getString("owner",null))
    }
}
