package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.Task
import com.example.ui.Priorities
import com.example.ui.TaskDetails
import com.example.ui.theme.MyApplicationTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w320dp-h568dp-port-mdpi")
class AccessiblePlannerTest {
    @get:Rule val ui = createComposeRule()

    @Test fun enlargedTextKeepsLongTasksAndTheirSubtasksReachable() {
        val title = "Check that the transfer is complete before sending the receipt to the school"
        val task = Task(title = title, isFocus = true, focusSlot = 2,
            subtasks = """["✓ Find the receipt", "Check the amount", "Send the receipt"]""")
        ui.setContent {
            var showDetails by remember { mutableStateOf(false) }
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                MyApplicationTheme {
                    Column(Modifier.fillMaxWidth()) {
                        Priorities(listOf(task), {}, { showDetails = true }, {}, {})
                    }
                    if (showDetails) {
                        TaskDetails(
                            task, generating = false, onDismiss = { showDetails = false },
                            onBreakDown = {}, onSubtask = {}, onUp = {}, onDown = {}, onTomorrow = {},
                            onInbox = {}, onClearCompleted = {}, onDeadline = {},
                        )
                    }
                }
            }
        }
        ui.onNodeWithTag("priority_card").assertHeightIsEqualTo(168.dp)
        ui.onNodeWithText("0 / 1 DONE").assertIsDisplayed()
        ui.onNodeWithContentDescription("Complete $title").assertIsDisplayed()
        ui.onNodeWithTag("focus_slot_2").performClick()
        ui.onNodeWithText("Find the receipt").performScrollTo().assertIsOn()
        ui.onNodeWithText("Send the receipt").performScrollTo().assertIsOff()
        ui.onNodeWithTag("demote_task_2").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Done").performClick()
        ui.onNodeWithTag("empty_slot_3").assertIsDisplayed()
    }
}
