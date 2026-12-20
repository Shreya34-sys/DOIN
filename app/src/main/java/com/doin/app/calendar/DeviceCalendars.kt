package com.doin.app.calendar

import android.content.ContentResolver
import android.content.ContentUris
import android.database.ContentObserver
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import com.doin.app.model.DoinDate
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

internal data class CalendarChoice(val id: Long, val account: String, val name: String) {
    // A reused provider row ID from a different Google account must not inherit consent.
    val key = UUID.nameUUIDFromBytes("$account/$id".toByteArray()).toString()
}

// Calendar data never enters TaskBlock, DoinPersistentState or the sync journal.
data class PlannerEvent(
    val key: String,
    val title: String,
    val location: String,
    val allDay: Boolean,
    val firstDay: DoinDate,
    val lastDay: DoinDate,
    val startMinute: Int,
    val endMinute: Int
) {
    fun startOn(date: DoinDate) = if (date > firstDay) 0 else startMinute
    fun endOn(date: DoinDate) = if (date < lastDay || endMinute == 0) 1440 else endMinute
}

internal class DeviceCalendars(private val resolver: ContentResolver) {
    fun changes() = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        resolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
        trySend(Unit)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    fun choices(): List<CalendarChoice> {
        val columns = arrayOf(Calendars._ID, Calendars.ACCOUNT_NAME, Calendars.CALENDAR_DISPLAY_NAME)
        val filter = "${Calendars.ACCOUNT_TYPE} = ? AND ${Calendars.SYNC_EVENTS} = 1"
        return checkNotNull(resolver.query(Calendars.CONTENT_URI, columns, filter, arrayOf("com.google"), null)).use {
            buildList {
                while (it.moveToNext()) {
                    add(CalendarChoice(it.getLong(0), it.getString(1).orEmpty(),
                        it.getString(2)?.takeIf(String::isNotBlank) ?: "Google Calendar"))
                }
            }.distinctBy { it.id }.sortedWith(compareBy({ it.account }, { it.name }))
        }
    }

    // Instances expands recurring series and applies their exceptions. Query both
    // UTC and local bounds because all-day dates use exclusive UTC midnights.
    fun events(
        days: List<DoinDate>,
        selected: Set<Long>,
        zone: TimeZone = TimeZone.getDefault()
    ): Map<DoinDate, List<PlannerEvent>> {
        if (days.isEmpty() || selected.isEmpty()) return emptyMap()
        val utc = TimeZone.getTimeZone("UTC")
        fun midnight(date: DoinDate, tz: TimeZone) = Calendar.getInstance(tz).apply {
            clear()
            set(date.year, date.month - 1, date.dayOfMonth, 0, 0)
        }.timeInMillis
        val from = days.first()
        val until = days.last().plusDays(1)
        val uri = Instances.CONTENT_URI.buildUpon().apply {
            ContentUris.appendId(this, minOf(midnight(from, zone), midnight(from, utc)))
            ContentUris.appendId(this, maxOf(midnight(until, zone), midnight(until, utc)))
        }.build()
        val columns = arrayOf(Instances.CALENDAR_ID, Instances.EVENT_ID, Instances.BEGIN, Instances.END,
            Instances.ALL_DAY, Instances.TITLE, Instances.EVENT_LOCATION, Events.STATUS, Events.DELETED,
            Events.UID_2445)
        val filter = "${Instances.CALENDAR_ID} IN (${selected.joinToString { "?" }})"
        val ids = selected.map(Long::toString).toTypedArray()
        val unique = linkedMapOf<String, PlannerEvent>()
        // Some calendar providers expose only the core columns on Instances.
        // The provider removes deleted occurrences from the expanded result.
        val cursor = try {
            resolver.query(uri, columns, filter, ids, null)
        } catch (_: IllegalArgumentException) {
            resolver.query(uri, columns.copyOfRange(0, 8), filter, ids, null)
        }
        checkNotNull(cursor).use { rows ->
            val deleted = rows.getColumnIndex(Events.DELETED)
            val series = rows.getColumnIndex(Events.UID_2445)
            while (rows.moveToNext()) {
                if (rows.getLong(0) !in selected || rows.getInt(7) == Events.STATUS_CANCELED ||
                    (deleted >= 0 && rows.getInt(deleted) != 0)) continue
                val start = rows.getLong(2)
                val end = rows.getLong(3)
                if (end < start) continue
                val allDay = rows.getInt(4) != 0
                val tz = if (allDay) utc else zone
                fun at(ms: Long) = Calendar.getInstance(tz).apply { timeInMillis = ms }
                val first = at(start).date()
                val last = at(if (end > start) end - 1 else start).date()
                if (last < from || first >= until) continue
                val uid = if (series >= 0) rows.getString(series) else null
                val identity = if (uid.isNullOrBlank()) "row:${rows.getLong(1)}" else "series:$uid"
                val key = UUID.nameUUIDFromBytes("$identity/$start".toByteArray()).toString()
                unique[key] = PlannerEvent(key, rows.getString(5)?.takeIf { it.isNotBlank() } ?: "Untitled event",
                    rows.getString(6).orEmpty().trim(), allDay, first, last, at(start).minute(), at(end).minute())
            }
        }
        return days.associateWith { day ->
            unique.values.filter { day in it.firstDay..it.lastDay }
                .sortedWith(compareBy({ !it.allDay }, { it.startOn(day) }, { it.title }))
        }.filterValues { it.isNotEmpty() }
    }

    private fun Calendar.date() = DoinDate(get(Calendar.YEAR), get(Calendar.MONTH) + 1, get(Calendar.DAY_OF_MONTH))
    private fun Calendar.minute() = get(Calendar.HOUR_OF_DAY) * 60 + get(Calendar.MINUTE)
}
