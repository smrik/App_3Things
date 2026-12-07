package com.example

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.data.Task

object AppNotifier {
    private const val CHANNEL_ID = "task_progress_channel"
    private const val NOTIFICATION_ID = 1

    fun createNotificationChannel(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val name = "Task Progress"
                val descriptionText = "Displays progress of your core 3 daily tasks"
                val importance = NotificationManager.IMPORTANCE_LOW
                val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                    description = descriptionText
                    setShowBadge(false)
                }
                val notificationManager: NotificationManager? =
                    context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                notificationManager?.createNotificationChannel(channel)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun updateNotificationAndWidget(context: Context, focusTasks: List<Task>) {
        try {
            updateNotification(context, focusTasks)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        try {
            updateWidget(context, focusTasks)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun updateNotification(context: Context, focusTasks: List<Task>) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    return
                }
            }
            
            val completedCount = focusTasks.count { it.isCompleted }
            
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            val pendingIntent: PendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            var contentText = if (focusTasks.isEmpty()) {
                "No core tasks set for today"
            } else {
                "$completedCount of 3 completed"
            }
            
            if (focusTasks.size == 3 && completedCount == 3) {
                contentText = "All core tasks completed! 🎉"
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_today)
                .setContentTitle("Today's Focus")
                .setContentText(contentText)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(pendingIntent)
                .setSilent(true)
                .setOngoing(completedCount < 3 && focusTasks.isNotEmpty())

            with(NotificationManagerCompat.from(context)) {
                if (areNotificationsEnabled()) {
                    notify(NOTIFICATION_ID, builder.build())
                }
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun updateWidget(context: Context, focusTasks: List<Task>) {
        try {
            val appWidgetManager = AppWidgetManager.getInstance(context) ?: return
            val componentName = ComponentName(context, TaskWidgetProvider::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName) ?: return
            if (appWidgetIds.isEmpty()) return

            for (appWidgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_layout)

                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                val pendingIntent: PendingIntent = PendingIntent.getActivity(
                    context,
                    0,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                views.setOnClickPendingIntent(R.id.widget_container, pendingIntent)

                // Safely get task 1, 2, 3
                val t1 = focusTasks.find { it.focusSlot == 1 }
                val t2 = focusTasks.find { it.focusSlot == 2 }
                val t3 = focusTasks.find { it.focusSlot == 3 }
                
                val activeColor = context.getColor(R.color.widget_ink)
                val completedColor = context.getColor(R.color.widget_secondary)

                val updateView = { id: Int, t: Task?, label: String ->
                    if (t != null) {
                        views.setTextViewText(id, "0$label   ${if (t.isCompleted) "✓ " else ""}${t.title}")
                        views.setTextColor(id, if (t.isCompleted) completedColor else activeColor)
                    } else {
                        views.setTextViewText(id, "0$label   —")
                        views.setTextColor(id, completedColor) // Dim empty slots
                    }
                }

                updateView(R.id.widget_task_1, t1, "1")
                updateView(R.id.widget_task_2, t2, "2")
                updateView(R.id.widget_task_3, t3, "3")

                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
