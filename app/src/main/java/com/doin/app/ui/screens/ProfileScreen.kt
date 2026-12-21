package com.doin.app.ui.screens

import android.Manifest
import android.content.pm.ApplicationInfo
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import com.doin.app.focus.AlertAccess
import com.doin.app.reminders.TaskReminders
import com.doin.app.focus.FocusAlarm
import com.doin.app.focus.FocusAlerts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.TextButton
import com.doin.app.data.SyncStatus
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doin.app.model.UserProfile
import com.doin.app.screentime.ScreenTimeControl
import com.doin.app.calendar.CalendarControl
import com.doin.app.ui.components.DoinFormatters
import com.doin.app.ui.icons.DoinIcons
import com.doin.app.ui.theme.DoinTheme
import com.doin.app.viewmodel.DoinUiState

private const val PRIVACY_POLICY_URL = "https://shreya34-sys.github.io/DOIN/privacy-policy.html"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    state: DoinUiState,
    use24Hour: Boolean,
    notificationRefresh: Int,
    taskReminders: Boolean = false,
    onTaskReminders: (Boolean) -> Unit = {},
    onAccountAction: () -> Unit,
    onDeleteAccount: () -> Unit = {},
    sync: SyncStatus = SyncStatus(),
    deviceSummary: () -> String = { "" },
    configureSync: (Boolean, Boolean) -> Unit = { _, _ -> },
    onEditIdentity: () -> Unit,
    onEditGoalsSchedule: () -> Unit,
    onTogglePersonalGoal: (String) -> Unit,
    onOpenManageCategories: () -> Unit,
    onOpenRoutineTemplates: () -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    calendar: CalendarControl? = null,
    screenTime: ScreenTimeControl? = null
) {
    val colors = DoinTheme.colors
    val profile = state.data.profile
    val prefs = state.data.preferences

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 12.dp,
            bottom = 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Heading + Avatar & Identity
        item(key = "profile_header") {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Text(
                    text = "Profile",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.textPrimary
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(enabled = !profile.isSignedIn, role = Role.Button, onClick = onEditIdentity)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(64.dp),
                        shape = CircleShape,
                        color = colors.surfaceActive,
                        border = BorderStroke(1.dp, colors.dividerSubtle)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = profile.initials,
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.textPrimary
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = profile.displayName.ifBlank { "Local Profile" },
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary
                        )
                        Text(
                            text = profile.subtitle.ifBlank { if (profile.isSignedIn) "Signed in" else "Tap to personalize" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }

                    if (!profile.isSignedIn) Icon(
                        imageVector = DoinIcons.ChevronRight,
                        contentDescription = "Edit profile",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Summary Goal / Wake Up / Sleep Card
        item(key = "profile_summary") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(role = Role.Button, onClick = onEditGoalsSchedule)
                    .semantics { contentDescription = "Edit focus goal, wake up, and sleep schedule" },
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceStandard,
                border = BorderStroke(1.dp, colors.dividerSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Focus Goal",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                        Text(
                            text = "${DoinFormatters.formatDurationShort(profile.focusGoalMinutes)} / day",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colors.limeTextOnSurface
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Wake Up",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                        Text(
                            text = DoinFormatters.formatClockTime(profile.wakeUpMinute, use24Hour),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colors.textPrimary
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Sleep",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                        Text(
                            text = DoinFormatters.formatClockTime(profile.sleepMinute, use24Hour),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }

        // PERSONAL GOALS
        item(key = "profile_personal_goals") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "PERSONAL GOALS",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UserProfile.AVAILABLE_GOAL_TAGS.forEach { tag ->
                        val isSelected = tag in profile.selectedGoals
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isSelected) colors.lime else colors.surfaceStandard,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) colors.lime else colors.dividerSubtle
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable(role = Role.Checkbox, onClick = { onTogglePersonalGoal(tag) })
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) colors.onLime else colors.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        // CONNECTED ACCOUNTS
        item(key = "profile_connected_accounts") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "CONNECTED ACCOUNTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surfaceStandard,
                    border = BorderStroke(1.dp, colors.dividerSubtle)
                ) {
                    Column(Modifier.testTag("connected_accounts")) {
                        IntegrationRow(
                            icon = DoinIcons.CalendarOutline,
                            iconTint = colors.sky,
                            title = "Google Calendar",
                            subtitle = if (calendar?.connected == true) "Connected" else "Not connected",
                            onClick = { calendar?.manage?.invoke() }
                        )
                        HorizontalDivider(thickness = 1.dp, color = colors.dividerSubtle)
                        IntegrationRow(
                            icon = DoinIcons.HourglassOutline,
                            iconTint = colors.orange,
                            title = "Screen Time Access",
                            subtitle = screenTime?.subtitle ?: "Off",
                            onClick = { screenTime?.manage?.invoke() }
                        )
                    }
                }
            }
        }

        // PREFERENCES
        item(key = "profile_preferences") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "PREFERENCES",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surfaceStandard,
                    border = BorderStroke(1.dp, colors.dividerSubtle)
                ) {
                    Column {
                        PreferenceNavRow(
                            title = "Manage Categories",
                            subtitle = "${state.data.categories.size} categories",
                            onClick = onOpenManageCategories
                        )
                        HorizontalDivider(thickness = 1.dp, color = colors.dividerSubtle)
                        PreferenceNavRow(
                            title = "Routine Templates",
                            subtitle = "${state.data.templates.size} saved template(s)",
                            onClick = onOpenRoutineTemplates
                        )
                        HorizontalDivider(thickness = 1.dp, color = colors.dividerSubtle)
                        NotificationControls(
                            prefs.notificationsEnabled, notificationRefresh, onToggleNotifications,
                            taskReminders, onTaskReminders
                        )
                        HorizontalDivider(thickness = 1.dp, color = colors.dividerSubtle)
                        PreferenceSwitchRow(
                            title = "Dark Mode",
                            subtitle = null,
                            checked = prefs.darkMode,
                            enabled = true,
                            onCheckedChange = onToggleDarkMode
                        )
                        HorizontalDivider(thickness = 1.dp, color = colors.dividerSubtle)
                        PrivacyPolicyRow()
                    }
                }
            }
        }

        if (profile.isSignedIn) item(key = "cloud_sync") {
            var summary by remember { mutableStateOf<String?>(null) }
            Surface(shape = RoundedCornerShape(24.dp), color = colors.surfaceStandard) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
                    PreferenceSwitchRow(
                        title = "Cloud sync", subtitle = sync.label,
                        checked = sync.enabled, enabled = true,
                        onCheckedChange = {
                            if (it) summary = deviceSummary() else configureSync(false, false)
                        }
                    )
                    if (sync.enabled && sync.label.startsWith("Retry")) {
                        TextButton(onClick = { configureSync(true, false) }) { Text("Retry") }
                    }
                    if (sync.enabled && !sync.copied) {
                        TextButton(onClick = { summary = deviceSummary() }) { Text("Copy offline items…") }
                    }
                }
            }
            summary?.let { counts ->
                SyncConsent(profile.subtitle.ifBlank { profile.displayName }, counts, sync,
                    dismiss = { summary = null }, configureSync = configureSync)
            }
        }

        item(key = "profile_account_actions") {
            Surface(
                onClick = onAccountAction,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceStandard,
                border = BorderStroke(1.dp, colors.dividerSubtle)
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (profile.isSignedIn) "Sign out" else "Sign in",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.limeTextOnSurface
                        )
                        Text(
                            "Offline tasks stay on this phone unless copied.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                    Icon(
                        if (profile.isSignedIn) DoinIcons.LogoutOutline else DoinIcons.ChevronRight,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
        if (profile.isSignedIn) item(key = "delete_account") {
            Surface(
                onClick = onDeleteAccount,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceStandard,
                border = BorderStroke(1.dp, colors.coral.copy(alpha = 0.6f))
            ) {
                Text("Delete Account", modifier = Modifier.padding(18.dp),
                    style = MaterialTheme.typography.titleMedium, color = colors.coral)
            }
        }
    }
}

