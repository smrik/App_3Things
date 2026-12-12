package com.example

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import com.example.assistant.PendingSteps
import com.example.assistant.PhoneDraft
import com.example.assistant.PhoneState
import com.example.data.Task
import com.example.ui.AssistantDialog
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w320dp-h568dp-port-mdpi")
class AssistantDialogTest {
    @get:Rule val ui = createComposeRule()
    private val host = "https://phone.example.org"
    private val invite = "$host#" + "a".repeat(32)

    @Test fun maskedInviteIsForgottenOnRecreationAndOnlyConnectSubmitsIt() {
        val restoration = StateRestorationTester(ui)
        val submitted = mutableListOf<Triple<String, Boolean, Boolean>>()
        var closed = false
        restoration.setContent {
            MyApplicationTheme {
                AssistantDialog(PhoneState(), { value, steps, notes -> submitted.add(Triple(value, steps, notes)) },
                    {}, {}, { closed = true })
            }
        }
        val field = ui.onNodeWithTag("assistant_invite")
        val connect = ui.onNodeWithText("Connect")
        connect.assertIsNotEnabled()
        field.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        field.performTextReplacement(host)
        connect.assertIsNotEnabled()
        field.performTextReplacement(invite)
        field.performImeAction()
        ui.onNodeWithTag("assistant_origin").performScrollTo().assertTextEquals(host)
        connect.assertIsEnabled()
        ui.onNodeWithText("Include notes").performScrollTo().assertIsOff().performClick()
        restoration.emulateSavedInstanceStateRestore()
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        ui.onNodeWithTag("assistant_origin").assertDoesNotExist()
        connect.assertIsNotEnabled()
        field.performTextReplacement(invite)
        ui.runOnIdle { assertTrue(submitted.isEmpty()) }
        connect.performClick()
        ui.runOnIdle { assertEquals(listOf(Triple(invite, false, false)), submitted) }
        connect.assertIsNotEnabled()
        ui.onNodeWithText("Close").performClick()
        ui.runOnIdle { assertTrue(closed) }
    }

    @Test fun ownerPilotShowsBothDetailsAndWaitsForExplicitConnection() {
        val submitted = mutableListOf<Pair<Boolean, Boolean>>()
        ui.setContent {
            MyApplicationTheme {
                AssistantDialog(PhoneState(), { _, steps, notes -> submitted.add(steps to notes) },
                    {}, {}, {}, includeDetails = true)
            }
        }
        ui.onNodeWithText("Include saved steps").assertIsOn()
        ui.onNodeWithText("Include notes").assertIsOn()
        ui.onNodeWithTag("assistant_invite").performTextReplacement(invite)
        ui.onNodeWithText("Notes include links", substring = true).performScrollTo().assertIsDisplayed()
        ui.runOnIdle { assertTrue(submitted.isEmpty()) }
        ui.onNodeWithText("Connect").performClick()
        ui.runOnIdle { assertEquals(listOf(true to true), submitted) }
    }

    @Test fun sharingChoicesAreIndependentAndApplyOnlyToTheCurrentInvitation() {
        val submitted = mutableListOf<Pair<Boolean, Boolean>>()
        ui.setContent {
            MyApplicationTheme {
                AssistantDialog(PhoneState(), { _, steps, notes -> submitted.add(steps to notes) }, {}, {}, {})
            }
        }
        val field = ui.onNodeWithTag("assistant_invite")
        val steps = ui.onNodeWithText("Include saved steps")
        val notes = ui.onNodeWithText("Include notes")
        val connect = ui.onNodeWithText("Connect")
        ui.onNodeWithText("including Inbox and History", substring = true).assertExists()
        ui.onNodeWithText("only draft steps for open tasks", substring = true).assertExists()
        field.performTextReplacement(invite)
        steps.performScrollTo().assertIsOff().performClick()
        notes.performScrollTo().assertIsOff().performClick()
        steps.assertIsOn()
        notes.assertIsOn()
        field.performScrollTo().performTextReplacement("https://other.example.org#" + "b".repeat(32))
        notes.assertIsOff()
        steps.performScrollTo().assertIsOff().performClick()
        ui.runOnIdle { assertTrue(submitted.isEmpty()) }
        connect.assertIsDisplayed().performClick()
        field.performScrollTo().performTextReplacement(invite)
        steps.assertIsOff()
        notes.performScrollTo().assertIsOff().performClick()
        connect.performClick()
        ui.runOnIdle { assertEquals(listOf(true to false, false to true), submitted) }
    }

    @Test fun refreshDisconnectAndPendingRetryAreExplicitAndMutuallyExclusive() {
        val draft = PhoneDraft("a".repeat(32), "b".repeat(64), listOf("Open the draft"))
        val pending = listOf(PendingSteps(Task(title = "Write report"), draft))
        val state = mutableStateOf(PhoneState(origin = host, sharedCount = 2, pending = pending, shareNotes = true))
        var refreshes = 0
        var disconnects = 0
        ui.setContent {
            MyApplicationTheme(darkTheme = true) {
                AssistantDialog(state.value, { _, _, _ -> fail("Already connected") }, { refreshes++ }, { disconnects++ }, {})
            }
        }
        ui.onNodeWithTag("assistant_invite").assertDoesNotExist()
        ui.onNodeWithText(host).assertIsDisplayed()
        ui.onNodeWithText("2 shared tasks · 1 draft").assertIsDisplayed()
        ui.onNodeWithText("Sharing notes. Saved steps stay private.").assertIsDisplayed()
        ui.onNodeWithText("Include notes").assertDoesNotExist()
        ui.onNodeWithText("Disconnect to change sharing.").assertExists()
        ui.runOnIdle { state.value = state.value.copy(shareNotes = false, shareSteps = true) }
        ui.onNodeWithText("Sharing saved steps. Notes stay private.").assertExists()
        ui.runOnIdle { state.value = state.value.copy(shareNotes = true) }
        ui.onNodeWithText("Sharing saved steps and notes.").assertExists()
        ui.runOnIdle { assertEquals(0, refreshes) }
        ui.onNodeWithText("Refresh").performClick()
        ui.runOnIdle {
            assertEquals(1, refreshes)
            state.value = PhoneState(origin = host, busy = true)
        }
        ui.onNodeWithText("Refresh").assertIsNotEnabled()
        ui.onNodeWithText("Disconnect").assertIsNotEnabled()
        ui.runOnIdle { state.value = PhoneState(origin = host) }
        ui.onNodeWithText("Saved steps and notes stay private.").assertExists()
        ui.onNodeWithText("Disconnect").performScrollTo().performClick()
        ui.runOnIdle {
            assertEquals(1, disconnects)
            state.value = PhoneState(origin = host, disconnectPending = true, error = "Offline")
        }
        ui.onNodeWithTag("assistant_invite").assertDoesNotExist()
        ui.onNodeWithText("Refresh").assertDoesNotExist()
        ui.onNodeWithText("Connect").assertDoesNotExist()
        ui.onNodeWithText("Sharing has stopped", substring = true).assertExists()
        ui.onNodeWithText("Offline").assertExists()
        ui.onNodeWithText("Retry disconnect").performClick()
        ui.runOnIdle { assertEquals(2, disconnects) }
    }
}
