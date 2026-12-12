package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.PlanSuggestions
import com.example.data.Task
import com.example.data.TaskRepository
import com.example.ui.ChoosePlan
import com.example.data.readSteps
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w393dp-h852dp-port-mdpi")
class ChoosePlanTest {
    @get:Rule val ui = createComposeRule()
    private val db = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(), AppDatabase::class.java,
    ).build()
    private val dao = db.taskDao()
    private val repository = TaskRepository(dao)
    private val day = "2030-01-03"
    private val existing = Task(
        id = 1, title = "Finished earlier", targetDate = day, isFocus = true,
        focusSlot = 2, isCompleted = true, dateCreated = 1L,
    )
    private val urgent = Task(
        id = 2, title = "Return keys", deadline = day, dateCreated = 40L,
        notes = "Ask at reception", subtasks = """["Collect keys"]""",
    )
    private val next = Task(id = 3, title = "Send report", deadline = "2030-01-05", dateCreated = 30L)
    private val oldest = Task(id = 4, title = "Call Lee", dateCreated = 10L)
    private val inbox = listOf(oldest, next, urgent)
    private var confirmations = 0

    @Before fun seedDay() = runBlocking(Dispatchers.IO) {
        dao.insertTask(existing)
        dao.insertInboxTasks(inbox)
    }

    @After fun close() = db.close()

    @Test fun recommendationsPrioritizeDeadlinesAndBreakTiesByAgeThenId() {
        val sameDeadline = next.copy(id = 5, dateCreated = 20L)
        val sameAge = oldest.copy(id = 6)
        val rows = listOf(sameAge, existing, sameDeadline) + inbox
        val plan = PlanSuggestions(rows, listOf(existing))
        assertEquals(listOf(1, 3), plan.slots)
        assertEquals(listOf(urgent, sameDeadline), plan.suggested)
        assertEquals(listOf(urgent, sameDeadline, next, oldest, sameAge), plan.choices)
        assertEquals(plan.choices, PlanSuggestions(rows.reversed(), listOf(existing)).choices)
    }

    @Test fun editingThenCancellingLeavesAllTasksAlone() {
        val before = stored()
        showPlan()
        ui.onNodeWithTag("plan_task_2").assertIsOn().performClick()
        ui.onNodeWithTag("plan_task_3").assertIsOn().performClick()
        ui.onNodeWithTag("plan_confirm").assertIsNotEnabled()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithTag("plan_choices").assertDoesNotExist()
        assertEquals(0, confirmations)
        assertEquals(before, stored())
    }

    @Test fun approvalAppliesOnlyReviewedChoicesInOpenSlotsOnce() {
        val before = stored()
        showPlan()
        ui.onNodeWithText("Due $day").assertIsDisplayed()
        ui.onNodeWithTag("plan_task_4").assertIsOff().assertIsNotEnabled()
        ui.onNodeWithTag("plan_task_3").performClick()
        ui.onNodeWithTag("plan_task_4").performClick()
        assertEquals(before, stored())
        ui.onNodeWithTag("plan_confirm").performSemanticsAction(SemanticsActions.OnClick) { click ->
            click()
            click()
        }
        ui.waitUntil(5000) { ui.onAllNodesWithTag("plan_choices").fetchSemanticsNodes().isEmpty() }
        assertEquals(1, confirmations)
        assertEquals(
            listOf(
                existing, urgent.copy(isFocus = true, focusSlot = 1, targetDate = day),
                next, oldest.copy(isFocus = true, focusSlot = 3, targetDate = day),
            ),
            stored(),
        )
    }

    @Test fun changedDeadlineRejectsTheWholePlanAndExplainsHowToRetry() {
        showPlan()
        runBlocking(Dispatchers.IO) { dao.setDeadline(next.id, "2030-01-07") }
        val edited = stored()
        ui.onNodeWithTag("plan_confirm").performClick()
        ui.waitUntil(5000) { ui.onAllNodesWithTag("plan_message").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithTag("plan_message").assertTextContains("Reopen Help me choose", substring = true)
        ui.onNodeWithTag("plan_confirm").assertDoesNotExist()
        ui.onNodeWithText("Close").performClick()
        assertEquals(edited, stored())
    }

    @Test fun writeFailureRollsBackEveryAssignmentAndKeepsTheReviewedSelectionForRetry() {
        val before = stored()
        // Fail the second update after the first priority has already been assigned.
        runBlocking(Dispatchers.IO) {
            db.openHelper.writableDatabase.execSQL("""
                CREATE TRIGGER reject_assignment BEFORE UPDATE OF isFocus ON tasks
                WHEN NEW.id = 4 BEGIN SELECT RAISE(ABORT, 'Simulated write failure'); END
            """.trimIndent())
        }
        showPlan()
        ui.onNodeWithTag("plan_task_3").performClick()
        ui.onNodeWithTag("plan_task_4").performClick()
        ui.onNodeWithTag("plan_confirm").performClick()
        ui.waitUntil(5000) { ui.onAllNodesWithTag("plan_save_error").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(before, stored())
        ui.onNodeWithTag("plan_task_2").assertIsOn()
        ui.onNodeWithTag("plan_task_3").assertIsOff()
        ui.onNodeWithTag("plan_task_4").assertIsOn()

        runBlocking(Dispatchers.IO) { db.openHelper.writableDatabase.execSQL("DROP TRIGGER reject_assignment") }
        ui.onNodeWithTag("plan_confirm").assertIsEnabled().performClick()
        ui.waitUntil(5000) { ui.onAllNodesWithTag("plan_choices").fetchSemanticsNodes().isEmpty() }
        assertEquals(2, confirmations)
        assertEquals(listOf(1, 2, 4), stored().filter { it.isFocus }.map { it.id })
    }

    @Test fun rapidTapsFromOneSnapshotToggleDuplicateLabelsByPosition() = runBlocking(Dispatchers.IO) {
        val snapshot = existing.copy(isCompleted = false, subtasks = """["Call","Call","✓ Call"]""")
        dao.updateTask(snapshot)
        val changes = (0..2).map { async { repository.toggleSubtask(snapshot, it) } }.awaitAll()
        assertTrue(changes.all { it })
        assertEquals(listOf("✓ Call", "✓ Call", "Call"), dao.findTask(snapshot.id)!!.readSteps())
        assertTrue(repository.toggleSubtask(snapshot, 1))
        assertEquals(listOf("✓ Call", "Call", "Call"), dao.findTask(snapshot.id)!!.readSteps())
    }

    @Test fun delayedTapsCannotChangeEditedMovedCompletedOrUnreadableSteps() = runBlocking(Dispatchers.IO) {
        val snapshot = existing.copy(isCompleted = false, subtasks = """["Call","Call"]""")
        val revisions = listOf(
            snapshot.copy(subtasks = """["Call","Email"]"""),
            snapshot.copy(subtasks = """["Call"]"""),
            snapshot.copy(subtasks = """["Call",null]"""),
            snapshot.copy(subtasks = "invalid"),
            snapshot.copy(isFocus = false, focusSlot = null, targetDate = null),
            snapshot.copy(isCompleted = true),
        )
        for (latest in revisions) {
            dao.updateTask(latest)
            assertFalse(repository.toggleSubtask(snapshot, 0))
            assertEquals(latest, dao.findTask(snapshot.id))
        }
    }

    @Test fun capacityLossAndCompetingApprovalsNeverCreateAPartialPlan() = runBlocking(Dispatchers.IO) {
        assertFalse(repository.applyPlan(day, listOf(urgent, urgent)))
        assertFalse(repository.applyPlan(day, listOf(existing)))
        assertFalse(repository.applyPlan("2030-02-29", listOf(urgent)))
        val approvals = List(3) { async { repository.applyPlan(day, listOf(urgent, next)) } }
        assertEquals(1, approvals.awaitAll().count { it })
        assertFalse(repository.applyPlan(day, listOf(oldest)))
        assertEquals(listOf(oldest), dao.getBacklogTasks().first())
        assertEquals(listOf(1, 2, 3), dao.getFocusTasksByDateNow(day).mapNotNull { it.focusSlot }.sorted())
    }

    private fun showPlan() {
        var reviewing by mutableStateOf(true)
        ui.setContent {
            MyApplicationTheme {
                if (reviewing) {
                    ChoosePlan(inbox, listOf(existing), day, today = "2030-01-02", onDismiss = { reviewing = false }) {
                        confirmations++
                        repository.applyPlan(day, it)
                    }
                }
            }
        }
    }

    private fun stored() = runBlocking(Dispatchers.IO) { dao.getAllTasks().first().sortedBy { it.id } }
}