@Composable
private fun PrivacyPolicyRow() {
    val uriHandler = LocalUriHandler.current
    var showLink by remember { mutableStateOf(false) }

    PreferenceNavRow(
        title = "Privacy Policy",
        subtitle = if (showLink) "Couldn’t open browser. Tap to retry or copy the link below."
            else "Opens in your browser",
        onClick = {
            showLink = try {
                uriHandler.openUri(PRIVACY_POLICY_URL)
                false
            } catch (_: IllegalArgumentException) {
                true
            } catch (_: SecurityException) {
                true
            }
        }
    )
    if (showLink) {
        SelectionContainer(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 14.dp)) {
            Text(
                text = PRIVACY_POLICY_URL,
                style = MaterialTheme.typography.bodyMedium,
                color = DoinTheme.colors.limeTextOnSurface
            )
        }
    }
}

@Composable
private fun IntegrationRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = DoinTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }
        Icon(
            imageVector = DoinIcons.ChevronRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun PreferenceNavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = DoinTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }
        Icon(
            imageVector = DoinIcons.ChevronRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
internal fun SyncConsent(
    email: String,
    counts: String,
    sync: SyncStatus,
    dismiss: () -> Unit,
    configureSync: (Boolean, Boolean) -> Unit
) {
    Dialog(onDismissRequest = dismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = DoinTheme.colors.surfaceStandard) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Sync with $email?", style = MaterialTheme.typography.titleLarge)
                Text("Sync this account’s tasks, sessions, templates, profile and preferences.")
                Text("Offline mode on this phone has $counts.")
                Text(if (sync.copied) "You already copied offline items once."
                    else "Offline items stay on this phone unless copied. Copying once keeps the originals and skips existing IDs.")
                if (!sync.copied) TextButton(onClick = {
                    dismiss()
                    configureSync(true, true)
                }) { Text("Sync and copy offline items") }
                if (!sync.enabled) TextButton(onClick = {
                    dismiss()
                    configureSync(true, false)
                }) { Text("Sync account only") }
                TextButton(onClick = dismiss) { Text("Later") }
            }
        }
    }
}

