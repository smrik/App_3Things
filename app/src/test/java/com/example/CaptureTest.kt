package com.example

import android.content.Context
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.AppDatabase
import com.example.data.Task
import com.example.data.localDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-port-mdpi")
class CaptureTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val db get() = AppDatabase.getDatabase(context)
    private val input get() = ui.onNodeWithTag("backlog_input_field")
    private val add get() = ui.onNodeWithTag("backlog_add_button")

    @Before fun clearDatabase() {
        runBlocking(Dispatchers.IO) { db.clearAllTables() }
    }

    @Test fun pasteCanBeEditedBeforeSavingOnceAndPreservesIntentionalRepeats() {
        val priority = Task(id = 1, title = "Today", targetDate = localDay(), isFocus = true, focusSlot = 1)
        runBlocking(Dispatchers.IO) { db.taskDao().insertTask(priority) }
        ActivityScenario.launch(MainActivity::class.java).use {
            ui.onNodeWithContentDescription("Quick capture").performClick()
            input.performTextReplacement("  \n\t")
            add.assertIsNotEnabled()
            input.performTextReplacement("Read\r\n\r\n Book tickets \nRead")
            ui.onNodeWithText("Add 3 tasks").assertIsDisplayed()
            input.performTextReplacement("Read\n\n Book train \nRead")
            add.performSemanticsAction(SemanticsActions.OnClick) { click ->
                click()
                click()
            }
            waitForInbox(3)
            assertEquals(listOf("Read", "Book train", "Read"), inbox().map { it.title })
            val chosen = runBlocking(Dispatchers.IO) { db.taskDao().getFocusTasksByDateNow(localDay()) }
            assertEquals(listOf(priority), chosen)
        }
    }

    @Test fun repeatedNotesCountTowardsTheBatchLimitAndCanBeEditedBeforeSaving() {
        val titles = (1..64).joinToString("\n") { "Task $it" }
        val notes = "n".repeat(MAX_DRAFT_CHARS / 64)
        ActivityScenario.launch(MainActivity::class.java).use {
            ui.onNodeWithContentDescription("Quick capture").performClick()
            input.performTextReplacement(titles)
            val details = ui.onNodeWithTag("capture_notes")
            details.performTextReplacement(notes)
            ui.onNodeWithText("The notes are too long to copy to every task.", substring = true).assertExists()
            add.assertIsNotEnabled()
            details.performImeAction()
            input.assertTextContains(titles)
            details.assertTextContains(notes)
            assertEquals(emptyList<Task>(), inbox())

            details.performTextReplacement("Short note")
            add.assertIsEnabled().performClick()
            waitForInbox(64)
            assertEquals(List(64) { "Short note" }, inbox().map { it.notes })
        }
    }

    @Test fun oversizedInputRejectsTheWholePasteAndPreservesTheCurrentDraft() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ui.onNodeWithContentDescription("Quick capture").performClick()
            input.performTextReplacement("Keep this draft")
            input.performTextReplacement("x".repeat(MAX_DRAFT_CHARS + 1))
            input.assertTextContains("Keep this draft")
            add.assertIsNotEnabled()
            scenario.recreate()
            input.assertTextContains("Keep this draft")
            input.performTextReplacement("Book train")
            add.performClick()
            waitForInbox(1)
            assertEquals("Book train", inbox().single().title)
        }
    }

    @Test fun shareKeepsOriginalTextThroughTitleEditAndRecreation() {
        val original = "Read the article\nhttps://example.org/article"
        ActivityScenario.launch<MainActivity>(share(original)).use { scenario ->
            input.assertTextContains("Read the article")
            input.performTextReplacement("Compare sources")
            scenario.recreate()
            input.assertTextContains("Compare sources")
            add.performClick()
            waitForInbox(1)
            scenario.recreate()
            waitForInbox(1)
            input.assertDoesNotExist()
            val saved = inbox().single()
            assertEquals("Compare sources", saved.title)
            assertEquals(original, saved.notes)
        }
    }

    @Test fun cancelAndSubsequentShareDoNotReplayTheFirstIntent() {
        val link = "https://example.org/recipe"
        ActivityScenario.launch<MainActivity>(share(link)).use { scenario ->
            input.assertTextContains(link)
            ui.onNodeWithText("Cancel").performClick()
            scenario.recreate()
            input.assertDoesNotExist()
            assertEquals(emptyList<Task>(), inbox())

            scenario.onActivity { activity ->
                val instrumentation = InstrumentationRegistry.getInstrumentation()
                instrumentation.callActivityOnNewIntent(activity, share(link))
                instrumentation.callActivityOnNewIntent(activity, share(link))
            }
            input.performTextReplacement("Make soup")
            add.performClick()
            waitForInbox(1)
            input.assertDoesNotExist()
            assertEquals(link, inbox().single().notes)
        }
    }

    @Test fun widgetAndShareDuringAnEditKeepTheOriginalDraftAndThenOpenToday() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val today = localDay()
            ui.onNodeWithTag("weekly_ribbon").performTouchInput { swipeLeft() }
            ui.waitUntil(5000) { ui.onNodeWithContentDescription(today).isNotDisplayed() }
            ui.onNodeWithContentDescription("Quick capture").performClick()
            input.performTextReplacement("First draft")
            scenario.onActivity { activity ->
                val instrumentation = InstrumentationRegistry.getInstrumentation()
                instrumentation.callActivityOnNewIntent(activity, openToday(activity))
                instrumentation.callActivityOnNewIntent(activity, share("Second draft"))
            }
            input.assertTextContains("First draft")
            add.performClick()
            ui.waitUntil(5000) { ui.onAllNodesWithText("Second draft").fetchSemanticsNodes().isNotEmpty() }
            input.assertTextContains("Second draft")
            add.performClick()
            waitForInbox(2)
            ui.waitUntil(5000) { ui.onNode(hasContentDescription(today) and isSelected()).isDisplayed() }
            ui.onNodeWithContentDescription(today).assertIsSelected()
            assertEquals(setOf("First draft", "Second draft"), inbox().map { it.title }.toSet())
        }
    }

    private fun share(text: String) = Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_SEND
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }

    private fun waitForInbox(count: Int) {
        ui.waitUntil(10_000) { ui.onAllNodesWithText("INBOX · $count").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun inbox() = runBlocking(Dispatchers.IO) { db.taskDao().getBacklogTasks().first() }
}
