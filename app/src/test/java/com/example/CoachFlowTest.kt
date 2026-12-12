package com.example

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.AppDatabase
import com.example.data.Task
import com.example.data.localDay
import com.example.data.readSteps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w320dp-h568dp-port-mdpi")
class CoachFlowTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val db = AppDatabase.getDatabase(ApplicationProvider.getApplicationContext<Context>())
    private val dao = db.taskDao()
    private val task = Task(id = 10, title = "Book a dentist appointment", notes = "Keep my notes private",
        isFocus = true, targetDate = localDay(), focusSlot = 2)
    private fun stored() = runBlocking(Dispatchers.IO) { dao.findTask(task.id)!! }
    private fun waitForTag(tag: String) {
        ui.waitUntil(conditionDescription = "Waiting for $tag", timeoutMillis = 10000) {
            ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }
    private fun click(label: String) = ui.onNodeWithText(label).performScrollTo().performClick()

    @Before fun seed() {
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
            dao.insertTask(task)
            dao.insertTask(Task(id = 20, title = "Collect a parcel"))
        }
    }

    @Test fun anOfflineStepNeedsApprovalAndManualEditsPreserveCompletion() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitForTag("focus_slot_2")
            ui.onNodeWithTag("focus_slot_2").performClick()
            ui.onNodeWithText("More options").assertIsDisplayed()
            listOf("Add steps", "Add deadline", "Move priority up", "Move to tomorrow", "On-device models", "Break it down")
                .forEach { ui.onNodeWithText(it).assertDoesNotExist() }
            click("Help me start")
            waitForTag("step_editor")
            ui.onNodeWithTag("step_input_1").assertTextContains("Find the dentist’s phone number or booking page.")
            ui.onNodeWithTag("step_input_2").assertDoesNotExist()
            ui.onNodeWithTag("step_cancel").performClick()
            waitForTag("task_more")
            assertEquals(task, stored())
            ui.onNodeWithText("Help me start").assertIsDisplayed().performClick()
            waitForTag("step_editor")
            ui.onNodeWithTag("step_input_1").performTextReplacement("Open the clinic website")
            click("Show more steps")
            ui.onNodeWithTag("step_input_3").assertExists()
            ui.onNodeWithTag("step_input_1").assertTextContains("Open the clinic website")
            assertEquals(task, stored())
            scenario.recreate()
            waitForTag("step_editor")
            ui.onNodeWithTag("step_input_1").assertTextContains("Open the clinic website")
            ui.onNodeWithTag("step_save").performClick()
            waitForTag("task_more")
            ui.onNodeWithText("Edit steps").assertDoesNotExist()
            assertEquals(3, stored().readSteps()?.size)
            assertEquals(task.notes, stored().notes)
            click("Open the clinic website")
            ui.waitUntil(5000) { stored().readSteps()?.first() == "✓ Open the clinic website" }
            val snapshot = stored()
            click("Help me start")
            waitForTag("step_editor")
            ui.onNodeWithTag("step_cancel").performClick()
            assertEquals(snapshot, stored())
            ui.onNodeWithTag("task_more").performClick()
            click("Edit steps")
            ui.onNodeWithTag("step_input_2").performScrollTo().performTextReplacement("Check Tuesday")
            ui.onNodeWithTag("step_save").performClick()
            ui.waitUntil(5000) { stored().readSteps()?.get(1) == "Check Tuesday" }
            assertEquals("✓ Open the clinic website", stored().readSteps()?.first())
        }
    }

    @Test fun inboxActionsStayInTheMenuAndIncomingSharesWaitForTheDialog() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitForTag("focus_slot_2")
            ui.onNodeWithText("INBOX · ", substring = true).performClick()
            waitForTag("inbox_menu")
            listOf("History", "Reminders", "On-device models").forEach { ui.onNodeWithText(it).assertDoesNotExist() }
            ui.onNodeWithContentDescription("Switch to dark mode").assertDoesNotExist()
            ui.onNodeWithText("Menu").performClick()
            scenario.recreate()
            ui.onNodeWithText("History").assertIsDisplayed()
            ui.onNodeWithText("Reminders").assertIsDisplayed()
            ui.onNodeWithText("On-device models").performClick()
            ui.onNodeWithText("Offline models").assertIsDisplayed()
            scenario.onActivity { activity ->
                val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Parcel link")
                InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(activity, share)
            }
            ui.onNodeWithTag("backlog_input_field").assertDoesNotExist()
            ui.waitUntil(5000) { ui.onAllNodesWithText("IN USE · POTION 2M").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("Close").performClick()
            waitForTag("backlog_input_field")
            ui.onNodeWithTag("backlog_input_field").assertTextContains("Parcel link")
            ui.onNodeWithText("Cancel").performClick()
            ui.onNodeWithText("Menu").assertIsDisplayed()
            ui.onNodeWithText("History").assertDoesNotExist()
        }
    }

    @Test fun deleteIsAvailableInsideInboxDetailsAndCanBeUndone() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForTag("focus_slot_2")
            ui.onNodeWithText("INBOX · ", substring = true).performClick()
            waitForTag("promote_task_20")
            ui.onNodeWithTag("delete_backlog_task_20").assertDoesNotExist()
            ui.onNodeWithText("Collect a parcel").performClick()
            ui.onNodeWithText("Delete task").assertIsDisplayed().performClick()
            waitForTag("empty_backlog_state")
            ui.waitUntil(5000) { ui.onAllNodesWithText("Undo").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("Undo").performClick()
            waitForTag("promote_task_20")
            ui.onNodeWithText("Collect a parcel").assertIsDisplayed()
            ui.onNodeWithText("Delete task").assertDoesNotExist()
            assertEquals(task, stored())
        }
    }

    @Test fun proposedPlanCanBeDeclinedThenApprovedWithoutChangingOccupiedSlots() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForTag("focus_slot_2")
            ui.waitUntil(5000) { ui.onAllNodesWithText("INBOX · 1").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("INBOX · 1").performClick()
            ui.onNodeWithTag("plan_open").performClick()
            ui.onNodeWithText("Cancel").performClick()
            assertFalse(runBlocking(Dispatchers.IO) { dao.findTask(20)!!.isFocus })
            ui.onNodeWithTag("plan_open").performClick()
            ui.onNodeWithTag("plan_confirm").performClick()
            waitForTag("focus_slot_1")
            assertEquals(task, stored())
            assertEquals(1, runBlocking(Dispatchers.IO) { dao.findTask(20)!!.focusSlot })
        }
    }

    @Test fun aMovedPriorityLeavesTheDraftOpenButCannotBeOverwritten() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForTag("focus_slot_2")
            ui.onNodeWithTag("focus_slot_2").performClick()
            ui.onNodeWithTag("task_more").performClick()
            click("Add steps")
            ui.onNodeWithTag("step_input_1").performTextReplacement("Keep this draft")
            assertTrue(runBlocking(Dispatchers.IO) { dao.moveToInbox(task) })
            ui.waitUntil(5000) { ui.onAllNodesWithText("INBOX · 2").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithTag("step_save").performClick()
            waitForTag("step_save_error")
            ui.onNodeWithTag("step_input_1").assertTextContains("Keep this draft")
            assertFalse(stored().isFocus)
            assertEquals("[]", stored().subtasks)
            ui.onNodeWithTag("step_cancel").performClick()
            ui.onNodeWithContentDescription("Quick capture").performClick()
            ui.onNodeWithTag("backlog_input_field").assertIsDisplayed()
        }
    }

    @Test fun staleReviewCannotOverwriteNewerStepsOrRestoreAnOldAssignment() = runBlocking(Dispatchers.IO) {
        assertFalse(dao.saveSteps(task.copy(dateCreated = task.dateCreated - 1), """["Reused ID"]"""))
        assertFalse(dao.saveSteps(task.copy(deadline = "2035-01-02"), """["Old deadline"]"""))
        assertFalse(dao.saveSteps(task.copy(focusSlot = 1), """["Old slot"]"""))
        assertTrue(dao.saveSteps(task, """["New"]"""))
        assertFalse(dao.saveSteps(task, """["Stale"]"""))
        val snapshot = dao.findTask(task.id)!!
        assertTrue(dao.moveToInbox(snapshot))
        assertFalse(dao.saveSteps(snapshot, """["Rejected"]"""))
        assertEquals(listOf("New"), dao.findTask(task.id)!!.readSteps())
    }
}
