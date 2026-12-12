package com.example.data

/** Empty slots reserve space on the board, but count only the tasks the user chose. */
internal class PriorityProgress(tasks: List<Task>) {
    val slots = tasks.filter { it.focusSlot in 1..3 }.associateBy { it.focusSlot }
    val total = slots.size
    val done = slots.values.count { it.isCompleted }
    val label = if (total == 0) "0 PLANNED" else "$done / $total DONE"
    val notification = if (total == 0) "No priorities planned for today" else "$done of $total completed"
    val ongoing = done < total
}
