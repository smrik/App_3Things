package com.example.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.ai.LocalCoach
import com.example.data.Task
import com.example.ui.components.ActionLabel
import com.example.ui.components.TileShape
import kotlinx.coroutines.CancellationException

// A day change may send the task to Inbox while this draft is open. Retain the
// reviewed assignment independently of the visible day. Never copy notes into it.
internal class StepRequest(task: Task, val mode: StepMode) : java.io.Serializable {
    private val id = task.id
    private val title = task.title
    private val previous = task.subtasks
    private val day = task.targetDate
    private val slot = task.focusSlot

    fun snapshot() = Task(id = id, title = title, isFocus = true, targetDate = day,
        focusSlot = slot, subtasks = previous)
}

@Composable
internal fun ReviewSteps(
    task: Task, mode: StepMode, coach: LocalCoach, onDismiss: () -> Unit,
    onSave: suspend (Task, List<String>) -> Boolean,
) {
    val existing = remember(task.subtasks) { task.readSteps() }
    var suggested by rememberSaveable(task.id, mode) { mutableStateOf<List<String>?>(null) }
    val initial = if (mode == StepMode.Manual) existing else suggested
    var failed by remember(task.id, mode) { mutableStateOf(false) }
    if (existing != null && initial == null && !failed) {
        LaunchedEffect(task.id, mode) {
            try {
                suggested = coach.suggest(task.title).steps
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            }
        }
    }
    if (existing != null && initial != null) {
        StepEditor(task.title, initial, mode, onDismiss, existing = existing) { steps -> onSave(task, steps) }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss, shape = TileShape,
            containerColor = MaterialTheme.colorScheme.surface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            text = {
                Text(when {
                    existing == null -> "Saved steps could not be read."
                    failed -> "Couldn’t load the model. You can still add steps by hand."
                    else -> "Finding steps on this device…"
                })
            },
            confirmButton = { ActionLabel(if (failed) "Close" else "Cancel", onDismiss) },
        )
    }
}
