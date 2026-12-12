package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.example.data.AppDatabase
import com.example.data.asciiDigits
import com.example.data.plannerDateFormat
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Reminders.time(context) == null) return
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Reminders.refresh(context.applicationContext, intent)
            } catch (error: Exception) {
                Log.e("3Things", "Could not refresh the daily reminder", error)
            } finally {
                result.finish()
            }
        }
    }
}

internal object Reminders {
    const val EXTRA_DAY = "reminder_day"
    private const val CHANNEL = "daily_reminder"
    private const val NOTIFICATION_ID = 2
    private const val FIRE = "com.example.REMIND"
    private const val SNOOZE = "com.example.SNOOZE"
    private const val SNOOZE_MS = 15 * 60_000L
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    private const val MINUTE = "minute"
    private const val PENDING = "pending"
    private const val POSTED = "posted"
    private const val LAST_DAY = "last_day"
    private val lock = Mutex()

    private fun settings(context: Context) = context.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE)

    fun time(context: Context): Int? = settings(context).getInt(MINUTE, -1).takeIf { it in 0 until 1440 }

    private fun permitted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < 26 ||
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    suspend fun setTime(context: Context, minute: Int?, now: Long = System.currentTimeMillis()): Boolean =
        lock.withLock {
            require(minute == null || minute in 0 until 1440)
            if (minute != null && !permitted(context)) return false
            settings(context).edit {
                clear()
                if (minute != null) putInt(MINUTE, minute)
            }
            dismiss(context)
            if (minute == null) schedule(context, null) else reconcile(context, minute, null, now)
            true
        }

    suspend fun refresh(context: Context, event: Intent? = null, now: Long = System.currentTimeMillis()) {
        lock.withLock {
            val minute = time(context) ?: return
            reconcile(context, minute, event, now)
        }
    }

    // Keep just one inexact alarm. Recheck Room at delivery, including after a reboot.
    private suspend fun reconcile(context: Context, minute: Int, event: Intent?, now: Long) {
        if (!permitted(context)) {
            dismiss(context)
            schedule(context, null)
            return
        }
        val prefs = settings(context)
        val format = plannerDateFormat()
        val today = format.format(Date(now))
        val days = AppDatabase.getDatabase(context).taskDao().openPriorityDates()
            .map { it.asciiDigits() }.filter { it >= today }.toSortedSet()
        val openToday = today in days
        val clockChanged = event?.action == Intent.ACTION_TIME_CHANGED || event?.action == Intent.ACTION_TIMEZONE_CHANGED
        var lastDay = prefs.getString(LAST_DAY, null)
        if (!openToday || lastDay != today || clockChanged) dismiss(context)

        val pending = prefs.getLong(PENDING, 0L)
        val dueToday = openToday && pending > 0 && format.format(Date(pending)) == today && !clockChanged
        val stamp = event?.getLongExtra(PENDING, 0L) ?: 0L
        if (event?.action == SNOOZE && stamp > 0 && stamp == prefs.getLong(POSTED, 0L)) {
            dismiss(context)
            if (format.format(Date(now + SNOOZE_MS)) == today) {
                schedule(context, now + SNOOZE_MS)
                return
            }
        }
        if (dueToday && event?.action == FIRE && stamp == pending && now >= pending) {
            lastDay = today
            prefs.edit { putString(LAST_DAY, today) }
            notify(context, today, pending, now)
        } else if (dueToday) {
            // Preserve a snooze or an inexact alarm still awaiting Android delivery.
            schedule(context, pending)
            return
        }

        // Compute each day from its wall clock, including across daylight saving changes.
        val atTime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val localTime = String.format(Locale.US, "%02d:%02d", minute / 60, minute % 60)
        val next = days.firstNotNullOfOrNull { day ->
            if (day == lastDay) return@firstNotNullOfOrNull null
            val date = atTime.parse("$day $localTime", ParsePosition(0))
            date?.time?.takeIf { it > now && format.format(date) == day }
        }
        schedule(context, next)
    }

    private fun action(context: Context, name: String, stamp: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).setAction(name).putExtra(PENDING, stamp)
        return PendingIntent.getBroadcast(context, NOTIFICATION_ID, intent, FLAGS)
    }

    private fun schedule(context: Context, at: Long?) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val operation = action(context, FIRE, at ?: 0L)
        if (at == null) manager.cancel(operation)
        else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
        settings(context).edit { putLong(PENDING, at ?: 0L) }
    }

    private fun dismiss(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        settings(context).edit { remove(POSTED) }
    }

    private fun notify(context: Context, today: String, stamp: Long, now: Long) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Daily reminder", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val open = openToday(context).apply {
            putExtra(EXTRA_DAY, today)
        }
        val midnight = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_today)
            .setContentTitle("Today’s priorities")
            .setContentText("You have unfinished work for today.")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(PendingIntent.getActivity(context, NOTIFICATION_ID, open, FLAGS))
            .setAutoCancel(true)
            .setTimeoutAfter(midnight - now)
        if (now + SNOOZE_MS < midnight) {
            builder.addAction(android.R.drawable.ic_lock_idle_alarm, "Snooze 15 min", action(context, SNOOZE, stamp))
        }
        try {
            manager.notify(NOTIFICATION_ID, builder.build())
            settings(context).edit { putLong(POSTED, stamp) }
        } catch (_: SecurityException) {
            // Notification permission can change between the Room check and delivery.
            dismiss(context)
        }
    }
}
