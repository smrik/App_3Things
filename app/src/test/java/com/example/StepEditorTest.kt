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

    private fun open(
        mode: StepMode, initial: List<String>, existing: List<String> = emptyList(),
        result: suspend () -> Boolean = { true },
    ) {
        ui.setContent {
            MyApplicationTheme {
                StepEditor("Send the report", initial, mode, { dismissals++ }, existing) {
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

    @Test fun acceptingJustOneStepLeavesHiddenSuggestionsOutOfTheTask() {
        open(StepMode.Start, listOf("Read the brief", "Write the report", "Send it"))
        ui.onNodeWithText("Suggested first step").assertIsDisplayed()
        ui.onNodeWithTag("step_input_2").assertDoesNotExist()
        ui.onNodeWithTag("step_show_more").assertExists()
        ui.onNodeWithTag("step_add").assertDoesNotExist()
        ui.onNodeWithTag("step_save").performClick()
        ui.runOnIdle { assertEquals(listOf(listOf("Read the brief")), saved) }
    }

    @Test fun reviewThreeSuggestionsEditRemoveAndAddOnASmallPhone() {
        open(StepMode.Start, listOf("Read the brief", "Write the report", "Send it"))
        ui.onNodeWithTag("step_input_1").performTextReplacement("Open the brief")
        ui.onNodeWithTag("step_show_more").performScrollTo().performClick()
        ui.onNodeWithText("Review steps").assertExists()
        ui.onNodeWithTag("step_show_more").assertDoesNotExist()
        ui.onNodeWithTag("step_input_1").assertTextContains("Open the brief")
        ui.onNodeWithTag("step_input_2").performScrollTo().performTextReplacement("Check figures")
        ui.onNodeWithTag("step_remove_3").performScrollTo().performClick()
        ui.onNodeWithTag("step_add").performScrollTo().performClick()
        ui.onNodeWithTag("step_save").assertIsNotEnabled()
        ui.onNodeWithTag("step_input_3").performScrollTo().performTextReplacement("Email Sam")
        ui.runOnIdle { assertTrue(saved.isEmpty()) }
        ui.onNodeWithTag("step_save").assertIsDisplayed().performClick()
        ui.runOnIdle {
            assertEquals(listOf(listOf("Open the brief", "Check figures", "Email Sam")), saved)
            assertEquals(1, dismissals)
        }
    }

    @Test fun expandingAfterEditsSkipsDuplicatesAndRestoresTheDraftWithSavedStepsIntact() {
        val restoration = StateRestorationTester(ui)
        val existing = listOf("✓ Read brief", "Open report")
        val choices = listOf("Read  brief.", "OPEN REPORT", "Add figures", "Check figures", "Send it", "Send it.")
        restoration.setContent {
            MyApplicationTheme {
                StepEditor("Send the report", choices, StepMode.Start, { dismissals++ }, existing) {
                    saved.add(it)
                    true
                }
            }
        }
        ui.onNodeWithTag("step_input_1").assertTextContains("Add figures").performTextReplacement("Check figures")
        ui.onNodeWithTag("step_input_2").assertDoesNotExist()
        ui.onNodeWithTag("step_show_more").performScrollTo().performClick()
        ui.onNodeWithTag("step_input_2").assertTextContains("Send it")
        ui.onNodeWithTag("step_input_3").assertDoesNotExist()
        restoration.emulateSavedInstanceStateRestore()
        ui.onNodeWithText("Review steps").assertExists()
        ui.onNodeWithTag("step_show_more").assertDoesNotExist()
        ui.runOnIdle { assertTrue(saved.isEmpty()) }
        ui.onNodeWithTag("step_save").performClick()
        ui.runOnIdle { assertEquals(listOf(existing + listOf("Check figures", "Send it")), saved) }
    }

    @Test fun noFreshSuggestionOffersManualEntryWithoutDuplicatingOrClearingSavedWork() {
        val existing = listOf("✓ Read brief", "Open report")
        open(StepMode.Start, listOf("Read brief.", "Open report", " "), existing)
        ui.onNodeWithText("No new suggestions. You can write your own step.").assertExists()
        ui.onNodeWithTag("step_show_more").assertDoesNotExist()
        ui.onNodeWithTag("step_save").assertIsNotEnabled()
        ui.onNodeWithTag("step_input_1").performTextReplacement("Read brief")
        ui.onNodeWithTag("step_save").assertIsNotEnabled()
        ui.onNodeWithTag("step_input_1").performTextReplacement("Write summary")
        ui.onNodeWithTag("step_save").performClick()
        ui.runOnIdle { assertEquals(listOf(existing + "Write summary"), saved) }
    }

    @Test fun existingStepsCountTowardsTheLimitWhenMoreSuggestionsAreRevealed() {
        val existing = listOf("x".repeat(MAX_DRAFT_CHARS - 6))
        open(StepMode.Start, listOf("Open", "Write"), existing)
        ui.onNodeWithTag("step_save").assertIsEnabled()
        ui.onNodeWithTag("step_show_more").performScrollTo().performClick()
        ui.onNodeWithTag("step_save").assertIsNotEnabled()
        ui.onNodeWithTag("step_save_error").assertIsDisplayed()
        ui.onNodeWithTag("step_input_2").performScrollTo().performTextReplacement("Edit")
        ui.onNodeWithTag("step_save").assertIsNotEnabled()
        ui.onNodeWithTag("step_input_2").performTextReplacement("Go")
        ui.onNodeWithTag("step_save").assertIsEnabled().performClick()
        ui.runOnIdle { assertEquals(listOf(existing + listOf("Open", "Go")), saved) }
    }

    @Test fun anOversizedFirstSuggestionCannotBeSavedOrExtended() {
        val existing = listOf("x".repeat(MAX_DRAFT_CHARS - 4))
        open(StepMode.Start, listOf("Write"), existing)
        ui.onNodeWithTag("step_save").assertIsNotEnabled()
        ui.onNodeWithTag("step_input_1").performTextReplacement("Longer")
        ui.onNodeWithTag("step_input_1").assertTextContains("Write")
        ui.onNodeWithTag("step_input_1").performTextReplacement("Edit")
        ui.onNodeWithTag("step_save").assertIsEnabled().performClick()
        ui.runOnIdle { assertEquals(listOf(existing + "Edit"), saved) }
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
