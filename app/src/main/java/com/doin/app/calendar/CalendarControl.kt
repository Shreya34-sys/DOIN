package com.doin.app.calendar

import android.Manifest.permission.READ_CALENDAR
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.doin.app.model.DoinDate
import com.doin.app.model.DoinTab
import com.doin.app.model.PlannerViewMode
import com.doin.app.ui.theme.DoinTheme
import com.doin.app.viewmodel.DoinUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

class CalendarControl internal constructor(
    val connected: Boolean,
    val events: Map<DoinDate, List<PlannerEvent>>,
    val manage: () -> Unit
)

private data class CalendarSnapshot(
    val calendars: List<CalendarChoice>,
    val events: Map<DoinDate, List<PlannerEvent>>
)

@Composable
internal fun rememberCalendarControl(
    uid: String?, state: DoinUiState, lifecycle: Lifecycle, refresh: Int
): CalendarControl {
    val context = LocalContext.current
    val app = context.applicationContext
    val prefs = remember(app) { app.getSharedPreferences("calendar_selection", Context.MODE_PRIVATE) }
    val key = uid?.let { "uid:$it" } ?: "guest"
    val provider = remember(app) { DeviceCalendars(app.contentResolver) }
    fun granted() = app.checkSelfPermission(READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    var selection by remember(key) { mutableStateOf(prefs.getStringSet(key, emptySet())!!.toSet()) }
    var allowed by remember(key, refresh) { mutableStateOf(granted()) }
    var dialog by remember(key) { mutableStateOf(false) }
    var choosing by remember(key) { mutableStateOf(false) }
    var denied by remember(key) { mutableStateOf(false) }
    var retry by remember(key) { mutableIntStateOf(0) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { result ->
        allowed = result && granted()
        denied = !allowed
        choosing = true
    }
    val days = remember(state.selectedTab, state.plannerViewMode, state.selectedDate) {
        when {
            state.selectedTab != DoinTab.PLANNER -> emptyList()
            state.plannerViewMode == PlannerViewMode.MONTH -> state.selectedDate.monthGridDates()
            else -> state.selectedDate.weekDates()
        }
    }
    val read = allowed && (selection.isNotEmpty() || choosing)
    var snapshot by remember(key, read, selection, days, refresh, retry) { mutableStateOf<CalendarSnapshot?>(null) }
    var failed by remember(key, read, selection, days, refresh, retry) { mutableStateOf(false) }
    LaunchedEffect(key, read, selection, days, refresh, retry, lifecycle) {
        if (!read) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                provider.changes().collectLatest {
                    val fresh = withContext(Dispatchers.IO) {
                        val choices = provider.choices()
                        val ids = choices.filter { it.key in selection }.map { it.id }.toSet()
                        CalendarSnapshot(choices, provider.events(days, ids))
                    }
                    allowed = granted()
                    snapshot = fresh.takeIf { allowed }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: RuntimeException) {
                allowed = granted()
                snapshot = null
                failed = true
            }
        }
    }

    fun close() {
        dialog = false
        choosing = false
    }
    fun save(keys: Set<String>) {
        if (keys.isEmpty()) prefs.edit().remove(key).apply()
        else prefs.edit().putStringSet(key, keys).apply()
        selection = keys
        close()
    }
    val calendars = snapshot?.calendars.orEmpty()
    val connected = allowed && calendars.any { it.key in selection }
    if (dialog) {
        val colors = DoinTheme.colors
        val options = calendars.map { it.key }.toSet()
        var draft by remember(selection, options) { mutableStateOf(selection.intersect(options)) }
        Dialog(onDismissRequest = { close() }) {
            Surface(shape = RoundedCornerShape(24.dp), color = colors.surfaceStandard) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Google Calendar", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                    Text("Show selected Google calendars synced to this phone in Planner. Events are read-only and stay on this device. Your selection is specific to this DOIN profile.",
                        color = colors.textSecondary)
                    when {
                        !read -> {
                            if (!allowed && (denied || selection.isNotEmpty())) {
                                Text("Calendar access is off. Allow it in Android settings or reconnect.",
                                    color = colors.textSecondary)
                                TextButton(onClick = {
                                    choosing = true
                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:${context.packageName}"))
                                    runCatching { context.startActivity(intent) }.onFailure {
                                        Toast.makeText(context, "Open DOIN permissions in Settings.", Toast.LENGTH_LONG).show()
                                    }
                                }) { Text("Open settings", color = colors.sky) }
                            }
                            Button(onClick = {
                                choosing = true
                                allowed = granted()
                                if (!allowed) permission.launch(READ_CALENDAR)
                            }, modifier = Modifier.fillMaxWidth()) { Text("Connect") }
                        }
                        failed -> {
                            Text("Couldn’t read calendars on this phone.", color = colors.textSecondary)
                            TextButton(onClick = { retry++ }) { Text("Retry", color = colors.sky) }
                        }
                        snapshot == null -> Text("Loading calendars…", color = colors.textSecondary)
                        calendars.isEmpty() -> {
                            Text("No synced Google calendars found. Enable Calendar sync for your Google account on this phone.",
                                color = colors.textSecondary)
                            TextButton(onClick = { retry++ }) { Text("Refresh", color = colors.sky) }
                        }
                        else -> {
                            Text("Choose calendars", color = colors.textPrimary, style = MaterialTheme.typography.titleMedium)
                            calendars.forEach { calendar ->
                                val checked = calendar.key in draft
                                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .toggleable(checked, role = Role.Checkbox) { value ->
                                        draft = if (value) draft + calendar.key else draft - calendar.key
                                    }, verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Checkbox(checked, onCheckedChange = null,
                                        colors = CheckboxDefaults.colors(checkedColor = colors.sky))
                                    Column(Modifier.weight(1f)) {
                                        Text(calendar.name, color = colors.textPrimary)
                                        if (calendar.account != calendar.name) Text(calendar.account,
                                            color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                            Button(onClick = { save(draft) }, enabled = draft.isNotEmpty(),
                                modifier = Modifier.fillMaxWidth()) { Text("Save selection") }
                        }
                    }
                    if (selection.isNotEmpty()) {
                        TextButton(onClick = { save(emptySet()) }) { Text("Disconnect", color = colors.coral) }
                    }
                    TextButton(onClick = { close() }) { Text("Cancel", color = colors.textSecondary) }
                }
            }
        }
    }
    return CalendarControl(connected, if (connected) snapshot?.events.orEmpty() else emptyMap()) {
        allowed = granted()
        dialog = true
    }
}
