package com.doin.app.reminders

import com.doin.app.data.deviceOnly
import com.doin.app.domain.RecurrenceEngine
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import com.doin.app.MainActivity
import com.doin.app.R
import com.doin.app.data.AccountStore
import com.doin.app.data.SharedPreferencesDoinStore
import com.doin.app.focus.FocusAlarm
import com.doin.app.focus.FocusAlerts
import com.doin.app.model.DoinDate
import com.doin.app.model.DoinPersistentState
import com.doin.app.model.TaskBlock
import com.google.firebase.auth.FirebaseAuth
import java.util.Calendar
import java.util.Date
import java.util.UUID

// Recurring blocks are concrete dated tasks in Planner. Never synthesize extra days.
internal data class Occurrence(val task: TaskBlock, val start: Long, val end: Long) {
    val key = "${task.dateIso}/${task.startMinute}/${task.id}"
    val scheduled = "$start/$key"
}

internal fun TaskBlock.occurrence(): Occurrence? {
    if (isCompleted || id.isBlank() || startMinute !in 0..1439 || endMinute !in (startMinute + 1)..1440) return null
    val date = DoinDate.fromIsoString(dateIso) ?: return null
    val calendar = Calendar.getInstance()
    fun instant(minute: Int): Long {
        calendar.clear()
        calendar.set(date.year, date.month - 1, date.dayOfMonth, minute / 60, minute % 60)
        return calendar.timeInMillis
    }
    val start = instant(startMinute)
    val end = instant(endMinute)
    return if (end > start) Occurrence(this, start, end) else null
}

// All access is serialized on the main thread with the workspace and alarm receiver.
// Only local occurrence keys and random tokens are persisted, never task titles.
internal class TaskReminders(private val context: Context, private val uid: String?) {
    private val owner = uid?.let { "uid:$it" } ?: "guest"
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val active get() = prefs.getString("owner", null) == owner
    val enabled get() = prefs.getBoolean("enabled/$owner", false)

    companion object {
        const val CHANNEL = "task_reminders"
        const val OPEN = "com.doin.app.OPEN_TASK"
        const val FIRE = "com.doin.app.TASK_DUE"
        private const val FILE = "task_reminders"
        private const val ALERT_ID = 81
        fun access(context: Context) = FocusAlerts.access(context, CHANNEL, "Task reminders")

        fun deactivate(context: Context) {
            val prefs = context.getSharedPreferences(FILE, 0)
            if (prefs.contains("owner")) {
                TaskReminders(context, null).clearSchedule()
                prefs.edit().remove("owner").apply()
            }
        }
    }

