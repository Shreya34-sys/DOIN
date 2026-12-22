package com.doin.app.focus

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.doin.app.data.AccountStore
import com.doin.app.data.isLegacyWorkspaceLocked
import com.doin.app.data.SharedPreferencesDoinStore
import com.doin.app.model.ActiveTimerState
import com.doin.app.model.FocusTimerStatus
import com.doin.app.viewmodel.DoinViewModel
import com.google.firebase.auth.FirebaseAuth
import java.lang.ref.WeakReference
import java.util.UUID

internal val ActiveTimerState.deadline: Long?
    get() = if (status == FocusTimerStatus.RUNNING && targetDurationMs > 0)
        activeRunStartWallMs?.plus(targetDurationMs - accumulatedActiveMs) else null

// The receiver, ticker and store callbacks all run on the application's main thread.
class FocusAlarm(
    private val context: Context,
    private val uid: String?,
    private val currentUid: () -> String? = { FirebaseAuth.getInstance().currentUser?.uid }
) {
    private val manager = context.getSystemService(AlarmManager::class.java)
    private val prefs = context.getSharedPreferences("focus_alarm", Context.MODE_PRIVATE)
    private val owner = uid?.let { "uid:$it" } ?: "guest"

    companion object {
        internal var live = WeakReference<DoinViewModel>(null)
        fun exact(context: Context) = Build.VERSION.SDK_INT < 31 ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    private fun operation(code: Int, token: String) = PendingIntent.getBroadcast(
        context, code, Intent(context, FocusReceiver::class.java).putExtra("token", token),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun schedule(timer: ActiveTimerState) {
        val end = timer.deadline
        if (end == null || timer.sessionStartedWallMs == null) {
            if (prefs.getString("owner", null) == owner) {
                prefs.edit().clear().apply()
                manager.cancel(operation(1, ""))
                manager.cancel(operation(2, ""))
            }
            return
        }
        val token = UUID.randomUUID().toString()
        prefs.edit().putString("token", token).putString("owner", owner)
            .putLong("session", timer.sessionStartedWallMs)
            .putLong("deadline", end).apply()
        // Revoking exact access kills the process and removes exact alarms.
        // Keep a one-shot inexact backup. Whichever fires first retires both.
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, operation(1, token))
        if (exact(context)) {
            try {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, operation(2, token))
            } catch (_: SecurityException) {
                // Access changed between the check and scheduling.
            }
        }
    }

    internal fun valid(token: String, timer: ActiveTimerState, now: Long): Boolean {
        val end = timer.deadline ?: return false
        return end <= now && prefs.getString("token", null) == token &&
            prefs.getString("owner", null) == owner &&
            prefs.getLong("session", -1) == timer.sessionStartedWallMs &&
            prefs.getLong("deadline", -1) == end
    }

    fun completed(enabled: Boolean, isBreak: Boolean) {
        if (enabled && currentUid() == uid)
            FocusAlerts.post(context, enabled, isBreak = isBreak)
    }
}

class FocusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        deliver(context, intent, FirebaseAuth.getInstance().currentUser?.uid)
    }

    internal fun deliver(context: Context, intent: Intent, uid: String?) {
        if (uid != null && isLegacyWorkspaceLocked(context, uid)) return
        val token = intent.getStringExtra("token") ?: return
        if (uid == null && !context.getSharedPreferences("doin_auth_route", 0).getBoolean("offline", false)) return
        val alarm = FocusAlarm(context.applicationContext, uid)
        val now = System.currentTimeMillis()
        val live = FocusAlarm.live.get()
        if (live != null) {
            if (alarm.valid(token, live.uiState.value.data.activeTimer, now)) live.refreshClock()
            return
        }
        // Cold process. Save to the same UID journal without starting cloud listeners.
        val store = if (uid == null) SharedPreferencesDoinStore(context)
            else AccountStore(context, uid) { _, _ -> null }
        if (!alarm.valid(token, store.load().activeTimer, now)) return
        DoinViewModel(store, autoTickEnabled = false, alarm = alarm)
        (store as? AccountStore)?.close()
    }
}
