package com.doin.app

import android.app.Application
import com.doin.app.data.*
import com.doin.app.data.Record
import com.doin.app.model.*
import com.doin.app.viewmodel.DoinViewModel
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SyncTests {
    private val context get() = RuntimeEnvironment.getApplication()
    private val guest get() = SharedPreferencesDoinStore(context)
    private val task = TaskBlock("t", "Synthetic", "2026-01-01", 30, 60, "study")
    private fun account(uid: String) = AccountStore(context, uid) { _, _ -> null }.also { it.attach {} }

    @Test fun offlineSwitchAndStaleCallback() {
        guest.save(DoinPersistentState(tasks = listOf(task)))
        val a = account("a")
        assertTrue(a.load().tasks.isEmpty())
        val model = DoinViewModel(a, autoTickEnabled = false)
        model.configureSync(true, false)
        model.addTask("A", DoinDate.today(), 10, 40, "study", false)
        model.startTaskFocus(a.load().tasks.single().id)
        model.pauseForAccountChange()
        a.close()
        a.receive(mapOf("tasks/t" to Record("late", documents(guest.load())["tasks/t"])))
        val b = account("b")
        assertFalse(b.status.value.enabled)
        assertTrue(b.load().tasks.isEmpty())
        assertEquals(ActiveTimerState(), b.load().activeTimer)
        assertEquals(listOf(task), guest.load().tasks)
        val reopened = account("a")
        assertTrue(reopened.hasPending())
        assertEquals("A", reopened.load().tasks.single().title)
        assertEquals(FocusTimerStatus.PAUSED, reopened.load().activeTimer.status)
    }

    @Test fun importRestartCollisionAndDelete() {
        val session = FocusSessionRecord("s","t","study",task.dateIso,1,100,99,FocusMode.STOPWATCH)
        guest.save(DoinPersistentState(tasks = listOf(task,task), sessions = listOf(session)))
        val a = account("import")
        a.configure(true, true)
        val seed = a.pending()
        a.close()
        val b = account("import")
        b.configure(true, true)
        assertEquals(seed, b.pending())
        assertEquals(listOf(task), b.load().tasks)
        assertEquals(listOf(session), b.load().sessions)
        val serverTask = task.copy(title = "Already there")
        val remote = Record("0-other", documents(DoinPersistentState(tasks = listOf(serverTask)))["tasks/t"])
        assertFalse(seed.getValue("tasks/t").beats(remote))
        b.receive(seed + ("tasks/t" to remote))
        assertFalse(b.hasPending())
        assertEquals(serverTask, b.load().tasks.single())
        b.save(b.load().copy(tasks = emptyList()))
        b.receive(mapOf("tasks/t" to remote))
        val deleted = b.pending().getValue("tasks/t")
        assertNull(deleted.payload)
        b.receive(b.pending())
        b.configure(true, true)
        assertTrue(b.load().tasks.isEmpty())
        assertEquals(2, guest.load().tasks.size)
    }

    @Test fun reconnectCompletionLargeTextAndTombstone() {
        val a = account("large")
        val notes = "sample".repeat(40000)
        a.save(a.load().copy(tasks = listOf(task.copy(notes = notes))))
        val before = a.pending()
        a.save(a.load().copy(tasks = listOf(a.load().tasks.single().copy(isCompleted = true))))
        val back = account("large")
        back.receive(emptyMap())
        back.receive(before)
        val edit = back.pending().getValue("tasks/t")
        assertTrue(edit.beats(before.getValue("tasks/t")))
        assertTrue(back.load().tasks.single().isCompleted)
        assertEquals(notes, back.load().tasks.single().notes)
        val tombstone = Record("0-removed", null)
        assertFalse(edit.beats(tombstone))
        back.receive(mapOf("tasks/t" to tombstone))
        assertFalse(back.hasPending())
        assertTrue(back.load().tasks.isEmpty())
    }

    @Test fun localFieldsExcluded() {
        val state = DoinPersistentState()
        assertEquals(documents(state), documents(state.copy(
            activeTimer = ActiveTimerState(accumulatedActiveMs = 9999),
            preferences = UserPreferences(notificationsEnabled = false),
            profile = UserProfile(isSignedIn = true)
        )))
    }
}
