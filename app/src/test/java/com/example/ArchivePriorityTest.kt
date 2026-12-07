package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.data.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArchivePriorityTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun clearingCompletedPriorityFreesSlotAndKeepsTaskOutOfInbox() {
        compose.onNodeWithText("3 Things").assertIsDisplayed()
        compose.onNodeWithContentDescription("Set priority 1").performClick()
        compose.onNodeWithTag("new_focus_input").performTextInput("Buy coffee")
        compose.onNodeWithTag("confirm_focus_add").performClick()
        val priority = compose.onNodeWithText("Buy coffee")
        compose.waitUntil(15_000) {
            runCatching { priority.assertIsDisplayed() }.isSuccess
        }
        priority.assertIsDisplayed()
        compose.onNodeWithTag("complete_checkbox_1").performClick()
        val clearCompleted = compose.onNodeWithTag("archive_button")
        compose.waitUntil(15_000) {
            runCatching { clearCompleted.assertIsDisplayed() }.isSuccess
        }
        clearCompleted.performClick()
        val dao = AppDatabase.getDatabase(compose.activity).taskDao()
        runBlocking {
            withTimeout(15_000) {
                dao.getCompletedTasks().first { tasks ->
                    tasks.any { it.title == "Buy coffee" && !it.isFocus && it.focusSlot == null }
                }
            }
            org.junit.Assert.assertTrue(dao.getBacklogTasks().first().none { it.title == "Buy coffee" })
        }
        val emptySlot = compose.onNodeWithTag("empty_slot_1")
        compose.waitUntil(15_000) {
            runCatching { emptySlot.assertIsDisplayed() }.isSuccess
        }
    }
}
