package com.example

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.ui.StepEditor
import com.example.ui.StepMode
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w320dp-h568dp-port-mdpi")
class StepEditorTest {
    @get:Rule val ui = createComposeRule()
    private val saved = mutableListOf<List<String>>()
    private var dismissals = 0

    private fun open(mode: StepMode, initial: List<String>, result: suspend () -> Boolean = { true }) {
        ui.setContent {
            MyApplicationTheme {
                StepEditor("Send the report", initial, mode, { dismissals++ }) {
                    saved.add(it)
                    result()
                }
            }
        }
    }

    @Test fun firstStepIsOnlyADraftUntilApproved() {
        open(StepMode.Start, listOf("Open the report"))
        ui.onNodeWithTag("step_input_1").performTextReplacement("Open the draft")
        ui.onNodeWithTag("step_input_1").performImeAction()
        ui.onNodeWithTag("step_input_2").assertDoesNotExist()
        ui.onNodeWithTag("step_cancel").performClick()
        ui.runOnIdle {
            assertTrue(saved.isEmpty())
            assertEquals(1, dismissals)
        }
    }

    @Test fun reviewThreeSuggestionsEditRemoveAndAddOnASmallPhone() {
        open(StepMode.Breakdown, listOf("Read the brief", "Write the report", "Send it"))
        ui.onNodeWithTag("step_input_2").performScrollTo().performTextReplacement("Check figures")
        ui.onNodeWithTag("step_remove_3").performScrollTo().performClick()
        ui.onNodeWithTag("step_add").performScrollTo().performClick()
        ui.onNodeWithTag("step_save").assertIsNotEnabled()
        ui.onNodeWithTag("step_input_3").performScrollTo().performTextReplacement("Email Sam")
        ui.runOnIdle { assertTrue(saved.isEmpty()) }
        ui.onNodeWithTag("step_save").assertIsDisplayed().performClick()
        ui.runOnIdle {
            assertEquals(listOf(listOf("Read the brief", "Check figures", "Email Sam")), saved)
            assertEquals(1, dismissals)
        }
    }

    @Test fun invalidSuggestionsCannotClearExistingWork() {
        open(StepMode.Start, emptyList())
        ui.onNodeWithTag("step_save").assertIsNotEnabled()
        ui.onNodeWithTag("step_input_1").performTextReplacement("   ")
        ui.onNodeWithTag("step_save").assertIsNotEnabled()
        ui.onNodeWithTag("step_remove_1").performClick()
        ui.onNodeWithTag("step_save").assertIsNotEnabled()
        ui.runOnIdle { assertTrue(saved.isEmpty()) }
    }

    @Test fun manualEditsKeepCompletionFlagsAndSurviveRestoration() {
        val restoration = StateRestorationTester(ui)
        restoration.setContent {
            MyApplicationTheme(darkTheme = true) {
                StepEditor("Send the report", listOf("✓ Read", "Read", "✓ Print"), StepMode.Manual,
                    onDismiss = { dismissals++ }, onSave = {
                        saved.add(it)
                        true
                    })
            }
        }
        ui.onNodeWithTag("step_input_1").performTextReplacement("Read brief")
        ui.onNodeWithTag("step_remove_3").performScrollTo().performClick()
        restoration.emulateSavedInstanceStateRestore()
        ui.onNodeWithTag("step_input_3").assertDoesNotExist()
        ui.onNodeWithTag("step_save").performClick()
        ui.runOnIdle { assertEquals(listOf(listOf("✓ Read brief", "Read")), saved) }
    }

    @Test fun manualClearRequiresRemovingEveryRowAndExplicitConfirmation() {
        open(StepMode.Manual, listOf("✓ Read"))
        ui.onNodeWithTag("step_input_1").performTextClearance()
        ui.onNodeWithTag("step_save").assertIsNotEnabled()
        ui.onNodeWithTag("step_remove_1").performClick()
        ui.runOnIdle { assertTrue(saved.isEmpty()) }
        ui.onNodeWithText("Clear steps").performClick()
        ui.runOnIdle { assertEquals(listOf(emptyList<String>()), saved) }
    }

    @Test fun pendingSaveLocksTheDraftAndFailureKeepsItForRetry() {
        val response = CompletableDeferred<Boolean>()
        open(StepMode.Manual, emptyList()) { if (saved.size == 1) response.await() else true }
        ui.onNodeWithTag("step_input_1").performTextReplacement("Send draft")
        ui.onNodeWithTag("step_save").performClick()
        ui.onNodeWithTag("step_save").assertIsNotEnabled()
        ui.onNodeWithTag("step_cancel").assertIsNotEnabled()
        ui.onNodeWithTag("step_input_1").assertIsNotEnabled()
        response.complete(false)
        ui.waitUntil(5_000) { ui.onAllNodesWithTag("step_save_error").fetchSemanticsNodes().isNotEmpty() }
        ui.runOnIdle { assertEquals(0, dismissals) }
        ui.onNodeWithTag("step_save").performClick()
        ui.runOnIdle {
            assertEquals(listOf(listOf("Send draft"), listOf("Send draft")), saved)
            assertEquals(1, dismissals)
        }
    }
}
