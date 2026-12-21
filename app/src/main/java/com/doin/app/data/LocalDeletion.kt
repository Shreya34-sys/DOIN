package com.doin.app.data

import android.content.Context
import com.doin.app.focus.FocusAlarm
import com.doin.app.model.ActiveTimerState
import com.doin.app.reminders.TaskReminders

// Main thread, after the matching workspace has been closed. Repeat on restart
// in case the process was interrupted between writing the lock and erasing files.
internal class LocalDeletion(private val context: Context) {
    private val locks = context.getSharedPreferences("deletion_state", 0)
    fun status(uid: String): String? = locks.getString(accountFile(uid), null)

    fun erase(uid: String, status: String): Boolean {
        require(uid.isNotBlank() && '/' !in uid && status in setOf("pending", "completed", "unavailable"))
        val file = accountFile(uid)
        // Still disarm this account if storage is full. A failed durable write
        // needs a local retry, never another server request.
        val persisted = locks.edit().putString(file, status).commit()
        val reminders = TaskReminders(context, uid)
        FocusAlarm(context, uid).schedule(ActiveTimerState())
        if (status == "pending") {
            reminders.suspendSchedule()
            return persisted
        }
        // Check every write before returning to login. A partial cleanup is safe to repeat.
        return listOf(
            persisted,
            reminders.forget(),
            context.getSharedPreferences(file, 0).edit().clear().commit(),
            context.getSharedPreferences("device_planner", 0).edit().remove("user:$uid").commit(),
            context.getSharedPreferences("calendar_selection", 0).edit().remove("uid:$uid").commit(),
            context.getSharedPreferences("screen_time", 0).edit().remove("enabled/uid:$uid").commit()
        ).all { it }
    }
}
