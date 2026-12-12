package com.example

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.data.Task
import com.example.ui.HistoryScreen
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w320dp-h568dp-port-mdpi")
class HistoryScreenTest {
    @get:Rule val ui = createComposeRule()

    @Test fun filterArchivedTitlesClearSearchAndReturnToInbox() {
        val today = "2025-01-06"
        val archived = Task(id = 1, title = "Call Lee", isCompleted = true, completedDay = today, dateCompleted = 1L)
        val tasks = listOf(archived, archived.copy(id = 2, title = "Buy bread", dateCompleted = 2L))
        var returned = false
        ui.setContent { MyApplicationTheme(darkTheme = true) {
            HistoryScreen(tasks, today, onBack = { returned = true })
        } }
        ui.onNodeWithText("2 priorities done").assertIsDisplayed()
        ui.onNodeWithText("1 active day").assertIsDisplayed()
        ui.onNodeWithTag("history_search").performTextInput("lee")
        ui.onNodeWithText("Call Lee").assertIsDisplayed()
        ui.onNodeWithText("Buy bread").assertDoesNotExist()
        ui.onNodeWithTag("history_search").performTextReplacement("unknown")
        ui.onNodeWithText("No matching tasks.").assertIsDisplayed()
        ui.onNodeWithContentDescription("Clear search").performClick()
        ui.onNodeWithText("Buy bread").assertIsDisplayed()
        ui.onNodeWithText("INBOX").performClick()
        ui.runOnIdle { assertTrue(returned) }
    }

    @Test fun emptyHistoryExplainsHowToGetStarted() {
        ui.setContent { MyApplicationTheme {
            HistoryScreen(emptyList(), "2025-01-06", onBack = {})
        } }
        ui.onNodeWithText("0 active days").assertIsDisplayed()
        ui.onNodeWithText("Complete a priority to see it here.").assertIsDisplayed()
    }
}
