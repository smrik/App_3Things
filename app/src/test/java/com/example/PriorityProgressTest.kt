package com.example

import com.example.data.PriorityProgress
import com.example.data.Task
import org.junit.Assert.*
import org.junit.Test

class PriorityProgressTest {
    @Test fun boardAndNotificationCountOnlyOccupiedSlots() {
        val empty = PriorityProgress(emptyList())
        assertEquals("0 PLANNED", empty.label)
        assertEquals("No priorities planned for today", empty.notification)
        assertFalse(empty.ongoing)
        for (total in 1..3) {
            for (done in 0..total) {
                val tasks = (1..total).map {
                    Task(title = "Task $it", isFocus = true, focusSlot = 4 - it, isCompleted = it <= done)
                }
                val progress = PriorityProgress(tasks)
                assertEquals("$done / $total DONE", progress.label)
                assertEquals("$done of $total completed", progress.notification)
                assertEquals(done < total, progress.ongoing)
            }
        }
    }
}
