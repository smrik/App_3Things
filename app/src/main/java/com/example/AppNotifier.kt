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
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.data.Task

/**
 * AppNotifier handles Notification posting and Editorial-Minimal Home Widget RemoteViews updates.
 */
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
                contentText = "All 3 completed for today! 🎉"
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_today)
                .setContentTitle("Today's 3 Priorities")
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

            val completedCount = focusTasks.count { it.isCompleted }
            val isAllCompleted = focusTasks.size == 3 && completedCount == 3
            val isEmpty = focusTasks.isEmpty()

            for (appWidgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_layout)

                // 1. Header and Title Block tap -> Opens app
                val openAppIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val openAppPendingIntent = PendingIntent.getActivity(
                    context,
                    10,
                    openAppIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                views.setOnClickPendingIntent(R.id.widget_title_block, openAppPendingIntent)
                views.setOnClickPendingIntent(R.id.widget_empty_btn, openAppPendingIntent)

                // 2. Quick Add '+' Button tap -> Opens app with next empty slot
                val firstEmptySlot = (1..3).firstOrNull { slot -> focusTasks.none { it.focusSlot == slot } } ?: 1
                val addIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("EXTRA_TARGET_SLOT", firstEmptySlot)
                }
                val addPendingIntent = PendingIntent.getActivity(
                    context,
                    20 + firstEmptySlot,
                    addIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                views.setOnClickPendingIntent(R.id.widget_add_btn, addPendingIntent)

                // 3. Status Badge ("All done! 🎉")
                if (isAllCompleted) {
                    views.setViewVisibility(R.id.widget_status_badge, View.VISIBLE)
                    views.setTextViewText(R.id.widget_status_text, "All done! 🎉")
                } else {
                    views.setViewVisibility(R.id.widget_status_badge, View.GONE)
                }

                // 4. Empty State Container vs Active Task List Card
                if (isEmpty) {
                    views.setViewVisibility(R.id.widget_empty_state, View.VISIBLE)
                    views.setViewVisibility(R.id.widget_list_card, View.GONE)
                } else {
                    views.setViewVisibility(R.id.widget_empty_state, View.GONE)
                    views.setViewVisibility(R.id.widget_list_card, View.VISIBLE)

                    // Bind 3 Focus Slots
                    val slotConfigs = listOf(
                        Triple(1, R.id.widget_row_1, Triple(R.id.widget_check_1, R.id.widget_badge_1, R.id.widget_text_1)),
                        Triple(2, R.id.widget_row_2, Triple(R.id.widget_check_2, R.id.widget_badge_2, R.id.widget_text_2)),
                        Triple(3, R.id.widget_row_3, Triple(R.id.widget_check_3, R.id.widget_badge_3, R.id.widget_text_3))
                    )

                    for ((slotId, rowId, viewTriple) in slotConfigs) {
                        val (checkId, badgeId, textId) = viewTriple
                        val task = focusTasks.find { it.focusSlot == slotId }

                        // Interactive Row Broadcast PendingIntent (toggles completion directly on home screen)
                        val toggleIntent = Intent(context, TaskWidgetProvider::class.java).apply {
                            action = TaskWidgetProvider.ACTION_TOGGLE_TASK_SLOT
                            putExtra(TaskWidgetProvider.EXTRA_SLOT_ID, slotId)
                        }
                        val togglePendingIntent = PendingIntent.getBroadcast(
                            context,
                            100 + slotId,
                            toggleIntent,
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                        )
                        views.setOnClickPendingIntent(rowId, togglePendingIntent)

                        if (task != null) {
                            if (task.isCompleted) {
                                // Completed State: Strikethrough text + muted color + checkmark
                                val span = SpannableString(task.title).apply {
                                    setSpan(StrikethroughSpan(), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                                }
                                views.setTextViewText(textId, span)
                                views.setTextColor(textId, ContextCompat.getColor(context, R.color.widget_muted))
                                views.setImageViewResource(checkId, R.drawable.widget_checkbox_checked)

                                views.setInt(badgeId, "setBackgroundResource", R.drawable.widget_badge_default)
                                views.setTextColor(badgeId, ContextCompat.getColor(context, R.color.widget_muted))

                                views.setContentDescription(
                                    rowId,
                                    "${task.title}, priority $slotId, completed. Tap to toggle completion."
                                )
                            } else {
                                // Active State: High contrast text + unchecked circle
                                views.setTextViewText(textId, task.title)
                                views.setTextColor(textId, ContextCompat.getColor(context, R.color.widget_charcoal))
                                views.setImageViewResource(checkId, R.drawable.widget_checkbox_unchecked)

                                if (slotId == 1) {
                                    views.setInt(badgeId, "setBackgroundResource", R.drawable.widget_badge_p1)
                                    views.setTextColor(badgeId, ContextCompat.getColor(context, R.color.widget_accent))
                                } else {
                                    views.setInt(badgeId, "setBackgroundResource", R.drawable.widget_badge_default)
                                    views.setTextColor(badgeId, ContextCompat.getColor(context, R.color.widget_charcoal))
                                }

                                views.setContentDescription(
                                    rowId,
                                    "${task.title}, priority $slotId, not completed. Tap to mark complete."
                                )
                            }
                        } else {
                            // Empty Slot: Refined editorial placeholder
                            val placeholder = when (slotId) {
                                1 -> "Add your top priority"
                                2 -> "Add your second priority"
                                else -> "Add your supporting priority"
                            }
                            views.setTextViewText(textId, placeholder)
                            views.setTextColor(textId, ContextCompat.getColor(context, R.color.widget_light_muted))
                            views.setImageViewResource(checkId, R.drawable.widget_checkbox_unchecked)

                            views.setInt(badgeId, "setBackgroundResource", R.drawable.widget_badge_default)
                            views.setTextColor(badgeId, ContextCompat.getColor(context, R.color.widget_light_muted))

                            views.setContentDescription(
                                rowId,
                                "Priority $slotId: empty. Tap to add priority."
                            )
                        }
                    }
                }

                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
