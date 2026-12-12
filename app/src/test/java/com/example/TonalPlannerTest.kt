package com.example

import android.content.Intent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import com.example.ui.TaskViewModel
import com.example.data.AppDatabase
import com.example.data.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h852dp-port-night")
class TonalPlannerTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Before
    fun startWithEmptyPlanner() {
        val db = AppDatabase.getDatabase(ui.activity)
        runBlocking(Dispatchers.IO) { db.clearAllTables() }
        ui.waitUntil(5000) { ui.onAllNodesWithText("Choose from inbox").fetchSemanticsNodes().size == 3 }
    }

    @Test
    fun lightIsDefaultAndOledChoiceSurvivesRecreation() {
        assertFalse(ui.activity.window.isNavigationBarContrastEnforced)
        ui.onNodeWithContentDescription("Switch to dark mode")
            .assertWidthIsEqualTo(28.dp).assertHeightIsEqualTo(28.dp).performClick()
        ui.onNodeWithContentDescription("Switch to light mode").assertIsDisplayed()
        assertFalse(ui.activity.window.isNavigationBarContrastEnforced)
        ui.activityRule.scenario.recreate()
        ui.onNodeWithContentDescription("Switch to light mode").performClick()
        ui.onNodeWithContentDescription("Switch to dark mode").assertIsDisplayed()
    }

    @Test
    fun todayHasOneThreeRowCardBetweenTheRails() {
        ui.onNodeWithText("Today").assertIsDisplayed()
        ui.onNodeWithText("3 Things").assertDoesNotExist()
        ui.onNodeWithText("INBOX QUEUE").assertDoesNotExist()
        ui.onNodeWithText("PRIORITIES").assertIsDisplayed()
        ui.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).assertCountEquals(7)
        ui.onNodeWithTag("priority_card").assertHeightIsEqualTo(168.dp)
        for (slot in 1..3) ui.onNodeWithTag("empty_slot_$slot").assertHeightIsEqualTo(56.dp)
        val inbox = ui.onNodeWithContentDescription("INBOX · 0").getUnclippedBoundsInRoot()
        val add = ui.onNodeWithContentDescription("Quick capture")
            .assertWidthIsEqualTo(40.dp).assertHeightIsEqualTo(40.dp).getUnclippedBoundsInRoot()
        val rail = ui.onNodeWithTag("bottom_rail").getUnclippedBoundsInRoot()
        assertEquals(16.dp, inbox.left - rail.left)
        assertEquals(16.dp, rail.right - add.right)
        assertEquals(40.dp, inbox.bottom - inbox.top)
        assertTrue(inbox.right < add.left)
    }

    @Test
    fun choosingFromInboxFillsTheSelectedSlotAndRetainsTaskDetails() {
        ui.onNodeWithContentDescription("Quick capture").performClick()
        ui.onNodeWithTag("backlog_input_field").performTextInput("Send brief")
        ui.onNodeWithText("Notes (optional)").performTextInput("Include timeline")
        ui.onNodeWithTag("backlog_add_button").performClick()
        waitForText("INBOX · 1")
        ui.onNodeWithText("Send brief").assertDoesNotExist()

        ui.onNodeWithTag("empty_slot_3").performClick()
        ui.onNodeWithText("Send brief").performClick()
        waitForText("INBOX · 0")
        ui.onNodeWithTag("empty_slot_1").assertExists()
        ui.onNodeWithTag("empty_slot_2").assertExists()
        ui.onNodeWithTag("focus_slot_3").assertHeightIsEqualTo(56.dp)
        val checkbox = ui.onNodeWithTag("complete_checkbox_3")
        checkbox.assertHeightIsEqualTo(18.dp).assertWidthIsEqualTo(18.dp).performClick()
        waitForText("1 / 1 DONE")
        checkbox.assertIsOn()
        ui.onNodeWithTag("archive_button").assertDoesNotExist()
        ui.onNodeWithTag("focus_slot_3").performClick()
        ui.onNodeWithText("Include timeline").assertIsDisplayed()
        ui.onNodeWithTag("archive_button").performClick()
        waitForText("0 PLANNED")
        waitForText("INBOX · 0")
        ui.onNodeWithTag("empty_slot_3").assertExists()
    }

    @Test
    fun progressFollowsTheChosenWorkEvenWithGapsAndClearedCompletions() {
        val dao = AppDatabase.getDatabase(ui.activity).taskDao()
        val date = com.example.data.localDay()
        fun ticks(count: Int) = ui.onAllNodesWithTag("progress_tick").assertCountEquals(count)
        waitForText("0 PLANNED")
        ticks(0)
        runBlocking(Dispatchers.IO) {
            for (slot in listOf(1, 3)) {
                dao.insertTask(Task(title = "Task $slot", isFocus = true, focusSlot = slot, targetDate = date))
            }
        }
        waitForText("0 / 2 DONE")
        ticks(2)
        ui.onNodeWithTag("complete_checkbox_3").performClick()
        waitForText("1 / 2 DONE")
        ui.onNodeWithTag("complete_checkbox_1").performClick()
        waitForText("2 / 2 DONE")
        ui.onNodeWithTag("complete_checkbox_1").performClick()
        waitForText("1 / 2 DONE")
        ui.onNodeWithTag("focus_slot_3").performClick()
        ui.onNodeWithTag("archive_button").performScrollTo().performClick()
        waitForText("0 / 1 DONE")
        ticks(1)
        ui.onNodeWithTag("complete_checkbox_1").performClick()
        waitForText("1 / 1 DONE")
        ui.onNodeWithTag("empty_slot_2").assertExists()
        ui.onNodeWithTag("empty_slot_3").assertExists()
    }

    @Test
    fun undoOnTodayCorrectsCompletionHistoryAndRestoresMovedTasks() {
        val dao = AppDatabase.getDatabase(ui.activity).taskDao()
        val date = com.example.data.localDay()
        val sample = Task(id = 3, title = "Buy cereal", isFocus = true, focusSlot = 2,
            deadline = "2030-01-01", targetDate = date)
        runBlocking(Dispatchers.IO) { dao.insertTask(sample) }
        waitForText("0 / 1 DONE")
        ui.onNodeWithTag("complete_checkbox_2").performClick()
        waitForText("1 / 1 DONE")
        waitForText("Undo")
        ui.onNodeWithText("Undo").performClick()
        waitForText("0 / 1 DONE")
        assertTrue(runBlocking(Dispatchers.IO) { dao.getCompletedTasks().first().isEmpty() })
        ui.onNodeWithTag("focus_slot_2").performClick()
        ui.onNodeWithTag("task_more").performClick()
        ui.onNodeWithTag("demote_task_2").performScrollTo().performClick()
        waitForText("INBOX · 1")
        waitForText("Moved \"Buy cereal\" to Inbox")
        ui.onNodeWithText("Undo").performClick()
        waitForText("0 / 1 DONE")
        assertEquals(sample, runBlocking(Dispatchers.IO) { dao.findTask(sample.id) })
    }

    @Test
    fun selectingAnotherDayScopesTheCardAndProgress() {
        val dao = AppDatabase.getDatabase(ui.activity).taskDao()
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        runBlocking(Dispatchers.IO) {
            dao.insertTask(Task(title = "Completed today", isCompleted = true, isFocus = true, focusSlot = 2, targetDate = today))
        }
        waitForText("1 / 1 DONE")
        val tabs = ui.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        val otherDay = tabs.fetchSemanticsNodes()
            .first { it.config[SemanticsProperties.ContentDescription].single() != today }
            .config[SemanticsProperties.ContentDescription].single()
        ui.onNodeWithContentDescription(otherDay).performClick()
        ui.onNodeWithContentDescription(otherDay).assertIsSelected()
        waitForText("0 PLANNED")
        ui.onNodeWithTag("empty_slot_2").assertExists()
        ui.onNodeWithText("Today").performClick()
        waitForText("1 / 1 DONE")
        ui.onNodeWithContentDescription(today).assertIsSelected()

        ui.onNodeWithTag("weekly_ribbon").performTouchInput { swipeLeft() }
        waitForText("0 PLANNED")
        ui.onAllNodes(hasStateDescription("Today")).assertCountEquals(0)
        ui.onNodeWithText("Today").performClick()
        waitForText("1 / 1 DONE")
        ui.onNode(hasContentDescription(today) and hasStateDescription("Today")).assertIsSelected()
    }

    @Test
    fun todayMarkerTracksLocalDateChangesWhileOpenAndWhenResumed() {
        val originalZone = TimeZone.getDefault()
        val now = Date()
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val originalDate = formatter.format(now)
        val newZone = listOf("GMT-12:00", "GMT+14:00").map(TimeZone::getTimeZone).first {
            formatter.timeZone = it
            formatter.format(now) != originalDate
        }
        val changedDate = formatter.format(now)
        val returnToToday = hasText("Today") and hasClickAction()
        try {
            ui.runOnIdle {
                TimeZone.setDefault(newZone)
                ui.activity.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED))
            }
            ui.waitUntil(5000) { ui.onAllNodes(returnToToday).fetchSemanticsNodes().isNotEmpty() }
            ui.onNode(returnToToday).performClick()
            ui.onNode(hasContentDescription(changedDate) and hasStateDescription("Today")).assertIsSelected()

            ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
            TimeZone.setDefault(originalZone)
            ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            ui.waitUntil(5000) { ui.onAllNodes(returnToToday).fetchSemanticsNodes().isNotEmpty() }
            ui.onNode(returnToToday).performClick()
            ui.onNode(hasContentDescription(originalDate) and hasStateDescription("Today")).assertIsSelected()
        } finally {
            TimeZone.setDefault(originalZone)
        }
    }

    @Test
    fun resumingRecoversEveryMissedDayOnceWithoutFillingToday() {
        val dao = AppDatabase.getDatabase(ui.activity).taskDao()
        val key = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fun day(offset: Int) = key.format(java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DATE, offset)
        }.time)
        fun planned(id: Int, date: String) = Task(
            id = id, title = "Task $id", notes = "Note $id", subtasks = """["✓ First", "Second"]""",
            isFocus = true, focusSlot = 1, targetDate = date,
        )
        val missed = listOf(planned(1, day(-8)), planned(2, day(-1)))
        val unchanged = listOf(
            planned(3, day(-1)).copy(focusSlot = 2, isCompleted = true, dateCompleted = 77L),
            planned(4, day(0)), planned(5, day(1)), Task(id = 6, title = "Already in Inbox"),
        )
        val scenario = ui.activityRule.scenario
        scenario.moveToState(Lifecycle.State.CREATED)
        runBlocking(Dispatchers.IO) { (missed + unchanged).forEach { dao.insertTask(it) } }
        scenario.moveToState(Lifecycle.State.RESUMED)

        waitForText("INBOX · 3")
        ui.onNodeWithText("Task 4").assertIsDisplayed()
        ui.onNodeWithTag("empty_slot_2").assertExists()
        ui.onNodeWithText("INBOX · 3").performClick()
        ui.onNodeWithText("Task 1").assertIsDisplayed()
        ui.onNodeWithText("Task 2").assertIsDisplayed()
        ui.onNodeWithText("Roll over").assertDoesNotExist()
        ui.onNodeWithText("PRIORITIES").performClick()
        val planner = ViewModelProvider(ui.activity)[TaskViewModel::class.java]
        ui.onNodeWithTag("weekly_ribbon").performTouchInput { swipeLeft() }
        ui.onNodeWithText("Task 4").assertDoesNotExist()
        assertEquals("Task 4", planner.todayTasks.value.single().title)
        ui.onNodeWithText("Today").performClick()
        repeat(2) {
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            waitForText("INBOX · 3")
        }
        val expected = missed.map { it.copy(isFocus = false, focusSlot = null, targetDate = null) } + unchanged
        assertEquals(expected.sortedBy { it.id }, runBlocking(Dispatchers.IO) {
            dao.getAllTasks().first().sortedBy { it.id }
        })
    }

    @Test
    fun aLocalDayBroadcastRecoversPastTasksWithoutWaitingForRelaunch() {
        val dao = AppDatabase.getDatabase(ui.activity).taskDao()
        val key = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val previous = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DATE, -3) }
        runBlocking(Dispatchers.IO) {
            dao.insertTask(Task(title = "Earlier", isFocus = true, focusSlot = 2, targetDate = key.format(previous.time)))
        }
        ui.activity.sendBroadcast(Intent(Intent.ACTION_DATE_CHANGED))
        waitForText("INBOX · 1")
        ui.onNodeWithText("INBOX · 1").performClick()
        ui.onNodeWithText("Earlier").assertIsDisplayed()
    }

    @Test
    fun assigningFromInboxPreservesAnOccupiedSlot() {
        val dao = AppDatabase.getDatabase(ui.activity).taskDao()
        val date = "2026-12-11"
        runBlocking(Dispatchers.IO) {
            dao.insertTask(Task(title = "Committed", isFocus = true, focusSlot = 2, targetDate = date))
            dao.insertTask(Task(title = "In inbox"))
            val item = dao.getBacklogTasks().first().single()
            assertFalse(dao.promoteFromInbox(item.id, date, 2))
            assertTrue(dao.promoteFromInbox(item.id, date, null))
            assertFalse(dao.promoteFromInbox(item.id, date, 3))
            val tasks = dao.getFocusTasksByDateNow(date).associate { it.focusSlot to it.title }
            assertEquals(mapOf(1 to "In inbox", 2 to "Committed"), tasks)
        }
    }

    private fun waitForText(text: String) {
        ui.waitUntil(5000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }
}
