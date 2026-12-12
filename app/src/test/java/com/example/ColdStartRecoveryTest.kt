package com.example

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.Task
import com.example.data.localDay
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-port")
class ColdStartRecoveryTest {
    @get:Rule val ui = createEmptyComposeRule()

    @Test fun firstLaunchWithExistingTasksThenTimeZoneChangeAndRelaunch() {
        val originalZone = TimeZone.getDefault()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getDatabase(context)
        val dao = db.taskDao()
        try {
            // At any instant these offsets fall on different local days.
            TimeZone.setDefault(TimeZone.getTimeZone("GMT-12:00"))
            val open = Task(id = 1, title = "Open", targetDate = localDay(), isFocus = true, focusSlot = 1)
            val missed = open.copy(id = 2, title = "Missed", targetDate = "2020-02-29")
            runBlocking(Dispatchers.IO) {
                db.clearAllTables()
                dao.insertTask(open)
                dao.insertTask(missed)
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                waitForCount(1)
                ui.onNodeWithText("Open").assertIsDisplayed()
                scenario.onActivity {
                    TimeZone.setDefault(TimeZone.getTimeZone("GMT+14:00"))
                    it.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED))
                }
                waitForCount(2)
            }
            ActivityScenario.launch(MainActivity::class.java).use {
                waitForCount(2)
                ui.onNodeWithText("INBOX · 2").performClick()
                ui.onNodeWithText("Open").assertIsDisplayed()
                ui.onNodeWithText("Missed").assertIsDisplayed()
                ui.onNodeWithText("Roll over").assertDoesNotExist()
            }
            assertEquals(2, runBlocking(Dispatchers.IO) { dao.getAllTasks().first().size })
        } finally {
            TimeZone.setDefault(originalZone)
        }
    }

    private fun waitForCount(count: Int) {
        ui.waitUntil(10_000) {
            ui.onAllNodesWithText("INBOX · $count").fetchSemanticsNodes().isNotEmpty()
        }
    }
}
