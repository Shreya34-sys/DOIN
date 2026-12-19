package com.doin.app.screentime

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.os.UserManager
import com.doin.app.model.DoinDate
import com.doin.app.model.FocusSessionRecord
import com.doin.app.screentime.ScreenTimeTimeline.Change
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class AppTime(val name: String, val millis: Long)
internal data class DayUsage(val dateIso: String, val apps: List<AppTime>) {
    val total = apps.sumOf { it.millis }
    fun focusMillis(sessions: List<FocusSessionRecord>): Long =
        sessions.filter { it.dateIso == dateIso && it.isCountedWork }.sumOf { it.durationMs }
}

internal object ScreenTimeReader {
    @Suppress("DEPRECATION")
    fun allowed(context: Context): Boolean {
        return try {
            val ops = context.getSystemService(AppOpsManager::class.java) ?: return false
            val op = AppOpsManager.OPSTR_GET_USAGE_STATS
            val mode = if (Build.VERSION.SDK_INT in 29..35) {
                ops.unsafeCheckOpNoThrow(op, Process.myUid(), context.packageName)
            } else {
                ops.checkOpNoThrow(op, Process.myUid(), context.packageName)
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: RuntimeException) {
            false
        }
    }

    // Keep older foreground/background constants; Android renamed these events in API 29.
    @Suppress("DEPRECATION")
    private fun change(type: Int): Change? = when (type) {
        Event.MOVE_TO_FOREGROUND -> Change.RESUME
        Event.MOVE_TO_BACKGROUND -> Change.PAUSE
        Event.ACTIVITY_STOPPED -> Change.PAUSE
        Event.SCREEN_NON_INTERACTIVE -> Change.SCREEN_OFF
        Event.SCREEN_INTERACTIVE -> Change.SCREEN_ON
        Event.KEYGUARD_SHOWN -> Change.LOCK
        Event.KEYGUARD_HIDDEN -> Change.UNLOCK
        Event.DEVICE_SHUTDOWN, Event.DEVICE_STARTUP -> Change.RESET
        else -> null
    }

    @Suppress("DEPRECATION")
    private fun events(manager: UsageStatsManager, from: Long, until: Long): UsageEvents? {
        return if (Build.VERSION.SDK_INT >= 35) {
            val query = UsageEventsQuery.Builder(from, until).setEventTypes(
                Event.ACTIVITY_RESUMED, Event.ACTIVITY_PAUSED, Event.ACTIVITY_STOPPED,
                Event.SCREEN_INTERACTIVE, Event.SCREEN_NON_INTERACTIVE,
                Event.KEYGUARD_HIDDEN, Event.KEYGUARD_SHOWN, Event.DEVICE_SHUTDOWN, Event.DEVICE_STARTUP
            ).build()
            manager.queryEvents(query)
        } else {
            manager.queryEvents(from, until)
        }
    }

    @Suppress("DEPRECATION")
    private fun label(pm: PackageManager, pkg: String): String = try {
        val info = pm.getApplicationInfo(pkg, 0)
        pm.getApplicationLabel(info).toString().trim().lineSequence().first().take(80).ifBlank { pkg }
    } catch (_: PackageManager.NameNotFoundException) {
        pkg
    } catch (_: RuntimeException) {
        pkg
    }

    // Only called by the opted-in profile's visible Insights card. No history is persisted.
    suspend fun today(context: Context): DayUsage? = withContext(Dispatchers.IO) {
        try {
            if (!allowed(context) ||
                context.getSystemService(UserManager::class.java)?.isUserUnlocked != true
            ) return@withContext null
            val manager = context.getSystemService(UsageStatsManager::class.java) ?: return@withContext null
            val calendar = Calendar.getInstance()
            val now = calendar.timeInMillis
            val date = DoinDate(
                calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH)
            )
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            val midnight = calendar.timeInMillis
            calendar.add(Calendar.DAY_OF_MONTH, -1)
            val cursor = events(manager, calendar.timeInMillis, now) ?: return@withContext null
            val timeline = ScreenTimeTimeline(midnight, now)
            val event = Event()
            val job = currentCoroutineContext()
            while (cursor.hasNextEvent() && cursor.getNextEvent(event)) {
                job.ensureActive()
                val transition = change(event.eventType) ?: continue
                timeline.accept(event.timeStamp, transition, event.packageName, event.className)
            }
            val apps = timeline.finish().entries
                .sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key })
                .map { (pkg, time) ->
                    job.ensureActive()
                    AppTime(label(context.packageManager, pkg), time)
                }
            if (allowed(context)) DayUsage(date.toIsoString(), apps) else null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: RuntimeException) {
            // Some devices return null or throw while the user is locked or access changes.
            null
        }
    }
}