    private fun operation(code: Int, token: String) = PendingIntent.getBroadcast(
        context, code, Intent(context, TaskReminderReceiver::class.java)
            .setAction(FIRE).putExtra("token", token),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun clearSchedule() {
        if (prefs.contains("token")) {
            alarms.cancel(operation(81, ""))
            alarms.cancel(operation(82, ""))
        }
        val edit = prefs.edit().remove("token").remove("armed")
        prefs.all.keys.filter { it.startsWith("tap/") }.forEach {
            notifications.cancel(it.removePrefix("tap/"), ALERT_ID)
            edit.remove(it)
        }
        edit.apply()
    }

    fun suspendSchedule() {
        if (active) deactivate(context)
    }

    fun forget(): Boolean {
        suspendSchedule()
        return prefs.edit().remove("seen/$owner").remove("enabled/$owner").commit()
    }

    fun activate(data: DoinPersistentState) {
        if (!active) {
            deactivate(context)
            prefs.edit().putString("owner", owner).apply()
        }
        reconcile(data, restore = true)
    }

    fun setEnabled(value: Boolean, data: DoinPersistentState) {
        if (!active) return
        prefs.edit().putBoolean("enabled/$owner", value).apply()
        reconcile(data, restore = true)
    }

    fun target(token: String, data: DoinPersistentState): TaskBlock? {
        if (!active || !enabled || !data.preferences.notificationsEnabled) return null
        val key = prefs.getString("tap/$token", null) ?: return null
        val today = DoinDate.today()
        val expanded = RecurrenceEngine.expandForRange(data.tasks, today.minusDays(1), today.plusDays(14))
        return expanded.firstOrNull { it.occurrence()?.key == key }
            ?: data.tasks.firstOrNull { it.occurrence()?.key == key }
    }

    fun reconcile(
        data: DoinPersistentState,
        restore: Boolean = false,
        event: String? = null,
        now: Long = System.currentTimeMillis()
    ) {
        if (!active || (event != null && event != prefs.getString("token", null))) return
        if (!enabled || !data.preferences.notificationsEnabled) {
            clearSchedule()
            return
        }
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val baseDate = DoinDate(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
        )
        val expandedTasks = RecurrenceEngine.expandForRange(data.tasks, baseDate.minusDays(1), baseDate.plusDays(14))
        val rows = expandedTasks.mapNotNull { it.occurrence() }.associateBy { it.key }
        val edit = prefs.edit()
        prefs.all.filterKeys { it.startsWith("tap/") }.forEach { (key, value) ->
            if (value !in rows.keys) {
                notifications.cancel(key.removePrefix("tap/"), ALERT_ID)
                edit.remove(key)
            }
        }
        val seen = prefs.getStringSet("seen/$owner", emptySet())!!.toMutableSet()
        val armed = if (restore) emptySet() else prefs.getStringSet("armed", emptySet())!!
        val next = mutableSetOf<String>()
        var earliest = Long.MAX_VALUE
        val due = mutableListOf<Pair<String, Occurrence>>()
        for (row in rows.values) {
            if (row.key in seen || row.end <= now) continue
            if (row.start <= now) {
                if (row.scheduled !in armed) continue
                if (event != null) {
                    seen.add(row.key)
                    val tag = UUID.randomUUID().toString()
                    edit.putString("tap/$tag", row.key)
                    due.add(tag to row)
                    continue
                }
            }
            next.add(row.scheduled)
            earliest = minOf(earliest, row.start)
        }
        val token = UUID.randomUUID().toString()
        edit.putStringSet("seen/$owner", seen).putStringSet("armed", next)
            .putString("token", if (next.isEmpty()) null else token).apply()
        // Replace both identities so a delayed backup cannot re-deliver the previous group.
        alarms.cancel(operation(81, ""))
        alarms.cancel(operation(82, ""))
        if (next.isNotEmpty()) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, earliest, operation(81, token))
            if (FocusAlarm.exact(context)) {
                try {
                    alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, earliest, operation(82, token))
                } catch (_: SecurityException) {
                    // Exact access was revoked. The inexact alarm remains scheduled.
                }
            }
        }
        if (due.isNotEmpty() && access(context).allowed) {
            due.forEach { (tag, row) -> post(tag, row) }
        }
    }

    private fun post(tag: String, row: Occurrence) {
        val open = Intent(context, MainActivity::class.java).setAction(OPEN)
            .setData(Uri.parse("doin-reminder://task/$tag"))
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(context, ALERT_ID, open, PendingIntent.FLAG_IMMUTABLE)
        fun builder() = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_focus_alert).setContentIntent(tap).setAutoCancel(true)
        val generic = builder().setContentTitle("DOIN task reminder").setContentText("Open Planner").build()
        val alert = builder().setContentTitle(if (row.task.id.deviceOnly()) "Planned task" else row.task.title)
            .setContentText(DateFormat.getTimeFormat(context).format(Date(row.start)))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(generic)
            .setDefaults(Notification.DEFAULT_ALL).build()
        try {
            notifications.notify(tag, ALERT_ID, alert)
        } catch (_: SecurityException) {
            // Permission changed after the check. Do not retry a historical reminder.
        }
    }
}

class TaskReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        deliver(context, intent, FirebaseAuth.getInstance().currentUser?.uid)
    }

    internal fun deliver(context: Context, intent: Intent, uid: String?, now: Long = System.currentTimeMillis()) {
        if (uid == null && !context.getSharedPreferences("doin_auth_route", 0).getBoolean("offline", false)) {
            TaskReminders.deactivate(context)
            return
        }
        val reminders = TaskReminders(context, uid)
        val data = if (uid == null) SharedPreferencesDoinStore(context).load() else AccountStore(context, uid).load()
        when (intent.action) {
            TaskReminders.FIRE -> reminders.reconcile(data, event = intent.getStringExtra("token") ?: return, now = now)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED, AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED ->
                reminders.activate(data)
        }
    }
}
