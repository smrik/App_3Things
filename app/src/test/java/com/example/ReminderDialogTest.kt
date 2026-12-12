package com.example

import android.Manifest
import android.app.Application
import android.app.TimePickerDialog
import android.content.DialogInterface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w320dp-h568dp-port-mdpi")
class ReminderDialogTest {
    @get:Rule val ui = createEmptyComposeRule()

    @Test fun chooseTimeFromInboxThenOptOut() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            ui.onNodeWithText("INBOX · ", substring = true).performClick()
            ui.onNodeWithText("Menu").performClick()
            ui.onNodeWithText("Reminders").performClick()
            ui.onNodeWithTag("reminder_time").performClick()
            ui.waitForIdle()
            activity.onActivity {
                val picker = ShadowDialog.getLatestDialog() as TimePickerDialog
                picker.updateTime(14, 35)
                picker.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            }
            ui.onNodeWithText("Turn on").performClick()
            waitForDismissal()
            assertEquals(14 * 60 + 35, Reminders.time(app))
            ui.onNodeWithText("Menu").performClick()
            ui.onNodeWithText("Reminders").performClick()
            ui.onNodeWithText("Turn off").assertIsDisplayed().performClick()
            waitForDismissal()
            assertNull(Reminders.time(app))
        }
    }

    private fun waitForDismissal() {
        ui.waitUntil(5000) { ui.onAllNodesWithText("Daily reminder").fetchSemanticsNodes().isEmpty() }
    }
}
