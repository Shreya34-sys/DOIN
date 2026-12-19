package com.doin.app

import android.Manifest
import android.app.*
import android.content.Intent
import com.doin.app.data.*
import com.doin.app.domain.TimerEngine
import com.doin.app.focus.*
import com.doin.app.model.*
import com.doin.app.viewmodel.DoinViewModel
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FocusAlertTests {
    private val app get() = RuntimeEnvironment.getApplication()
    private val manager get() = app.getSystemService(NotificationManager::class.java)
    private val timer get() = TimerEngine.startOrResume(
        ActiveTimerState(mode = FocusMode.CUSTOM, customMinutes = 1), System.currentTimeMillis() - 70000)
    private fun token() = requireNotNull(app.getSharedPreferences("focus_alarm", 0).getString("token", null))

    @Test fun deniedAndBlockedDoNotPost() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertEquals(AlertAccess.PERMISSION, FocusAlerts.access(app))
        FocusAlerts.post(app, true)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(manager).setNotificationsEnabled(false)
        assertEquals(AlertAccess.BLOCKED, FocusAlerts.access(app))
        FocusAlerts.post(app, true)
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test fun disabledChannelIsPreserved() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        manager.createNotificationChannel(NotificationChannel(FocusAlerts.CHANNEL,"Focus",NotificationManager.IMPORTANCE_NONE))
        assertEquals(AlertAccess.CHANNEL, FocusAlerts.access(app))
        FocusAlerts.post(app, true)
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test fun silentChannelAndTap() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        manager.createNotificationChannel(NotificationChannel(FocusAlerts.CHANNEL,"Focus",NotificationManager.IMPORTANCE_LOW))
        assertEquals(AlertAccess.SILENT, FocusAlerts.access(app))
        FocusAlerts.post(app, false)
        assertTrue(manager.activeNotifications.isEmpty())
        FocusAlerts.post(app, true, test = true)
        val alert = manager.activeNotifications.single().notification
        assertEquals(FocusAlerts.CHANNEL, alert.channelId)
        assertEquals(FocusAlerts.OPEN, shadowOf(alert.contentIntent).savedIntent.action)
        assertNotNull(alert.smallIcon)
    }

    @Test fun stalePauseResumeResetAndSignOut() {
        val store = InMemoryDoinStore()
        val alarm = FocusAlarm(app, "A")
        val vm = DoinViewModel(store, autoTickEnabled = false, alarm = alarm)
        vm.selectFocusMode(FocusMode.CUSTOM)
        vm.setCustomFocusMinutes(1)
        vm.toggleTimerPlayPause()
        val first = token()
        val running = store.load().activeTimer
        val end = running.deadline!!
        assertEquals(60000L, end - running.sessionStartedWallMs!!)
        assertFalse(alarm.valid(first, running, end - 1))
        assertTrue(alarm.valid(first, running, end))
        assertFalse(FocusAlarm(app, "B").valid(first, running, end))
        assertFalse(alarm.valid(first, running.copy(sessionStartedWallMs = 42), end))
        vm.toggleTimerPlayPause()
        assertFalse(alarm.valid(first, running, end))
        vm.toggleTimerPlayPause()
        assertNotEquals(first, token())
        val resumed = token()
        vm.resetTimer()
        assertFalse(alarm.valid(resumed, store.load().activeTimer, Long.MAX_VALUE))
        vm.toggleTimerPlayPause()
        val next = token()
        vm.pauseForAccountChange()
        assertEquals(FocusTimerStatus.PAUSED, store.load().activeTimer.status)
        assertFalse(alarm.valid(next, running, Long.MAX_VALUE))
        assertTrue(store.load().sessions.isEmpty())
    }

    @Test fun expiryPostsOnceAndManualFinishDoesNotPost() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val alarm = FocusAlarm(app, "A") { "A" }
        val store = InMemoryDoinStore(DoinPersistentState(
            activeTimer = timer, preferences = UserPreferences(notificationsEnabled = true)))
        val vm = DoinViewModel(store, autoTickEnabled = false, alarm = alarm)
        assertEquals(41, manager.activeNotifications.single().id)
        manager.cancel(41)
        vm.refreshClock()
        assertEquals(1, store.load().sessions.size)
        vm.toggleTimerPlayPause()
        vm.finishFocusSession()
        vm.refreshClock()
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test fun inexactFallbackIsScheduledAndCancelled() {
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val alarm = FocusAlarm(app, "A")
        val running = TimerEngine.startOrResume(ActiveTimerState(), System.currentTimeMillis())
        alarm.schedule(running)
        assertEquals(running.deadline, alarms.scheduledAlarms.single().triggerAtTime)
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        alarm.schedule(running)
        assertEquals(2, alarms.scheduledAlarms.size)
        alarm.schedule(TimerEngine.reset(running))
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }

    @Test fun coldGuestExpiryWithoutNotificationsIsIdempotent() {
        app.getSharedPreferences("doin_auth_route",0).edit().putBoolean("offline",true).apply()
        val store = SharedPreferencesDoinStore(app)
        val active = timer
        store.save(DoinPersistentState(activeTimer = active))
        FocusAlarm(app, null).schedule(active)
        val event = Intent().putExtra("token",token())
        val receiver = FocusReceiver()
        receiver.deliver(app,event,"B")
        assertTrue(store.load().sessions.isEmpty())
        repeat(2) { receiver.deliver(app,event,null) }
        DoinViewModel(store, autoTickEnabled = false).refreshClock()
        val record = store.load().sessions.single()
        assertEquals(60000L,record.durationMs)
        assertEquals(active.deadline,record.endWallMs)
        assertEquals(FocusTimerStatus.IDLE,store.load().activeTimer.status)
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test fun coldAccountCompletionStaysInOwnerJournal() {
        val store = AccountStore(app,"A") { _, _ -> null }
        store.attach {}
        store.save(DoinPersistentState(activeTimer = timer))
        FocusAlarm(app,"A").schedule(store.load().activeTimer)
        store.close()
        val event = Intent().putExtra("token",token())
        repeat(2) { FocusReceiver().deliver(app,event,"A") }
        val back = AccountStore(app,"A")
        val id = back.load().sessions.single().id
        assertTrue("focusSessions/$id" in back.pending())
        assertTrue(AccountStore(app,"B").load().sessions.isEmpty())
    }
}
