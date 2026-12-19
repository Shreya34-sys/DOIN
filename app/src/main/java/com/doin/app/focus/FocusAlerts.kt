package com.doin.app.focus

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.doin.app.MainActivity
import com.doin.app.R

enum class AlertAccess(val description: String) {
    PERMISSION("Android permission needed"),
    BLOCKED("Android notifications blocked"),
    CHANNEL("Focus timer channel blocked"),
    SILENT("Focus timer channel is silent"),
    READY("Focus timer channel enabled");

    val allowed get() = this == READY || this == SILENT
}

object FocusAlerts {
    const val OPEN = "com.doin.app.OPEN_FOCUS"
    const val CHANNEL = "focus_timer"

    fun access(context: Context, channelId: String = CHANNEL, name: String = "Focus timer"): AlertAccess {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(channelId, name, NotificationManager.IMPORTANCE_DEFAULT))
            manager.getNotificationChannel(channelId)
        } else null
        return when {
            Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED -> AlertAccess.PERMISSION
            !manager.areNotificationsEnabled() -> AlertAccess.BLOCKED
            Build.VERSION.SDK_INT >= 26 && channel != null -> when {
                channel.importance == NotificationManager.IMPORTANCE_NONE -> AlertAccess.CHANNEL
                channel.importance < NotificationManager.IMPORTANCE_DEFAULT || channel.sound == null -> AlertAccess.SILENT
                else -> AlertAccess.READY
            }
            else -> AlertAccess.READY
        }
    }

    fun settings(context: Context, channel: Boolean = false, alarms: Boolean = false, channelId: String = CHANNEL) {
        val uri = Uri.parse("package:${context.packageName}")
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)
        val intent = when {
            alarms && Build.VERSION.SDK_INT >= 31 -> Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, uri)
            Build.VERSION.SDK_INT >= 26 -> Intent(if (channel) Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
                else Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
            else -> details
        }
        runCatching { context.startActivity(intent) }.onFailure { context.startActivity(details) }
    }

    fun post(context: Context, enabled: Boolean, test: Boolean = false, isBreak: Boolean = false): String {
        if (!enabled) return "Turn on Notifications in DOIN first."
        val access = access(context)
        if (!access.allowed) return access.description
        val open = Intent(context, MainActivity::class.java).setAction(OPEN)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(context, 41, open, PendingIntent.FLAG_IMMUTABLE)
        val alert = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_focus_alert)
            .setContentTitle(when {
                test -> "DOIN test notification"
                isBreak -> "Break complete"
                else -> "Focus timer complete"
            })
            .setContentText("Tap to open Focus")
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setDefaults(Notification.DEFAULT_ALL)
            .build()
        return try {
            context.getSystemService(NotificationManager::class.java).notify(if (test) 42 else 41, alert)
            "Posted. Check the notification shade."
        } catch (_: SecurityException) {
            "Check Android notification settings."
        }
    }
}
