package com.example.data

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// Store local calendar dates independently of the language used to display the week.
internal fun plannerDateFormat() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
    isLenient = false
}

internal fun localDay() = plannerDateFormat().format(Date())

// Older builds used the display locale, including its decimal digits, for stored keys.
internal fun String.asciiDigits(): String {
    if (all { it.code < 128 }) return this
    return buildString {
        for (c in this@asciiDigits) append(c.digitToIntOrNull()?.digitToChar() ?: c)
    }
}

internal fun Task.isPlannedFor(date: String) = targetDate?.asciiDigits() == date

internal fun missedDates(dates: List<String>, today: String): List<String> {
    // Use UTC for validation only. A DST transition can skip local midnight.
    val format = plannerDateFormat().apply { timeZone = TimeZone.getTimeZone("UTC") }
    val shape = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
    require(shape.matches(today) && format.parse(today, ParsePosition(0)) != null)
    return dates.filter { raw ->
        val date = raw.asciiDigits()
        date < today && shape.matches(date) && format.parse(date, ParsePosition(0)) != null
    }
}
