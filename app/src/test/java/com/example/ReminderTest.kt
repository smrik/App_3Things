package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.Task
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReminderTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java)!!)
    private val notifications get() = shadowOf(app.getSystemService(NotificationManager::class.java)!!)
    private val dao get() = AppDatabase.getDatabase(app).taskDao()
    private val originalZone = TimeZone.getDefault()
    private val day = "2030-01-21"
    private val task = Task(id = 1, title = "Collect keys", isFocus = true, focusSlot = 1, targetDate = day)

    private fun at(time: String, date: String = day): Long =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse("$date $time")!!.time

    private fun alarmIntent() = Intent(shadowOf(alarms.scheduledAlarms.single().operation).savedIntent)

    @Before fun prepareDay() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        runBlocking(Dispatchers.IO) {
            AppDatabase.getDatabase(app).clearAllTables()
            dao.insertTask(task)
        }
    }

    @After fun resetZone() {
        TimeZone.setDefault(originalZone)
    }

    @Test fun offByDefaultAndDeniedPermissionKeepsTheBoardUsable() = runBlocking {
        assertNull(Reminders.time(app))
        Reminders.refresh(app, now = at("08:00"))
        assertTrue(alarms.scheduledAlarms.isEmpty())
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(Reminders.setTime(app, 540, at("08:00")))
        assertNull(Reminders.time(app))
        assertTrue(alarms.scheduledAlarms.isEmpty())
        assertTrue(dao.setCompleted(task, true))
    }

    @Test fun oneAlertOpensItsDateAndSnoozesUntilTheLastPriorityIsDone() = runBlocking {
        assertTrue(Reminders.setTime(app, 540, at("08:00")))
        Reminders.refresh(app, now = at("08:01"))
        assertEquals(at("09:00"), alarms.scheduledAlarms.single().triggerAtMs)
        val due = alarmIntent()
        Reminders.refresh(app, due, at("09:03"))
        Reminders.refresh(app, due, at("09:03"))
        val alert = notifications.allNotifications.single()
        val open = shadowOf(alert.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, open.component?.className)
        assertEquals(day, open.getStringExtra(Reminders.EXTRA_DAY))
        assertEquals(openToday(app).action, open.action)
        assertEquals(0, open.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK)
        assertTrue(open.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
        val snooze = Intent(shadowOf(alert.actions.single().actionIntent).savedIntent)
        Reminders.refresh(app, snooze, at("09:04"))
        Reminders.refresh(app, snooze, at("09:05"))
        assertEquals(at("09:19"), alarms.scheduledAlarms.single().triggerAtMs)
        assertTrue(notifications.allNotifications.isEmpty())
        Reminders.refresh(app, alarmIntent(), at("09:21"))
        assertEquals(1, notifications.allNotifications.size)
        assertTrue(dao.setCompleted(task, true))
        Reminders.refresh(app, now = at("09:22"))
        assertTrue(alarms.scheduledAlarms.isEmpty())
        assertTrue(notifications.allNotifications.isEmpty())
    }

    @Test fun reschedulesInLocalTimeAfterRebootAndOptOutRejectsAPendingAlarm() = runBlocking {
        Reminders.setTime(app, 9 * 60 + 20, at("08:00"))
        val original = alarms.scheduledAlarms.single()
        app.getSystemService(AlarmManager::class.java)!!.cancel(requireNotNull(original.operation))
        Reminders.refresh(app, Intent(Intent.ACTION_BOOT_COMPLETED), at("08:01"))
        assertEquals(at("09:20"), alarms.scheduledAlarms.single().triggerAtMs)
        val stale = alarmIntent()
        TimeZone.setDefault(TimeZone.getTimeZone("GMT-04:00"))
        Reminders.refresh(app, Intent(Intent.ACTION_TIMEZONE_CHANGED), at("04:02"))
        assertEquals(at("09:20"), alarms.scheduledAlarms.single().triggerAtMs)
        Reminders.refresh(app, stale, at("05:20"))
        assertTrue(notifications.allNotifications.isEmpty())
        val next = alarmIntent()
        Reminders.setTime(app, null, at("08:59"))
        Reminders.refresh(app, next, at("09:20"))
        assertNull(Reminders.time(app))
        assertTrue(alarms.scheduledAlarms.isEmpty())
        assertTrue(notifications.allNotifications.isEmpty())
    }

    @Test fun staleDeliverySkipsClearedDayAndSchedulesOnlyTheNextOpenDay() = runBlocking {
        dao.insertTask(task.copy(id = 2, targetDate = "2030-01-25"))
        Reminders.setTime(app, 540, at("08:00"))
        val delivery = alarmIntent()
        assertTrue(dao.moveToInbox(task))
        Reminders.refresh(app, delivery, at("09:01"))
        assertTrue(notifications.allNotifications.isEmpty())
        assertEquals(at("09:00", "2030-01-25"), alarms.scheduledAlarms.single().triggerAtMs)
    }
}
