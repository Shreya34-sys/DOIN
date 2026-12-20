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
class DeviceRecordsUpgradeTests {
    private val context get() = RuntimeEnvironment.getApplication()
    private val file get() = context.getSharedPreferences("device_planner", 0)
    private val marker = "ab".repeat(32)
    private val day = DoinDate.today()
    private val task = TaskBlock("device_$marker", "Private", day.toIsoString(), 30, 60, "study")
    private val copy = task.copy(id = "device_copy", dateIso = day.plusDays(1).toIsoString())
    private val template = RoutineTemplate("device_tpl", "Private routine",
        listOf(TemplateBlockSpec(task.title, 30, 60, "study")))
    private val session = FocusSessionRecord("s", task.id, "study", task.dateIso, 0, 5000, 5000, FocusMode.CUSTOM)
    private val local = DoinPersistentState(
        tasks = listOf(task, copy), templates = listOf(template), sessions = listOf(session),
        activeTimer = ActiveTimerState(taskId = task.id, status = FocusTimerStatus.PAUSED),
        categories = emptyList()
    )

    private fun account(uid: String) = AccountStore(context, uid) { _, _ -> null }.also { it.attach {} }

    @Test fun upgradeOnlyRemovesLegacyMarkersAcrossProfilesAndRestarts() {
        val raw = StateJson.encode(local)
        val guest = StateJson.encode(local.copy(tasks = listOf(task.copy(title = "Guest"))))
        file.edit().putString("user:a", raw).putString("guest", guest)
            .putBoolean(marker, true).putBoolean("0".repeat(64), true)
            .putString("f".repeat(64), "keep").putBoolean("other", true).commit()
        repeat(2) {
            DeviceRecords.removeLegacyMarkers(context)
            assertEquals(setOf("user:a", "guest", "f".repeat(64), "other"), file.all.keys)
            assertEquals(raw, file.getString("user:a", null))
            assertEquals(guest, file.getString("guest", null))
            assertEquals("Guest", SharedPreferencesDoinStore(context).load().tasks.single().title)
            val a = account("a")
            assertEquals(local.tasks, a.load().tasks)
            assertEquals(template, a.load().templates.last())
            assertEquals(local.sessions, a.load().sessions)
            assertEquals(local.activeTimer, a.load().activeTimer)
            a.close()
            val b = account("b")
            assertTrue(b.load().tasks.isEmpty())
            assertTrue(b.load().sessions.isEmpty())
            assertFalse(b.load().templates.contains(template))
            assertNull(b.load().activeTimer.taskId)
            b.close()
        }
    }

    @Test fun privateEditsCopiesTemplatesAndFocusStayLocalThroughSync() {
        file.edit().putString("user:a", StateJson.encode(local)).putBoolean(marker, true).commit()
        DeviceRecords.removeLegacyMarkers(context)
        val store = account("a")
        val vm = DoinViewModel(store, autoTickEnabled = false)
        vm.updateTask(task.copy(title = "Private edit"))
        vm.copyDayTasks(day, day.plusDays(2), replaceExisting = false)
        vm.saveDayAsTemplate("Private new", day)
        vm.applyRoutineTemplate(store.load().templates.last().id, day.plusDays(3), replaceExisting = false)
        val ordinary = vm.addTask("Ordinary", day, 90, 120, "study", false)!!
        vm.configureSync(true, false)
        val writes = store.pending()
        val path = "tasks/${ordinary.id}"
        assertTrue(writes.getValue(path).payload!!.contains("Ordinary"))
        assertEquals(1, writes.keys.count { it.startsWith("tasks/") })
        assertFalse(writes.containsKey("focusSessions/s"))
        assertFalse(writes.toString().contains("Private"))
        assertFalse(writes.toString().contains(DEVICE_PREFIX))
        store.receive(writes + ("tasks/${task.id}" to Record("9-remote", null)))
        assertFalse(store.hasPending())
        store.close()
        DeviceRecords.removeLegacyMarkers(context)
        val restored = account("a")
        assertEquals(3, restored.load().tasks.count { it.title == "Private edit" && it.id.deviceOnly() })
        assertTrue(copy in restored.load().tasks)
        assertTrue(ordinary in restored.load().tasks)
        assertEquals(2, restored.load().templates.count { it.id.deviceOnly() })
        assertEquals(session, restored.load().sessions.single())
        assertEquals(task.id, restored.load().activeTimer.taskId)
        val portable = context.getSharedPreferences("account_61", 0).getString("state", "")!!
        assertFalse(portable.contains(DEVICE_PREFIX) || portable.contains("Private"))
        restored.close()
    }

    @Test fun guestImportOnlyCopiesOrdinaryRecords() {
        file.edit().putString("guest", StateJson.encode(local)).putBoolean(marker, true).commit()
        DeviceRecords.removeLegacyMarkers(context)
        val guest = SharedPreferencesDoinStore(context)
        val ordinary = task.copy(id = "task_regular", title = "Ordinary")
        guest.save(guest.load().copy(tasks = guest.load().tasks + ordinary))
        val target = account("b")
        target.configure(true, true)
        assertEquals(listOf(ordinary), target.load().tasks)
        assertTrue(target.load().sessions.isEmpty())
        assertFalse(target.load().templates.contains(template))
        assertTrue(target.pending().containsKey("tasks/task_regular"))
        assertTrue(guest.load().tasks.containsAll(local.tasks))
        target.close()
    }
}
