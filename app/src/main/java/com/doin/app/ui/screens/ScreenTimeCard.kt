package com.doin.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.doin.app.model.FocusSessionRecord
import com.doin.app.screentime.DayUsage
import com.doin.app.screentime.ScreenTimeControl
import com.doin.app.screentime.ScreenTimeReader
import com.doin.app.ui.components.DoinFormatters
import com.doin.app.ui.theme.DoinTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
internal fun ScreenTimeCard(control: ScreenTimeControl, sessions: List<FocusSessionRecord>) {
    val colors = DoinTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceStandard,
        border = BorderStroke(1.dp, colors.dividerSubtle)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Screen time today", modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge, color = colors.textPrimary
                )
                TextButton(onClick = control.manage) {
                    Text(if (control.connected) "Manage" else "Connect", color = colors.limeTextOnSurface)
                }
            }
            if (control.connected) {
                LiveUsage(control, sessions)
            } else {
                Text(
                    if (control.enabled) "Usage access is off. Allow DOIN in Android settings to see today’s report."
                    else "Compare time on your phone with focused work and see your most-used apps.",
                    style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun LiveUsage(control: ScreenTimeControl, sessions: List<FocusSessionRecord>) {
    val app = LocalContext.current.applicationContext
    val colors = DoinTheme.colors
    var retry by remember { mutableIntStateOf(0) }
    var report by remember(control.refresh, retry) { mutableStateOf<DayUsage?>(null) }
    var loading by remember(control.refresh, retry) { mutableStateOf(true) }

    LaunchedEffect(control.lifecycle, control.refresh, retry) {
        control.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                while (isActive) {
                    report = ScreenTimeReader.today(app)
                    loading = false
                    // Refresh at the next minute, including the local midnight rollover.
                    delay(60_000L - System.currentTimeMillis() % 60_000L)
                }
            } finally {
                report = null
                loading = true
            }
        }
    }

    val usage = report
    when {
        loading -> Text("Reading today’s app activity…", color = colors.textSecondary)
        usage == null -> {
            Text("Usage data is unavailable. Check Android usage access and try again.", color = colors.textSecondary)
            TextButton(onClick = { retry++ }) { Text("Retry", color = colors.limeTextOnSurface) }
        }
        usage.apps.isEmpty() -> Text("No foreground app activity reported today.", color = colors.textSecondary)
        else -> {
            val focus = remember(sessions, usage.dateIso) {
                usage.focusMillis(sessions)
            }
            val scale = maxOf(usage.total, focus)
            DurationRow("Screen time", usage.total, scale, colors.orange)
            DurationRow("DOIN focus", focus, scale, colors.limeTextOnSurface)
            Text(
                "Estimated foreground time on this phone. Focus sessions can overlap with screen time.",
                style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
            )
            HorizontalDivider(color = colors.dividerSubtle)
            MostUsedApps(usage)
        }
    }
}

@Composable
private fun MostUsedApps(usage: DayUsage) {
    val colors = DoinTheme.colors
    var showAll by remember(usage.dateIso) { mutableStateOf(false) }
    Text("Most used today", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
    usage.apps.take(3).forEach { DurationRow(it.name, it.millis, usage.total, colors.lavender) }
    if (usage.apps.size > 3) {
        TextButton(onClick = { showAll = true }) {
            Text("View all apps (${usage.apps.size})", color = colors.limeTextOnSurface)
        }
        if (showAll) {
            Dialog(onDismissRequest = { showAll = false }) {
                Surface(shape = RoundedCornerShape(24.dp), color = colors.surfaceStandard) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Apps used today", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 400.dp).weight(1f, fill = false),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(usage.apps) { DurationRow(it.name, it.millis, usage.total, colors.lavender) }
                        }
                        TextButton(onClick = { showAll = false }) {
                            Text("Close", color = colors.limeTextOnSurface)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DurationRow(label: String, millis: Long, scale: Long, tint: Color) {
    val colors = DoinTheme.colors
    val duration = if (millis in 1L..59_999L) "<1m"
        else DoinFormatters.formatDurationShort((millis / 60_000L).toInt())
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = colors.textPrimary, style = MaterialTheme.typography.bodyMedium
            )
            Text(duration, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp)).background(colors.surfaceActive)) {
            val fraction = (millis.toFloat() / scale.coerceAtLeast(1L)).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth(fraction).height(6.dp).clip(RoundedCornerShape(6.dp)).background(tint))
        }
    }
}
