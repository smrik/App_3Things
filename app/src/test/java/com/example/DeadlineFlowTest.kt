package com.example

import android.app.DatePickerDialog
import android.content.Context
import android.content.DialogInterface
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.localDay
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w393dp-h852dp-port-mdpi")
class DeadlineFlowTest {
    @get:Rule val ui = createEmptyComposeRule()

    @Test fun inboxDeadlineFollowsPriorityUntilRemoved() {
        val db = AppDatabase.getDatabase(ApplicationProvider.getApplicationContext<Context>())
        val dao = db.taskDao()
        runBlocking(Dispatchers.IO) { db.clearAllTables() }

        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            ui.onNodeWithContentDescription("Quick capture").performClick()
            ui.onNodeWithTag("backlog_input_field").performTextInput("Renew library card")
            ui.onNodeWithTag("choose_deadline").performScrollTo().performClick()
            ui.waitForIdle()
            activity.onActivity {
                val picker = ShadowDialog.getLatestDialog() as DatePickerDialog
                picker.updateDate(2032, Calendar.FEBRUARY, 29)
                picker.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            }
            waitForText("Due 2032-02-29")
            ui.onNodeWithTag("backlog_add_button").performClick()
            waitForText("INBOX · 1")
            val saved = runBlocking(Dispatchers.IO) { dao.getBacklogTasks().first().single() }
            assertEquals("2032-02-29", saved.deadline)
            assertNull(saved.targetDate)

            ui.onNodeWithText("INBOX · 1").performClick()
            ui.onNodeWithText("DUE 2032-02-29").assertIsDisplayed()
            ui.onNodeWithText("Renew library card").performClick()
            ui.onNodeWithText("Due 2032-02-29").assertIsDisplayed()
            ui.onNodeWithText("Close").performClick()
            ui.onNodeWithText("Plan").assertContentDescriptionEquals("Plan Renew library card").performClick()
            waitForText("Inbox is clear")

            ui.onNodeWithText("PRIORITIES").performClick()
            waitForText("Renew library card")
            ui.onNodeWithTag("focus_slot_1").performClick()
            ui.onNodeWithText("Due 2032-02-29").assertIsDisplayed()
            ui.onNodeWithTag("choose_deadline").assertDoesNotExist()
            ui.onNodeWithContentDescription("Remove deadline").assertDoesNotExist()
            ui.onNodeWithTag("task_more").performClick()
            ui.onNodeWithText("Add steps").assertIsDisplayed()
            ui.onNodeWithContentDescription("Remove deadline").performClick()
            waitForText("Add deadline")
            ui.onNodeWithText("Back").performClick()
            ui.onNodeWithText("Due 2032-02-29").assertDoesNotExist()
            ui.onNodeWithText("Close").performClick()
            val priority = runBlocking(Dispatchers.IO) { dao.getFocusTasksByDateNow(localDay()).single() }
            assertEquals(saved.id, priority.id)
            assertEquals(1, priority.focusSlot)
            assertNull(priority.deadline)
        }
    }

    private fun waitForText(text: String) {
        ui.waitUntil(10_000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }
}
