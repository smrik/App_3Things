package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inspector.WindowInspector
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.data.AppDatabase
import com.example.data.Task
import com.example.data.localDay
import com.example.ui.StepEditor
import com.example.ui.StepMode
import com.example.ui.theme.MyApplicationTheme
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-rUS-w320dp-h568dp-port-mdpi")
class CoachRenderTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun inboxAndCoachDialogsInBothThemes() {
        val db = AppDatabase.getDatabase(ui.activity)
        val day = localDay()
        val now = System.currentTimeMillis()
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
            val dao = db.taskDao()
            dao.insertTask(Task(title = "Draft the project brief", notes = "Use the notes from Monday.",
                isFocus = true, focusSlot = 1, targetDate = day))
            dao.insertTask(Task(title = "Return library books", deadline = day, dateCreated = now))
            dao.insertTask(Task(title = "Book the train tickets", dateCreated = now - 60_000))
            dao.insertTask(Task(title = "Plan next week", dateCreated = now - 120_000))
        }
        ui.waitUntil(10_000) {
            ui.onAllNodesWithText("INBOX · 3").fetchSemanticsNodes().isNotEmpty() &&
                ui.onAllNodesWithTag("focus_slot_1").fetchSemanticsNodes().isNotEmpty()
        }
        for (theme in listOf("light", "oled")) {
            if (theme == "oled") ui.onNodeWithContentDescription("Switch to dark mode").performClick()
            ui.onNodeWithText("INBOX · 3").performClick()
            ui.onNodeWithText("DUE TODAY").assertIsDisplayed()
            save("inbox-$theme", dialog = false)

            ui.onNodeWithText("Menu").performClick()
            ui.onNodeWithText("History").assertIsDisplayed()
            save("menu-$theme", dialog = true)
            ui.onNodeWithText("ChatGPT").performClick()
            ui.onNodeWithTag("assistant_invite").assertIsDisplayed()
            ui.onNodeWithTag("assistant_origin").assertDoesNotExist()
            ui.onNodeWithText("Connect").assertIsNotEnabled()
            // Mirror the owner's selected sharing options in the debug renderer.
            ui.onNodeWithText("Include saved steps").assertIsOff().performClick()
            ui.onNodeWithText("Include notes").assertIsOff().performClick()
            ui.onNodeWithText("Notes include links", substring = true).assertIsDisplayed()
            save("chatgpt-$theme", dialog = true)
            ui.onNodeWithText("Close").performClick()

            ui.onNodeWithText("Menu").performClick()
            ui.onNodeWithText("On-device models").performClick()
            ui.waitUntil(10_000) {
                ui.onAllNodesWithText("IN USE · POTION 2M").fetchSemanticsNodes().isNotEmpty()
            }
            ui.onNodeWithText("Download").assertIsEnabled()
            save("models-$theme", dialog = true)
            ui.onNodeWithText("Close").performClick()

            ui.onNodeWithTag("plan_open").performClick()
            ui.onNodeWithTag("plan_confirm").assertIsEnabled()
            ui.onNodeWithText("Due today").assertIsDisplayed()
            save("choose-$theme", dialog = true)
            ui.onNodeWithText("Cancel").performClick()
            ui.onNodeWithText("PRIORITIES").performClick()

            ui.onNodeWithTag("focus_slot_1").performClick()
            ui.onNodeWithText("Help me start").assertIsDisplayed()
            save("details-$theme", dialog = true)
            ui.onNodeWithText("Help me start").performClick()
            ui.waitUntil(15_000) {
                ui.onAllNodesWithTag("step_input_1").fetchSemanticsNodes().isNotEmpty()
            }
            ui.onNodeWithText("Suggested first step").assertIsDisplayed()
            ui.onNodeWithTag("step_input_2").assertDoesNotExist()
            save("first-$theme", dialog = true)
            ui.onNodeWithText("Show more steps").performScrollTo().performClick()
            ui.onNodeWithText("Review steps").assertIsDisplayed()
            save("steps-$theme", dialog = true)
            ui.onNodeWithTag("step_cancel").performClick()

            ui.onNodeWithTag("task_more").performClick()
            ui.onNodeWithText("Add steps").assertIsDisplayed()
            save("options-$theme", dialog = true)
            ui.onNodeWithText("Back").performClick()
            ui.onNodeWithText("Help me start").assertIsDisplayed()
            ui.onNodeWithText("Close").performClick()
        }
    }

    @Test fun assistantDraftApprovalInBothThemes() {
        val task = Task(title = "Finally deal with those emails", isFocus = true,
            focusSlot = 1, targetDate = localDay())
        val steps = listOf(
            "Open the newest unread email.",
            "Read just the first paragraph.",
            "Draft a one-line reply if needed.",
        )
        val db = AppDatabase.getDatabase(ui.activity)
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
            db.taskDao().insertTask(task)
        }
        ui.waitUntil(10_000) {
            ui.onAllNodesWithText(task.title).fetchSemanticsNodes().isNotEmpty()
        }
        for (theme in listOf("light", "oled")) {
            val dark = theme == "oled"
            if (dark) ui.onNodeWithContentDescription("Switch to dark mode").performClick()
            // Present the production editor over the real board with an entirely local sample.
            val preview = ui.runOnIdle {
                ComposeView(ui.activity).apply {
                    setContent {
                        MyApplicationTheme(darkTheme = dark) {
                            StepEditor(task.title, steps, StepMode.Assistant, onDismiss = {},
                                onReject = {}, onSave = { true })
                        }
                    }
                    val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
                    ui.activity.addContentView(this, ViewGroup.LayoutParams(wrap, wrap))
                }
            }
            try {
                ui.onNodeWithText("Assistant draft").assertIsDisplayed()
                ui.onNodeWithTag("step_input_3").assertIsDisplayed()
                ui.onNodeWithText("Discard draft").assertIsDisplayed()
                ui.onNodeWithText("Save steps").assertIsEnabled()
                save("approval-$theme", dialog = true)
            } finally {
                ui.runOnIdle { (preview.parent as ViewGroup).removeView(preview) }
            }
        }
    }

    private fun save(name: String, dialog: Boolean) {
        ui.mainClock.advanceTimeBy(400)
        ui.runOnIdle {
            val board = ui.activity.window.decorView
            val bitmap = Bitmap.createBitmap(board.width, board.height, Bitmap.Config.ARGB_8888)
            assertEquals(320, bitmap.width)
            assertEquals(568, bitmap.height)
            val canvas = Canvas(bitmap)
            board.draw(canvas)
            if (dialog) {
                // Compose dialogs own a separate native window. Place it over the dimmed activity.
                val modal = WindowInspector.getGlobalWindowViews().last {
                    it !== board && it.isShown && it.width > 0 && it.height > 0
                }
                val attributes = modal.layoutParams as WindowManager.LayoutParams
                if (attributes.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0) {
                    canvas.drawColor(Color.argb((attributes.dimAmount * 255).roundToInt(), 0, 0, 0))
                }
                val boardPosition = IntArray(2)
                val modalPosition = IntArray(2)
                board.getLocationOnScreen(boardPosition)
                modal.getLocationOnScreen(modalPosition)
                // Robolectric can report the activity origin for both windows.
                // Recover a missing offset from the same gravity Android uses for the dialog.
                val viewport = Rect(0, 0, board.width, board.height)
                val frame = Rect()
                val gravity = if (attributes.gravity == Gravity.NO_GRAVITY) Gravity.CENTER else attributes.gravity
                Gravity.apply(gravity, modal.width, modal.height, viewport, attributes.x, attributes.y,
                    frame, board.layoutDirection)
                val reportedLeft = modalPosition[0] - boardPosition[0]
                val reportedTop = modalPosition[1] - boardPosition[1]
                val left = if (reportedLeft == 0) frame.left else reportedLeft
                val top = if (reportedTop == 0) frame.top else reportedTop
                canvas.translate(left.toFloat(), top.toFloat())
                modal.draw(canvas)
            }
            val file = File("build/outputs/previews/coach-$name.png")
            file.parentFile?.mkdirs()
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        }
    }
}
