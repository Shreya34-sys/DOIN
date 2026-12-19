package com.doin.app

import android.Manifest
import android.app.*
import android.content.Intent
import com.doin.app.data.AccountStore
import com.doin.app.data.Record
import com.doin.app.data.SharedPreferencesDoinStore
import com.doin.app.data.documents
import com.doin.app.focus.FocusAlerts
import com.doin.app.model.*
import com.doin.app.reminders.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TaskReminderTests {
    private val app get() = RuntimeEnvironment.getApplication()
    private val manager get() = app.getSystemService(NotificationManager::class.java)
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private val token get() = app.getSharedPreferences("task_reminders", 0).getString("token", null)
    private val task = TaskBlock("a", "Synthetic private title", DoinDate.today().plusDays(3).toIsoString(), 600, 660, "work")
    private val start get() = task.occurrence()!!.start
    private val state = DoinPersistentState(tasks = listOf(task), preferences = UserPreferences(notificationsEnabled = true))
    private fun enabled(data: DoinPersistentState = state, uid: String? = null) =
        TaskReminders(app, uid).apply { activate(data); setEnabled(true, data) }

    @Before fun prepare() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
    }

    @Test fun optInMasterAndFallback() {
        val reminders = TaskReminders(app, null)
        reminders.activate(state)
        assertFalse(reminders.enabled)
        assertNull(token)
        reminders.setEnabled(true, state)
        assertEquals(1, alarms.size)
        assertEquals(start, alarms.single().triggerAtMs)
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        reminders.reconcile(state)
        assertEquals(2, alarms.size)
        reminders.reconcile(state.copy(preferences = UserPreferences(notificationsEnabled = false)))
        assertTrue(alarms.isEmpty())
        reminders.setEnabled(false, state)
        assertFalse(TaskReminders(app,null).enabled)
        assertNull(token)
    }

    @Test fun offlineSimultaneousColdDeliveryPrivateTapAndDuplicates() {
        val data = state.copy(tasks = listOf(task, task.copy(id = "b"), task.copy(id = "c", startMinute = 615)))
        val store = SharedPreferencesDoinStore(app)
        store.save(data)
        app.getSharedPreferences("doin_auth_route", 0).edit().putBoolean("offline", true).apply()
        enabled(data)
        val event = Intent(TaskReminders.FIRE).putExtra("token", requireNotNull(token))
        repeat(2) { TaskReminderReceiver().deliver(app, event, null, start) }
        val reminders = TaskReminders(app,null)
        val ids = manager.activeNotifications.map {
            val alert = it.notification
            assertEquals(TaskReminders.CHANNEL, alert.channelId)
            assertEquals(task.title, alert.extras.getString(Notification.EXTRA_TITLE))
            assertNotEquals(task.title, alert.publicVersion.extras.getString(Notification.EXTRA_TITLE))
            val intent = shadowOf(alert.contentIntent).savedIntent
            assertEquals(TaskReminders.OPEN, intent.action)
            assertFalse(intent.toString().contains(task.title))
            reminders.target(intent.data!!.lastPathSegment!!, data)!!.id
        }
        assertEquals(setOf("a","b"), ids.toSet())
        assertEquals(2, ids.size)
        assertEquals(start + 900000, alarms.single().triggerAtMs)
        assertEquals(data, store.load())
        manager.cancelAll()
        reminders.reconcile(data, now = start - 1)
        reminders.reconcile(data, event = token!!, now = start)
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test fun editDeleteCompletionAndStaleEvents() {
        val reminders = enabled()
        val old = token!!
        val later = state.copy(tasks = listOf(task.copy(startMinute = 620)))
        reminders.reconcile(later)
        assertEquals(start + 1200000, alarms.single().triggerAtMs)
        reminders.reconcile(state, event = old, now = start)
        reminders.reconcile(state.copy(tasks = listOf(task.copy(isCompleted = true))), event = token!!, now = start)
        assertNull(token)
        reminders.reconcile(state)
        reminders.reconcile(state.copy(tasks = emptyList()), event = token!!, now = start)
        assertTrue(alarms.isEmpty())
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test fun skipPastInvalidAndExpiredEvenAfterRestore() {
        val reminders = enabled()
        reminders.reconcile(state, restore = true, now = start + 1)
        assertNull(token)
        reminders.reconcile(state)
        reminders.reconcile(state, event = token!!, now = start + 3600000)
        assertTrue(manager.activeNotifications.isEmpty())
        assertNull(task.copy(dateIso = "").occurrence())
        assertNull(task.copy(startMinute = -1).occurrence())
        assertNull(task.copy(endMinute = 600).occurrence())
    }

    @Test fun switchRetiresTapsAndPreservesFocus() {
        val a = enabled(uid = "A")
        a.reconcile(state, event = token!!, now = start)
        val tag = manager.activeNotifications.single().tag!!
        assertEquals(task, a.target(tag, state))
        assertNull(a.target(tag, state.copy(tasks = emptyList())))
        FocusAlerts.post(app, true, test = true)
        val b = TaskReminders(app,"B")
        b.activate(state)
        assertNull(a.target(tag, state))
        assertNull(b.target(tag, state))
        assertFalse(b.enabled)
        assertEquals(42, manager.activeNotifications.single().id)
        assertFalse(TaskReminders(app,null).enabled)
        a.activate(state)
        assertNull(token)
        assertNull(a.target(tag, state))
    }

    @Test fun permissionAndChannelDenial() {
        val reminders = enabled()
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        reminders.reconcile(state, event = token!!, now = start)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(manager.activeNotifications.isEmpty())
        assertTrue(TaskReminders.access(app).allowed)
    }

    @Test fun blockedTaskChannelLeavesFocusAvailable() {
        manager.createNotificationChannel(NotificationChannel(TaskReminders.CHANNEL, "Task reminders", NotificationManager.IMPORTANCE_NONE))
        enabled().reconcile(state, event = token!!, now = start)
        assertTrue(manager.activeNotifications.isEmpty())
        assertTrue(FocusAlerts.access(app).allowed)
    }

    @Test fun timezoneChangeRebuildsLocalStart() {
        val original = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val reminders = enabled()
            val utc = start
            val old = token!!
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))
            reminders.reconcile(state, restore = true)
            assertEquals(utc - 19800000L, alarms.single().triggerAtMs)
            reminders.reconcile(state, event = old, now = start)
            assertTrue(manager.activeNotifications.isEmpty())
        } finally {
            TimeZone.setDefault(original)
        }
    }

    @Test fun rebootRestoresOnlyFutureGuestTasksAndSwitchCancelsPending() {
        val past = task.copy(id = "past", dateIso = DoinDate.today().minusDays(1).toIsoString())
        val data = state.copy(tasks = listOf(task, past))
        app.getSharedPreferences("doin_auth_route",0).edit().putBoolean("offline",true).apply()
        SharedPreferencesDoinStore(app).save(data)
        enabled(data)
        TaskReminders.deactivate(app)
        assertTrue(alarms.isEmpty())
        TaskReminderReceiver().deliver(app, Intent(Intent.ACTION_BOOT_COMPLETED), null)
        assertEquals(start, alarms.single().triggerAtMs)
        assertTrue(manager.activeNotifications.isEmpty())
        val stale = Intent(TaskReminders.FIRE).putExtra("token", token!!)
        TaskReminders(app, "B").activate(data)
        assertTrue(alarms.isEmpty())
        TaskReminderReceiver().deliver(app, stale, "B", start)
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test fun remoteMergeAndTombstoneProduceNoWrites() {
        val store = AccountStore(app, "A") { _, _ -> null }
        val reminders = enabled(state.copy(tasks = emptyList()), "A")
        store.attach { reminders.reconcile(it) }
        store.save(state.copy(tasks = emptyList()))
        val path = "tasks/a"
        store.receive(mapOf(path to Record("1", documents(state).getValue(path))))
        assertNotNull(token)
        store.receive(mapOf(path to Record("2", null)))
        assertNull(token)
        assertTrue(store.pending().isEmpty())
    }
}
