package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.Task
import com.example.data.plannerDateFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MissedPrioritiesTest {
    private val db = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(), AppDatabase::class.java
    ).build()
    private val dao = db.taskDao()

    @After fun close() = db.close()

    private fun priority(id: Int, date: String?) = Task(
        id = id, title = "Priority $id", isFocus = true, focusSlot = 1, targetDate = date,
        notes = "Keep this note", subtasks = """["✓ Done", "Next"]""",
    )

    @Test fun midnightReleasesOnlyOpenPastSlotsEvenOnConcurrentRefresh() = runBlocking {
        val today = priority(1, "2026-12-31")
        val tomorrow = priority(2, "2027-01-01")
        val finished = today.copy(id = 3, isCompleted = true, dateCompleted = 12L, focusSlot = 2)
        val archived = finished.copy(id = 4, isFocus = false, focusSlot = null)
        val inbox = Task(id = 5, title = "Inbox", targetDate = "2024-01-01")
        val untouched = listOf(tomorrow, finished, archived, inbox)
        (untouched + today).forEach { dao.insertTask(it) }
        assertEquals(0, dao.recoverMissedPriorities("2026-12-31"))
        val counts = List(3) { async(Dispatchers.IO) { dao.recoverMissedPriorities("2027-01-01") } }
        assertEquals(listOf(0, 0, 1), counts.awaitAll().sorted())
        val result = dao.getAllTasks().first().sortedBy { it.id }
        assertEquals(listOf(today.copy(isFocus = false, focusSlot = null, targetDate = null)) + untouched, result)
        dao.updateSubtasks(today.id, """["Late reply"]""")
        assertEquals(result.first().copy(subtasks = """["Late reply"]"""),
            dao.getBacklogTasks().first().single { it.id == today.id })
    }

    @Test fun localizedDatesStayVisibleAndMalformedDatesAreLeftAlone() = runBlocking {
        val invalid = listOf(null, "2025-02-29", "2024-02-30", "2024-13-01", "2024-1-2", "2024-01-01x", "")
            .mapIndexed { i, key -> priority(i + 10, key) }
        val past = priority(1, "٢٠٢٤-٠٢-٢٩")
        val today = priority(2, "٢٠٢٦-٠٣-٠١")
        val future = priority(3, "۲۰۲۶-۰۳-۰۲")
        val existing = invalid + listOf(today, future)
        (existing + past).forEach { dao.insertTask(it) }
        assertEquals(1, dao.recoverMissedPriorities("2026-03-01"))
        assertEquals(existing.toSet(), dao.getFocusTasks().first().toSet())
        assertEquals(listOf(today), dao.getFocusTasksByDateNow("2026-03-01"))
        assertEquals(listOf(future), dao.getFocusTasksByDate("2026-03-02").first())
        assertFalse(dao.promoteFromInbox(past.id, "2026-03-01", 1))
        assertEquals(past.id, dao.getBacklogTasks().first().single().id)
    }

    @Test fun staleEditsCannotRescheduleRecoveredWork() = runBlocking {
        val old = priority(1, "2026-03-01")
        dao.insertTask(old)
        dao.recoverMissedPriorities("2026-03-02")
        assertFalse(dao.reorderPriority(old, 3))
        assertFalse(dao.setCompleted(old, true))
        dao.movePriorityToDay(old, "2026-03-02")
        assertEquals(old.id, dao.getBacklogTasks().first().single().id)
        assertTrue(dao.getFocusTasks().first().isEmpty())
    }

    @Test fun rapidSwapsAndMovesRespectOccupiedSlotsAndPreserveEdits() = runBlocking {
        val first = priority(1, "2026-03-01")
        val second = first.copy(id = 2, focusSlot = 2)
        val tomorrow = "2026-03-02"
        listOf(first, second, priority(3, tomorrow), priority(4, tomorrow).copy(focusSlot = 2))
            .forEach { dao.insertTask(it) }
        dao.updateSubtasks(first.id, """["New step"]""")
        val swaps = List(2) { async(Dispatchers.IO) { dao.reorderPriority(first, 2) } }
        assertEquals(1, swaps.awaitAll().count { it })
        val reordered = dao.getFocusTasksByDateNow("2026-03-01")
        assertEquals(mapOf(1 to 2, 2 to 1), reordered.associate { it.id to it.focusSlot })
        assertEquals("""["New step"]""", dao.findTask(1)?.subtasks)
        reordered.map { async(Dispatchers.IO) { dao.movePriorityToDay(it, tomorrow) } }.awaitAll()
        assertEquals(listOf(1, 2, 3), dao.getFocusTasksByDateNow(tomorrow).mapNotNull { it.focusSlot }.sorted())
        assertNull(dao.getBacklogTasks().first().single().targetDate)
        assertEquals(4, dao.getAllTasks().first().size)
    }

    @Test fun undoCannotDisplaceANewOccupant() = runBlocking {
        val first = priority(1, "2026-03-01")
        dao.insertTask(first)
        assertTrue(dao.moveToInbox(first))
        dao.restorePriority(first)
        assertEquals(first, dao.findTask(first.id))
        assertTrue(dao.moveToInbox(first))
        val replacement = first.copy(id = 2)
        assertTrue(dao.insertPriorityOrQueue(replacement))
        dao.restorePriority(first)
        assertEquals(listOf(replacement), dao.getFocusTasks().first())
        assertEquals(first.id, dao.getBacklogTasks().first().single().id)
    }

    @Test fun deviceTimeZoneSetsTheDayAndDisplayLocaleDoesNotChangeTheKey() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            val format = plannerDateFormat()
            format.timeZone = TimeZone.getTimeZone("GMT-12:00")
            assertEquals("1969-12-31", format.format(Date(0)))
            format.timeZone = TimeZone.getTimeZone("GMT+14:00")
            assertEquals("1970-01-01", format.format(Date(0)))
        } finally {
            Locale.setDefault(original)
        }
    }
}
