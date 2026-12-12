package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.MAX_DRAFT_CHARS
import com.example.data.Task
import com.example.ui.components.ActionLabel
import com.example.ui.components.TileShape

@Composable
internal fun TaskComposer(
    status: CaptureState,
    slot: Int? = null,
    onDismiss: () -> Unit,
    onSave: (List<Task>) -> Unit,
    initialShare: String? = null,
) {
    var title by rememberSaveable(initialShare) {
        mutableStateOf(initialShare?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim().orEmpty())
    }
    var deadline by rememberSaveable(initialShare) { mutableStateOf<String?>(null) }
    var notes by rememberSaveable(initialShare) { mutableStateOf("") }
    var oversized by remember(initialShare) { mutableStateOf(false) }
    val submitted = status != CaptureState.Ready && status != CaptureState.Failed
    val focus = remember(initialShare) { FocusRequester() }
    val titles = remember(title) {
        title.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    }
    val batch = titles.size > 1
    // Each pasted title gets its own copy of the notes in Room.
    val titleChars = remember(titles) { titles.sumOf { it.length.toLong() } }
    val batchTooLarge = batch && titleChars + notes.trim().length.toLong() * titles.size > MAX_DRAFT_CHARS
    val canSubmit = titles.isNotEmpty() && !submitted && !oversized && !batchTooLarge

    fun submit() {
        if (!canSubmit) return
        val details = listOfNotNull(notes.trim().ifEmpty { null }, initialShare)
            .joinToString("\n\n").ifEmpty { null }
        onSave(titles.map { Task(title = it, notes = details, deadline = deadline) })
    }

    val width = (LocalConfiguration.current.screenWidthDp.dp - 48.dp).coerceIn(1.dp, 560.dp)
    AlertDialog(
        modifier = Modifier.width(width),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        onDismissRequest = { if (!submitted) onDismiss() },
        shape = TileShape,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(slot?.let { "Priority $it" } ?: if (batch) "Review tasks" else "Add to inbox") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (oversized) {
                    Text("That text is too long. Edit the draft or paste a shorter selection.")
                } else if (batchTooLarge) {
                    Text("The notes are too long to copy to every task. Shorten them or split the list.")
                }
                if (status == CaptureState.Failed) {
                    Text("Couldn’t save. Check device storage and try again.")
                }
                OutlinedTextField(
                    enabled = !submitted,
                    value = title,
                    onValueChange = { value ->
                        oversized = value.length + notes.length > MAX_DRAFT_CHARS
                        if (!oversized) title = if (initialShare == null && slot == null) value else value.lines().joinToString(" ")
                    },
                    label = { Text(if (batch) "One task per line" else "Task title") },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag(if (slot == null) "backlog_input_field" else "new_focus_input"),
                    shape = TileShape,
                    maxLines = 6,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
                LaunchedEffect(focus) { focus.requestFocus() }
                OutlinedTextField(
                    enabled = !submitted,
                    value = notes,
                    onValueChange = {
                        oversized = it.length + title.length > MAX_DRAFT_CHARS
                        if (!oversized) notes = it
                    },
                    label = { Text(if (batch) "Notes for all tasks (optional)" else "Notes (optional)") },
                    modifier = Modifier.fillMaxWidth().testTag("capture_notes"),
                    shape = TileShape,
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
                DeadlineControl(deadline) { deadline = it }
                if (initialShare != null) {
                    Text("Attached to notes", style = MaterialTheme.typography.labelMedium)
                    Text(initialShare, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            ActionLabel(
                text = if (batch) "Add ${titles.size} tasks" else "Add task",
                onClick = ::submit,
                modifier = Modifier.testTag(if (slot == null) "backlog_add_button" else "confirm_focus_add"),
                filled = true,
                enabled = canSubmit,
            )
        },
        dismissButton = { ActionLabel("Cancel", onDismiss, enabled = !submitted) },
    )
}
