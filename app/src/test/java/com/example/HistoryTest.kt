package com.example

import com.example.data.Task
import com.example.ui.completionHistory
import org.junit.Assert.*
import org.junit.Test
import java.util.TimeZone

class HistoryTest {
    private fun finished(id: Int, date: String?, timestamp: Long = id.toLong()) =
        Task(id = id, title = "Task $id", isCompleted = true, dateCompleted = timestamp, completedDay = date)

    @Test fun rollingWindowCountsEachDayOnceWhileMondayStartsTheNewWeek() {
        val work = listOf(
            finished(1, "2024-12-30"),
            finished(2, "2024-12-31"),
            finished(3, "2025-01-05"),
            finished(4, "2025-01-05"),
            finished(5, "2025-01-05"),
            finished(6, "2025-01-06"),
        )
        val monday = completionHistory(work, "2025-01-06")
        assertEquals("2024-12-31", monday.lastSevenDays.first())
        assertEquals("2025-01-06", monday.lastSevenDays.last())
        assertEquals(7, monday.lastSevenDays.size)
        assertEquals(3, monday.activeDays)
        assertEquals(1, monday.thisWeek)
        val sunday = completionHistory(work, "2025-01-05")
        assertEquals(5, sunday.thisWeek)
        val quietDay = completionHistory(work, "2025-01-07")
        assertEquals(2, quietDay.activeDays)
        assertEquals(1, quietDay.thisWeek)
    }

    @Test fun travelKeepsRecordedDayAndUsesDeviceZoneForLegacyTimestamps() {
        val work = listOf(finished(1, null, 0), finished(2, "1970-01-01", 0))
        val west = completionHistory(work, "1970-01-01", TimeZone.getTimeZone("GMT-08:00"))
        val east = completionHistory(work, "1970-01-01", TimeZone.getTimeZone("GMT+09:00"))
        assertEquals(listOf(work[0]), west.byDay["1969-12-31"])
        assertEquals(listOf(work[1]), west.byDay["1970-01-01"])
        assertEquals(2, west.activeDays)
        assertEquals(1, east.activeDays)
        assertEquals(2, east.byDay.getValue("1970-01-01").size)
    }

    @Test fun searchKeepsLocalDateOrderAndFindsArchivedTitlesAfterClearing() {
        val leapDay = "2024-02-29"
        val archived = finished(1, leapDay, 500).copy(title = "Call Lee", targetDate = "2024-02-22")
        val visible = finished(2, leapDay, 400).copy(title = "Book train", isFocus = true, focusSlot = 1)
        val laterDay = finished(3, "2024-03-01", 300).copy(title = "Return call")
        val reopened = finished(4, "2024-02-28").copy(isCompleted = false)
        val history = completionHistory(listOf(visible, laterDay, reopened, archived), "2024-03-01")
        assertEquals(listOf("2024-03-01", leapDay), history.byDay.keys.toList())
        assertEquals(listOf(archived, visible), history.byDay[leapDay])
        assertEquals(listOf(laterDay, archived), history.search("  CALL ").values.flatten())
        assertEquals(history.byDay, history.search(" "))
        assertTrue(history.search("unknown").isEmpty())
        assertEquals(3, history.thisWeek)
        assertEquals(2, history.activeDays)
    }
}
