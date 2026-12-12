package com.example

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.Task
import com.example.data.localDay
import com.example.ui.readSteps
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
        ui.waitUntil(10000) { ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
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
            click("Help me start")
            waitForTag("step_editor")
            ui.onNodeWithTag("step_input_1").assertTextContains("Find the dentist’s phone number or booking page.")
            ui.onNodeWithTag("step_input_2").assertDoesNotExist()
            ui.onNodeWithTag("step_cancel").performClick()
            assertEquals(task, stored())
            click("Break it down")
            waitForTag("step_editor")
            ui.onNodeWithTag("step_input_3").assertExists()
            ui.onNodeWithTag("step_input_1").performTextReplacement("Open the clinic website")
            assertEquals(task, stored())
            scenario.recreate()
            waitForTag("step_editor")
            ui.onNodeWithTag("step_input_1").assertTextContains("Open the clinic website")
            ui.onNodeWithTag("step_save").performClick()
            ui.waitUntil(10000) { ui.onAllNodesWithText("Edit steps").fetchSemanticsNodes().isNotEmpty() }
            assertEquals(3, stored().readSteps()?.size)
            assertEquals(task.notes, stored().notes)
            click("Open the clinic website")
            ui.waitUntil(5000) { stored().readSteps()?.first() == "✓ Open the clinic website" }
            val snapshot = stored()
            click("Break it down")
            waitForTag("step_editor")
            ui.onNodeWithTag("step_cancel").performClick()
            assertEquals(snapshot, stored())
            click("Edit steps")
            ui.onNodeWithTag("step_input_2").performScrollTo().performTextReplacement("Check Tuesday")
            ui.onNodeWithTag("step_save").performClick()
            ui.waitUntil(5000) { stored().readSteps()?.get(1) == "Check Tuesday" }
            assertEquals("✓ Open the clinic website", stored().readSteps()?.first())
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
        assertTrue(dao.saveSteps(task, """["New"]"""))
        assertFalse(dao.saveSteps(task, """["Stale"]"""))
        val snapshot = dao.findTask(task.id)!!
        assertTrue(dao.moveToInbox(snapshot))
        assertFalse(dao.saveSteps(snapshot, """["Rejected"]"""))
        assertEquals(listOf("New"), dao.findTask(task.id)!!.readSteps())
    }
}
