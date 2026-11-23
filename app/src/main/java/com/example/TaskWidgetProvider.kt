package com.example

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import com.example.data.AppDatabase
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Editorial-Minimal Home Screen Widget Provider ("3 Things")
 * Best practices:
 * 1. Instant background database toggles on task click with reactive widget refresh
 * 2. Broadcast handling for toggling completion directly from home screen
 * 3. Deep links to open app / add specific priority slot
 */
class TaskWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_TOGGLE_TASK_SLOT = "com.example.ACTION_TOGGLE_TASK_SLOT"
        const val EXTRA_SLOT_ID = "EXTRA_SLOT_ID"
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        CoroutineScope(Dispatchers.IO).launch {
            val db = AppDatabase.getDatabase(context)
            val focusTasks = db.taskDao().getFocusTasksByDateNow(today)
            AppNotifier.updateNotificationAndWidget(context, focusTasks)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_TASK_SLOT) {
            val slotId = intent.getIntExtra(EXTRA_SLOT_ID, 1)
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
            CoroutineScope(Dispatchers.IO).launch {
                val db = AppDatabase.getDatabase(context)
                val focusTasks = db.taskDao().getFocusTasksByDateNow(today)
                val task = focusTasks.find { it.focusSlot == slotId }
                if (task != null) {
                    val newCompleted = !task.isCompleted
                    val updatedTask = task.copy(
                        isCompleted = newCompleted,
                        dateCompleted = if (newCompleted) System.currentTimeMillis() else null
                    )
                    db.taskDao().updateTask(updatedTask)
                    val updatedList = db.taskDao().getFocusTasksByDateNow(today)
                    AppNotifier.updateNotificationAndWidget(context, updatedList)
                } else {
                    // Empty slot tapped - launch app to add priority
                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra("EXTRA_TARGET_SLOT", slotId)
                    }
                    context.startActivity(openIntent)
                }
            }
        }
    }
}
