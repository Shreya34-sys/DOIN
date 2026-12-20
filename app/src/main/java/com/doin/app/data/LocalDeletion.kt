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

    fun erase(uid: String, status: String) {
        require(uid.isNotBlank() && '/' !in uid && status in setOf("pending", "completed", "unavailable"))
        val file = accountFile(uid)
        locks.edit().putString(file, status).apply()
        TaskReminders(context, uid).forget()
        FocusAlarm(context, uid).schedule(ActiveTimerState())
        context.getSharedPreferences(file, 0).edit().clear().apply()
        context.getSharedPreferences("device_planner", 0).edit().remove("user:$uid").apply()
        context.getSharedPreferences("calendar_selection", 0).edit().remove("uid:$uid").apply()
        context.getSharedPreferences("screen_time", 0).edit().remove("enabled/uid:$uid").apply()
    }
}
