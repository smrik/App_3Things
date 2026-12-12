package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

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