@Composable
private fun NotificationControls(
    enabled: Boolean, refresh: Int, setEnabled: (Boolean) -> Unit,
    taskReminders: Boolean, onTaskReminders: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val prompts = remember { context.getSharedPreferences("notification_prompts", 0) }
    var access by remember(refresh) { mutableStateOf(FocusAlerts.access(context)) }
    var taskAccess by remember(refresh) { mutableStateOf(TaskReminders.access(context)) }
    var message by remember(refresh, enabled) { mutableStateOf<String?>(null) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        access = FocusAlerts.access(context)
        taskAccess = TaskReminders.access(context)
        if (granted) setEnabled(true)
        else message = "Permission not granted. You can allow notifications in Android settings."
    }
    PreferenceSwitchRow(
        title = "Notifications",
        subtitle = (if (enabled) "DOIN on · " else "DOIN off · ") + access.description,
        checked = enabled && access.allowed,
        enabled = true,
        onCheckedChange = { turnOn ->
            when {
                !turnOn -> setEnabled(false)
                access.allowed -> setEnabled(true)
                Build.VERSION.SDK_INT >= 33 && access == AlertAccess.PERMISSION &&
                    !prompts.getBoolean("asked", false) -> {
                    prompts.edit().putBoolean("asked", true).apply()
                    request.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                else -> {
                    setEnabled(true)
                    FocusAlerts.settings(context, channel = access == AlertAccess.CHANNEL)
                }
            }
        }
    )
    Column(Modifier.padding(horizontal = 18.dp)) {
        if (!access.allowed || access == AlertAccess.SILENT) {
            val channel = access == AlertAccess.CHANNEL || access == AlertAccess.SILENT
            TextButton(onClick = { FocusAlerts.settings(context, channel) }) {
                Text(if (channel) "Focus channel settings" else "Android notification settings")
            }
            if (enabled && !access.allowed) {
                TextButton(onClick = { setEnabled(false) }) { Text("Turn off in DOIN") }
            }
        }
        if (!remember(refresh) { FocusAlarm.exact(context) }) {
            Text("Timer and task alerts may be delayed while the screen is locked.",
                color = DoinTheme.colors.textSecondary, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { FocusAlerts.settings(context, alarms = true) }) { Text("Alarms & reminders") }
        }
        if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            TextButton(onClick = {
                access = FocusAlerts.access(context)
                message = FocusAlerts.post(context, enabled, test = true)
            }) { Text("Test notification") }
        }
        message?.let { Text(it, color = DoinTheme.colors.textSecondary, style = MaterialTheme.typography.bodyMedium) }
    }
    HorizontalDivider(thickness = 1.dp, color = DoinTheme.colors.dividerSubtle)
    val reason = when {
        !enabled -> "Turn on Notifications above"
        taskAccess == AlertAccess.CHANNEL -> "Task channel blocked"
        taskAccess == AlertAccess.SILENT -> "Task channel is silent"
        taskAccess.allowed -> null
        else -> taskAccess.description
    }
    PreferenceSwitchRow(
        title = "Task reminders",
        subtitle = "At task start" + (reason?.let { " · $it" } ?: ""),
        checked = taskReminders,
        enabled = enabled || taskReminders,
        onCheckedChange = { value ->
            onTaskReminders(value)
            if (value && !taskAccess.allowed) {
                if (Build.VERSION.SDK_INT >= 33 && taskAccess == AlertAccess.PERMISSION &&
                    !prompts.getBoolean("asked", false)) {
                    prompts.edit().putBoolean("asked", true).apply()
                    request.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    FocusAlerts.settings(context, channel = taskAccess == AlertAccess.CHANNEL,
                        channelId = TaskReminders.CHANNEL)
                }
            }
        }
    )
    if (enabled && (taskAccess == AlertAccess.CHANNEL || taskAccess == AlertAccess.SILENT)) {
        TextButton(modifier = Modifier.padding(horizontal = 18.dp), onClick = {
            FocusAlerts.settings(context, channel = true, channelId = TaskReminders.CHANNEL)
        }) { Text("Task channel settings") }
    }
}

@Composable
private fun PreferenceSwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = DoinTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onLime,
                checkedTrackColor = colors.lime,
                checkedBorderColor = colors.lime,
                uncheckedThumbColor = colors.textSecondary,
                uncheckedTrackColor = colors.surfaceActive,
                uncheckedBorderColor = colors.dividerSubtle
            )
        )
    }
}
