package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w393dp-h851dp-mdpi")
class ArchivePriorityTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun startWithEmptyBoardAndInbox() {
        val db = AppDatabase.getDatabase(compose.activity)
        runBlocking(Dispatchers.IO) { db.clearAllTables() }
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("Choose from inbox").fetchSemanticsNodes().size == 3 &&
                compose.onAllNodesWithText("INBOX · 0").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun capturedTaskCanBePickedForASpecificSlot() {
        compose.onNodeWithContentDescription("Quick capture").performClick()
        compose.onNodeWithTag("backlog_input_field").performTextInput("Collect keys")
        compose.onNodeWithText("Add task").performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("INBOX · 1").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Set priority 3").performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("Collect keys").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Collect keys").performClick()
        compose.waitUntil(15_000) {
            runCatching { compose.onNodeWithTag("complete_checkbox_3").performScrollTo().assertIsDisplayed() }.isSuccess
        }
        compose.onNodeWithText("Collect keys").assertIsDisplayed()
    }

    @Test
    fun clearingCompletedPriorityFreesSlotAndKeepsTaskOutOfInbox() {
        compose.onNodeWithText("Today").assertIsDisplayed()
        compose.onNodeWithContentDescription("Set priority 1").performClick()
        compose.onNodeWithTag("new_focus_input").performTextInput("Buy coffee")
        compose.onNodeWithTag("confirm_focus_add").performClick()
        val priority = compose.onNodeWithText("Buy coffee")
        compose.waitUntil(15_000) {
            runCatching { priority.assertIsDisplayed() }.isSuccess
        }
        priority.assertIsDisplayed()
        compose.onNodeWithTag("complete_checkbox_1").performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("1 / 1 DONE").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("focus_slot_1").performClick()
        val clearCompleted = compose.onNodeWithTag("archive_button")
        compose.waitUntil(15_000) {
            runCatching { clearCompleted.performScrollTo().assertIsDisplayed() }.isSuccess
        }
        compose.onNodeWithText("Help me start").assertDoesNotExist()
        compose.onNodeWithTag("demote_task_1").assertDoesNotExist()
        compose.onNodeWithTag("task_more").assertIsDisplayed()
        clearCompleted.performClick()
        val emptySlot = compose.onNodeWithTag("empty_slot_1")
        compose.waitUntil(15_000) {
            runCatching { emptySlot.performScrollTo().assertIsDisplayed() }.isSuccess
        }
        val dao = AppDatabase.getDatabase(compose.activity).taskDao()
        runBlocking {
            withTimeout(15_000) {
                dao.getCompletedTasks().first { tasks ->
                    tasks.any { it.title == "Buy coffee" && !it.isFocus && it.focusSlot == null }
                }
            }
            org.junit.Assert.assertTrue(dao.getBacklogTasks().first().none { it.title == "Buy coffee" })
        }

    }
}
