package com.example

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.Task
import com.example.data.localDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w393dp-h852dp-port-mdpi")
class FullBoardTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val db = AppDatabase.getDatabase(ApplicationProvider.getApplicationContext<Context>())
    private val dao = db.taskDao()
    private val day = localDay()
    private val open = Task(
        id = 1, title = "Review draft", dateCreated = 10L, targetDate = day, isFocus = true, focusSlot = 1,
        notes = "Read the second page", deadline = "2032-03-01", subtasks = """["✓ First page","Second page"]""",
    )
    private val finished = Task(
        id = 2, title = "Book train", dateCreated = 20L, targetDate = day, isFocus = true, focusSlot = 2,
        isCompleted = true, dateCompleted = 50L, completedDay = day, notes = "Window seat", deadline = "2032-03-02",
    )
    private val third = Task(
        id = 3, title = "Buy bread", dateCreated = 30L, targetDate = day, isFocus = true, focusSlot = 3,
    )
    private val incoming = Task(
        id = 4, title = "Collect keys", dateCreated = 40L, notes = "Ask at reception", deadline = "2032-02-29",
    )
    private val original = listOf(open, finished, third, incoming)

    @Before fun seedBoard() = runBlocking(Dispatchers.IO) {
        db.clearAllTables()
        original.forEach { dao.insertTask(it) }
    }

    @Test fun cancelThenReplaceOpenAndCompletedPrioritiesFromInbox() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText("1 / 3 DONE")
            waitForText("INBOX · 1")
            ui.onNodeWithText("INBOX · 1").performClick()
            ui.onNodeWithTag("promote_task_4").performClick()
            for (slot in 1..3) ui.onNodeWithTag("replace_priority_$slot").assertExists()
            ui.onNodeWithText("Cancel").performClick()
            ui.onNodeWithTag("replace_priority_1").assertDoesNotExist()
            ui.onNodeWithText(incoming.title).assertIsDisplayed()
            assertEquals(original, storedTasks())

            ui.onNodeWithTag("promote_task_4").performClick()
            ui.onNodeWithTag("replace_priority_1").performScrollTo().performClick()
            waitForText(incoming.title)
            waitForText("1 / 3 DONE")
            waitForText("INBOX · 1")
            ui.onNodeWithTag("complete_checkbox_2").assertIsOn()
            ui.onNodeWithTag("focus_slot_1").performClick()
            ui.onNodeWithText("Ask at reception").assertIsDisplayed()
            ui.onNodeWithText("Due 2032-02-29").assertIsDisplayed()
            ui.onNodeWithText("Close").performClick()
            val promoted = incoming.copy(isFocus = true, focusSlot = 1, targetDate = day)
            val displaced = open.copy(isFocus = false, focusSlot = null, targetDate = null)
            assertEquals(listOf(displaced, finished, third, promoted), storedTasks())

            ui.onNodeWithText("INBOX · 1").performClick()
            ui.onNodeWithText("DUE 2032-03-01").assertIsDisplayed()
            ui.onNodeWithTag("promote_task_1").performClick()
            ui.onNodeWithTag("replace_priority_2").performScrollTo().performClick()
            waitForText("0 / 3 DONE")
            waitForText("INBOX · 0")
            ui.onAllNodesWithTag("progress_tick").assertCountEquals(3)
            ui.onNodeWithTag("complete_checkbox_2").assertIsOff()
            val archived = finished.copy(isFocus = false, focusSlot = null)
            assertEquals(listOf(open.copy(focusSlot = 2), archived, third, promoted), storedTasks())

            ui.onNodeWithText("INBOX · 0").performClick()
            ui.onNodeWithText("Inbox is clear").assertIsDisplayed()
            ui.onNodeWithText("Menu").performClick()
            ui.onNodeWithText("History").performClick()
            waitForText("1 priority done")
            ui.onNodeWithText("1 active day").assertIsDisplayed()
            ui.onAllNodesWithText(finished.title).assertCountEquals(1)
            ui.onNodeWithText(incoming.title).assertDoesNotExist()
        }
    }

    @Test fun repeatedTapsReplaceOnceAndALateDeleteCannotRemoveTheNewPriority() = runBlocking(Dispatchers.IO) {
        val results = List(3) { async { dao.replaceFromInbox(incoming.id, open) } }.awaitAll()
        assertEquals(1, results.count { it })
        assertNull(dao.deleteFromInbox(incoming.id))
        assertFalse(dao.replaceFromInbox(incoming.id, third))
        val promoted = incoming.copy(isFocus = true, focusSlot = 1, targetDate = day)
        val displaced = open.copy(isFocus = false, focusSlot = null, targetDate = null)
        assertEquals(listOf(promoted, finished, third), dao.getFocusTasksByDateNow(day).sortedBy { it.focusSlot })
        assertEquals(listOf(displaced), dao.getBacklogTasks().first())
        assertEquals(displaced, dao.deleteFromInbox(open.id))
        assertNull(dao.deleteFromInbox(open.id))
        assertFalse(dao.replaceFromInbox(open.id, third))
        assertEquals(3, dao.getAllTasks().first().size)
    }

    @Test fun outdatedSlotAndCompletionChoicesLeaveTheInboxItemUntouched() = runBlocking(Dispatchers.IO) {
        assertTrue(dao.reorderPriority(open, 3))
        assertFalse(dao.replaceFromInbox(incoming.id, open))
        val moved = open.copy(focusSlot = 3)
        val completed = moved.copy(isCompleted = true, dateCompleted = 60L, completedDay = day)
        dao.updateTask(completed)
        assertFalse(dao.replaceFromInbox(incoming.id, moved))
        assertEquals(listOf(incoming), dao.getBacklogTasks().first())
        assertEquals(listOf(completed, finished), dao.getCompletedTasks().first())
        assertEquals(listOf(third.copy(focusSlot = 1), finished, completed),
            dao.getFocusTasksByDateNow(day).sortedBy { it.focusSlot })
    }

    private fun storedTasks() = runBlocking(Dispatchers.IO) { dao.getAllTasks().first().sortedBy { it.id } }

    private fun waitForText(text: String) {
        ui.waitUntil(10_000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }
}
