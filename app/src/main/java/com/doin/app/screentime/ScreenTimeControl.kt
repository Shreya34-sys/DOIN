package com.doin.app.screentime

import android.app.AppOpsManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import com.doin.app.ui.theme.DoinTheme
import kotlinx.coroutines.launch

class ScreenTimeControl internal constructor(
    internal val enabled: Boolean,
    internal val allowed: Boolean,
    internal val lifecycle: Lifecycle,
    internal val refresh: Int,
    internal val manage: () -> Unit
) {
    internal val connected get() = enabled && allowed
    internal val subtitle get() = when {
        !enabled -> "Off for this profile"
        !allowed -> "Usage access required"
        else -> "Connected on this phone"
    }
}

private fun openUsageSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        return
    } catch (_: ActivityNotFoundException) {
        // Some OEMs only expose this under Special app access.
    } catch (_: SecurityException) {
        // The settings screen may be restricted for managed accounts.
    }
    Toast.makeText(context, "Search Android Settings for Usage access and select DOIN.", Toast.LENGTH_LONG).show()
}

@Composable
internal fun rememberScreenTimeControl(uid: String?, lifecycle: Lifecycle, refresh: Int): ScreenTimeControl {
    val context = LocalContext.current
    val app = context.applicationContext
    val prefs = remember(app) { app.getSharedPreferences("screen_time", Context.MODE_PRIVATE) }
    val key = uid?.let { "enabled/uid:$it" } ?: "enabled/guest"
    var enabled by remember(key) { mutableStateOf(prefs.getBoolean(key, false)) }
    var dialog by remember(key) { mutableStateOf(false) }
    var allowed by remember(key, refresh) { mutableStateOf(ScreenTimeReader.allowed(app)) }
    val scope = rememberCoroutineScope()

    // Recheck on resume even on devices where a live AppOps listener is unavailable.
    DisposableEffect(app, key, enabled, refresh) {
        val ops = app.getSystemService(AppOpsManager::class.java)?.takeIf { enabled }
        val op = AppOpsManager.OPSTR_GET_USAGE_STATS
        val listener = AppOpsManager.OnOpChangedListener { _, _ ->
            scope.launch { allowed = ScreenTimeReader.allowed(app) }
        }
        if (ops != null) {
            runCatching { ops.startWatchingMode(op, app.packageName, listener) }
            allowed = ScreenTimeReader.allowed(app)
        }
        onDispose {
            if (ops != null) runCatching { ops.stopWatchingMode(listener) }
        }
    }

    fun setEnabled(value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
        enabled = value
        dialog = false
    }

    if (dialog) {
        val colors = DoinTheme.colors
        Dialog(onDismissRequest = { dialog = false }) {
            Surface(shape = RoundedCornerShape(24.dp), color = colors.surfaceStandard) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Screen Time Access", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                    Text(
                        "DOIN uses app names and activity times on this phone to estimate today’s screen time and compare it with your focus sessions. The report stays on this device and is never synced.",
                        color = colors.textSecondary
                    )
                    Text(
                        if (enabled && allowed) "Insights shows usage across this phone. Turning it off here only hides it for this profile. To revoke access for all profiles, use Android settings."
                        else if (allowed) "Android access is already on. Show this phone’s usage for this profile?"
                        else "To connect this profile, choose DOIN in Android’s Usage access list and allow access. You can change this later.",
                        color = colors.textSecondary
                    )
                    if (!enabled || !allowed) {
                        Button(
                            onClick = {
                                setEnabled(true)
                                if (!allowed) openUsageSettings(context)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (allowed) "Show in Insights" else "Continue to settings") }
                    }
                    if (enabled) {
                        TextButton(onClick = { setEnabled(false) }) {
                            Text("Turn off for this profile", color = colors.limeTextOnSurface)
                        }
                    }
                    if (allowed) {
                        TextButton(onClick = { dialog = false; openUsageSettings(context) }) {
                            Text("Android usage settings", color = colors.limeTextOnSurface)
                        }
                    }
                    TextButton(onClick = { dialog = false }) { Text("Cancel", color = colors.textSecondary) }
                }
            }
        }
    }
    return ScreenTimeControl(enabled, allowed, lifecycle, refresh) {
        allowed = ScreenTimeReader.allowed(app)
        dialog = true
    }
}
