package com.example.data

import java.text.ParsePosition
import java.util.TimeZone

internal fun freePrioritySlots(priorities: List<Task>): List<Int> =
    (1..3).filterNot { slot -> priorities.any { it.focusSlot == slot } }

internal fun validPlanDay(day: String): Boolean {
    val format = plannerDateFormat().apply { timeZone = TimeZone.getTimeZone("UTC") }
    val parsed = format.parse(day, ParsePosition(0)) ?: return false
    return format.format(parsed) == day
}

/** Freeze the proposal during review. A new task must never join a plan by itself. */
internal class PlanSuggestions(inbox: List<Task>, priorities: List<Task>) {
    val slots = freePrioritySlots(priorities)
    val choices = inbox.filter { !it.isCompleted && !it.isFocus }.sortedWith(
        compareBy<Task> { it.deadline == null }
            .thenBy { it.deadline?.asciiDigits() }
            .thenBy { it.dateCreated }
            .thenBy { it.id },
    )
    val suggested = choices.take(slots.size)
}
