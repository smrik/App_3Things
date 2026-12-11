package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import com.example.data.AppDatabase
import com.example.data.Task
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-rUS-w393dp-h852dp-port-xhdpi")
class TodayRenderTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun bothThemes() = render("today")
    @Test @Config(qualifiers = "en-rUS-w320dp-h568dp-port-mdpi")
    fun narrowPhone() = render("today-narrow")

    @Test fun activeInkAndFillChangeTogether() {
        val db = AppDatabase.getDatabase(ui.activity)
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
            db.taskDao().insertTask(Task(title = "Check contrast", isFocus = true, focusSlot = 1, targetDate = date))
        }
        ui.waitUntil(5000) { ui.onAllNodesWithText("Check contrast").fetchSemanticsNodes().isNotEmpty() }
        val day = ui.onNodeWithContentDescription(date)
        val otherKey = ui.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .fetchSemanticsNodes().first { it.config[SemanticsProperties.ContentDescription].single() != date }
            .config[SemanticsProperties.ContentDescription].single()
        val other = ui.onNodeWithContentDescription(otherKey)
        val checkbox = ui.onNodeWithTag("complete_checkbox_1")
        ui.mainClock.autoAdvance = false
        try {
            other.performClick()
            ui.mainClock.advanceTimeBy(32)
            other.assertIsSelected()
            ui.onNodeWithText("Check contrast").assertDoesNotExist()
            ui.onAllNodesWithText("Choose from inbox").assertCountEquals(3)
            inspectInk(other, "#09090B", "#FFFFFF", "day")
            day.performClick()
            ui.waitUntil(5000) {
                ui.mainClock.advanceTimeByFrame()
                ui.onAllNodesWithTag("complete_checkbox_1").fetchSemanticsNodes().isNotEmpty()
            }
            checkbox.performClick()
            ui.waitUntil(5000) {
                ui.mainClock.advanceTimeByFrame()
                checkbox.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] == ToggleableState.On
            }
            inspectInk(checkbox, "#09090B", "#FFFFFF", "checkbox")
            ui.onNodeWithContentDescription("Switch to dark mode").performClick()
            ui.mainClock.advanceTimeBy(32)
            inspectInk(day, "#F4F5F7", "#1C1F26", "theme")
            inspectInk(checkbox, "#F4F5F7", "#1C1F26", "theme-checkbox")
            assertFalse(ui.activity.window.isNavigationBarContrastEnforced)
        } finally {
            ui.mainClock.autoAdvance = true
        }
    }

    private fun inspectInk(node: SemanticsNodeInteraction, fill: String, ink: String, frame: String) {
        val bounds = node.fetchSemanticsNode().boundsInRoot
        ui.runOnIdle {
            val bitmap = boardBitmap()
            val w = bounds.width.toInt()
            val h = bounds.height.toInt()
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, bounds.left.toInt(), bounds.top.toInt(), w, h)
            val expectedFill = Color.parseColor(fill)
            val expectedInk = Color.parseColor(ink)
            assertTrue("$frame fill", pixels.count { it == expectedFill } > pixels.size / 2)
            assertTrue("$frame lettering or checkmark", pixels.count { it == expectedInk } >= 3)
        }
    }

    private fun render(name: String) {
        val db = AppDatabase.getDatabase(ui.activity)
        val dao = db.taskDao()
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
            dao.insertTask(Task(title = "Finish the design review", isFocus = true, focusSlot = 1, targetDate = date))
            dao.insertTask(Task(title = "Send the project brief", isFocus = true, focusSlot = 2,
                targetDate = date, isCompleted = true))
            listOf("Return library books", "Book the train tickets", "Plan next week").forEach {
                dao.insertTask(Task(title = it))
            }
        }
        ui.waitUntil(10000) { ui.onAllNodesWithText("1 / 3 DONE").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Choose from inbox").assertIsDisplayed()
        for (theme in listOf("light", "oled")) {
            if (theme == "oled") ui.onNodeWithContentDescription("Switch to dark mode").performClick()
            ui.mainClock.advanceTimeBy(400)
            ui.waitForIdle()
            ui.onNodeWithText("Finish the design review").assertIsDisplayed()
            ui.onNodeWithText("INBOX · 3").assertIsDisplayed()
            ui.onNodeWithTag("priority_card").assertHeightIsEqualTo(168.dp)
            ui.onNodeWithTag("complete_checkbox_2").assertWidthIsEqualTo(18.dp).assertHeightIsEqualTo(18.dp)
            ui.runOnIdle {
                val bitmap = boardBitmap()
                val out = File("build/outputs/previews/$name-$theme.png")
                out.parentFile?.mkdirs()
                out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    private fun boardBitmap(): Bitmap {
        val root = ui.activity.window.decorView
        return Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also {
            root.draw(Canvas(it))
        }
    }
}
