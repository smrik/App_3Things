package com.example.ui

import com.example.data.Task
import com.example.data.plannerDateFormat
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.TimeZone

internal data class CompletionHistory(
    val byDay: Map<String, List<Task>>,
    val thisWeek: Int,
    val lastSevenDays: List<String>,
) {
    val activeDays = lastSevenDays.count { it in byDay }

    fun search(query: String): Map<String, List<Task>> {
        val term = query.trim()
        if (term.isEmpty()) return byDay
        return byDay.mapValues { (_, tasks) -> tasks.filter { it.title.contains(term, ignoreCase = true) } }
            .filterValues { it.isNotEmpty() }
    }
}

internal fun completionHistory(
    tasks: List<Task>,
    today: String,
    zone: TimeZone = TimeZone.getDefault(),
): CompletionHistory {
    // Older rows have only a timestamp. Preserve the recorded local day for newer rows after travel.
    val legacy = plannerDateFormat().apply { timeZone = zone }
    val byDay = tasks.filter { it.isCompleted && it.dateCompleted != null }
        .sortedWith(compareByDescending<Task> { it.dateCompleted }.thenByDescending { it.id })
        .groupBy { it.completedDay ?: legacy.format(Date(requireNotNull(it.dateCompleted))) }
        .toSortedMap(reverseOrder())

    // These are already local day keys. UTC keeps date arithmetic independent of DST gaps.
    val utc = TimeZone.getTimeZone("UTC")
    val key = plannerDateFormat().apply { timeZone = utc }
    val day = GregorianCalendar(utc).apply { time = requireNotNull(key.parse(today)) }
    val daysSinceMonday = (day.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
    day.add(Calendar.DAY_OF_MONTH, -6)
    val lastSevenDays = List(7) {
        val date = key.format(day.time)
        day.add(Calendar.DAY_OF_MONTH, 1)
        date
    }
    val thisWeek = lastSevenDays.takeLast(daysSinceMonday + 1).sumOf { byDay[it].orEmpty().size }
    return CompletionHistory(byDay, thisWeek, lastSevenDays)
}
