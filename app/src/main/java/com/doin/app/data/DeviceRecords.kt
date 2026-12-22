package com.doin.app.data

import android.content.Context
import com.doin.app.model.ActiveTimerState
import com.doin.app.model.DoinPersistentState
import com.doin.app.model.FocusSessionRecord

// Reserve a namespace so edits and links retain their storage policy after record removal.
internal const val DEVICE_PREFIX = "device_"
internal fun String?.deviceOnly() = this?.startsWith(DEVICE_PREFIX) == true
private fun FocusSessionRecord.local() = id.deviceOnly() || taskId.deviceOnly()

internal fun DoinPersistentState.portable() = copy(
    tasks = tasks.filterNot { it.id.deviceOnly() },
    sessions = sessions.filterNot { it.local() },
    templates = templates.filterNot { it.id.deviceOnly() },
    activeTimer = if (activeTimer.taskId.deviceOnly()) ActiveTimerState() else activeTimer,
    readNotificationIds = readNotificationIds.filterNot { it.startsWith("paused_$DEVICE_PREFIX") }.toSet()
)

// Only confirmed Planner records go here. This file is excluded from backup and transfer.
internal class DeviceRecords(context: Context, uid: String?) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val key = uid?.let { "user:$it" } ?: "guest"

    companion object {
        private const val FILE = "device_planner"
        private val legacyMarker = Regex("[0-9a-f]{64}")

        // Old duplicate markers were true booleans. Leave guest and user:<uid> JSON
        // in place, including private tasks, templates, timers and focus history.
        fun removeLegacyMarkers(context: Context) {
            val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            val markers = prefs.all.filter { (key, value) -> value == true && legacyMarker.matches(key) }
            if (markers.isEmpty()) return
            val edit = prefs.edit()
            markers.keys.forEach(edit::remove)
            edit.apply()
        }
    }

    fun merge(base: DoinPersistentState): DoinPersistentState {
        val raw = prefs.getString(key, null) ?: return base
        val local = StateJson.decode(raw)
        return base.copy(
            tasks = base.tasks + local.tasks,
            sessions = base.sessions + local.sessions,
            templates = base.templates + local.templates,
            activeTimer = local.activeTimer.takeIf { it.taskId.deviceOnly() } ?: base.activeTimer,
            readNotificationIds = base.readNotificationIds + local.readNotificationIds
        )
    }

    fun split(state: DoinPersistentState): DoinPersistentState {
        val local = DoinPersistentState(
            tasks = state.tasks.filter { it.id.deviceOnly() },
            sessions = state.sessions.filter { it.local() },
            templates = state.templates.filter { it.id.deviceOnly() },
            activeTimer = state.activeTimer.takeIf { it.taskId.deviceOnly() } ?: ActiveTimerState(),
            readNotificationIds = state.readNotificationIds.filter { it.startsWith("paused_$DEVICE_PREFIX") }.toSet(),
            categories = emptyList()
        )
        if (local.tasks.isEmpty() && local.sessions.isEmpty() && local.templates.isEmpty() &&
            !local.activeTimer.taskId.deviceOnly() && local.readNotificationIds.isEmpty()) {
            if (prefs.contains(key)) prefs.edit().remove(key).apply()
            return state
        }
        prefs.edit().putString(key, StateJson.encode(local)).apply()
        return state.portable()
    }
}
