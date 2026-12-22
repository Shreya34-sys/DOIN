package com.doin.app.widgets

import android.content.Context
import android.content.Intent
import com.doin.app.MainActivity

object WidgetRoutes {
    const val ACTION_OPEN_HOME = "com.doin.app.WIDGET_OPEN_HOME"
    const val ACTION_ADD_TASK = "com.doin.app.WIDGET_ADD_TASK"
    const val ACTION_OPEN_INSIGHTS = "com.doin.app.WIDGET_OPEN_INSIGHTS"
    const val ACTION_OPEN_FOCUS = "com.doin.app.WIDGET_OPEN_FOCUS"
    const val ACTION_OPEN_PLANNER = "com.doin.app.WIDGET_OPEN_PLANNER"
    const val EXTRA_TASK_ID = "widget_task_id"

    fun intentFor(
        context: Context,
        action: String,
        taskId: String? = null
    ): Intent {
        return Intent(context, MainActivity::class.java).apply {
            this.action = action
            if (taskId != null) {
                putExtra(EXTRA_TASK_ID, taskId)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
    }
}
