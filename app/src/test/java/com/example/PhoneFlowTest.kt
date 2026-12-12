package com.example

import android.app.Application
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.assistant.PhoneAssistant
import com.example.assistant.PhoneDraft
import com.example.data.AppDatabase
import com.example.data.Task
import com.example.data.localDay
import com.example.ui.MainScreen
import com.example.ui.TaskViewModel
import com.example.data.readSteps
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w320dp-h568dp-port-mdpi")
class PhoneFlowTest {
    @get:Rule val ui = createComposeRule()
    @get:Rule val folder = TemporaryFolder()

    @Test fun anAssistantCanProposeButOnlyPhoneApprovalWritesToTheExistingPriority() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = AppDatabase.getDatabase(app)
        val dao = db.taskDao()
        val task = Task(1, "Finally deal with those emails", notes = "Keep these private",
            subtasks = """["✓ Open mail"]""", isFocus = true, targetDate = localDay(), focusSlot = 2)
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
            dao.insertTask(task)
            dao.insertTask(Task(2, "Unrelated Inbox task"))
        }
        fun read() = runBlocking(Dispatchers.IO) { dao.findTask(task.id)!! }
        val model = TaskViewModel(app)
        val api = TestPhoneApi()
        val link = PhoneAssistant(folder.root, api) { dao.getAllTasks().first() }
        ui.setContent { MyApplicationTheme { MainScreen(model, false, {}, assistant = link) } }
        ui.waitUntil(10000) { ui.onAllNodesWithText("INBOX · 1").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("INBOX · 1").performClick()
        ui.onNodeWithText("Menu").performClick()
        ui.onNodeWithText("ChatGPT").performClick()
        ui.onNodeWithTag("assistant_invite").performScrollTo().performTextInput(api.invite)
        ui.onNodeWithText("Connect").performClick()
        ui.waitUntil(10000) { !link.state.value.busy && link.state.value.sharedCount == 2 }
        val ref = api.exchanges.last().single { it.slot == 2 }.ref
        val draft = PhoneDraft("2".repeat(32), ref, listOf("Open mail.", "Read one email.", "Draft a reply."))
        api.proposal = draft
        ui.onNodeWithText("Refresh").performClick()
        ui.waitUntil(10000) { link.state.value.draftCount == 1 }
        ui.onNodeWithText("Close").performClick()
        ui.onNodeWithText("PRIORITIES").performClick()
        ui.onNodeWithTag("focus_slot_2").performClick()
        ui.onNodeWithText("Review steps").performScrollTo().performClick()
        ui.onNodeWithTag("step_input_1").assertTextContains("Read one email.")
        ui.onNodeWithTag("step_input_2").assertTextContains("Draft a reply.")
        ui.onNodeWithTag("step_input_3").assertDoesNotExist()
        ui.onNodeWithText("Discard draft").performClick()
        ui.waitUntil(10000) { !link.state.value.busy && link.state.value.draftCount == 0 }
        ui.onNodeWithText("Help me start").assertExists()
        assertNull(api.proposal)
        assertEquals(task, read())

        api.proposal = draft.copy(id = "3".repeat(32))
        runBlocking { link.refresh() }
        ui.onNodeWithText("Review steps").performScrollTo().performClick()
        ui.onNodeWithTag("step_input_1").performTextReplacement("Read the newest email")
        assertEquals(task, read())
        ui.onNodeWithText("Save steps").assertIsEnabled().performClick()
        ui.waitUntil("Review committed or save error displayed", 10000) {
            ui.onAllNodesWithTag("step_editor").fetchSemanticsNodes().isEmpty() ||
                ui.onAllNodesWithTag("step_save_error").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithTag("step_save_error").assertDoesNotExist()
        val saved = read()
        assertEquals(task, saved.copy(subtasks = task.subtasks))
        assertEquals(listOf("✓ Open mail", "Read the newest email", "Draft a reply."), saved.readSteps())
        ui.waitUntil("Updated task removed the proposal", 10000) { link.state.value.draftCount == 0 }
        runBlocking { link.refresh() }
        assertEquals(saved, read())
        assertNull(api.proposal)
        ui.onNodeWithText("Help me start").assertExists()

        ui.onNodeWithText("Close").performClick()
        val inbox = api.exchanges.last().single { it.slot == null }
        api.proposal = PhoneDraft("4".repeat(32), inbox.ref, listOf("Find the reference number."))
        runBlocking { link.refresh() }
        ui.onNodeWithText("INBOX · 1").performClick()
        ui.onNodeWithText(inbox.title).performClick()
        ui.onNodeWithText("Review steps").performScrollTo().performClick()
        ui.onNodeWithText("Save step").performClick()
        ui.waitUntil(10000) { ui.onAllNodesWithText("Find the reference number.").fetchSemanticsNodes().isNotEmpty() &&
            ui.onAllNodesWithTag("step_editor").fetchSemanticsNodes().isEmpty() }
        val changed = runBlocking(Dispatchers.IO) { dao.findTask(2)!! }
        assertFalse(changed.isFocus)
        assertEquals(listOf("Find the reference number."), changed.readSteps())
        assertEquals(saved, read())
    }
}
