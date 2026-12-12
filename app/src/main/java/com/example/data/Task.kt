package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONException

@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val isCompleted: Boolean = false,
    val isFocus: Boolean = false,
    val focusSlot: Int? = null, // 1, 2, or 3
    val dateCreated: Long = System.currentTimeMillis(),
    val dateCompleted: Long? = null,
    val targetDate: String? = null, // YYYY-MM-DD
    val notes: String? = null,
    val subtasks: String = "[]", // JSON array of subtasks
    val deadline: String? = null, // Optional calendar day, independent of targetDate
    val completedDay: String? = null, // Local date at the time of completion
)

internal const val CHECKED_STEP = "✓ "
private val whitespace = Regex("\\s+")

// Compare suggestions without changing the saved spelling or completion state.
internal fun String.stepKey() = trim().removePrefix(CHECKED_STEP).trim().trimEnd('.', '!', '?')
    .replace(whitespace, " ").lowercase()

// A draft can only modify the open task and assignment that were reviewed.
// The editor keeps a snapshot without notes and writes only the steps column.
internal fun Task.matchesStepSnapshot(snapshot: Task) =
    !isCompleted && id == snapshot.id && dateCreated == snapshot.dateCreated &&
        title == snapshot.title && subtasks == snapshot.subtasks && deadline == snapshot.deadline &&
        isFocus == snapshot.isFocus && targetDate == snapshot.targetDate && focusSlot == snapshot.focusSlot

internal fun Task.readSteps(): List<String>? {
    val array = try { JSONArray(subtasks) } catch (_: JSONException) { return null }
    // getString would silently convert JSON null, numbers or objects to task text.
    return List(array.length()) { array.opt(it) as? String ?: return null }
}
