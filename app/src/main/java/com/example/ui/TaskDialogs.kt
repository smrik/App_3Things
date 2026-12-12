package com.example.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.CHECKED_STEP
import com.example.data.Task
import com.example.data.readSteps
import com.example.ui.components.*

@Composable
internal fun plannerDialogWidth() =
    (LocalConfiguration.current.screenWidthDp.dp - 32.dp).coerceIn(1.dp, 560.dp)

@Composable
internal fun TaskDetails(
    task: Task, onDismiss: () -> Unit, onEdit: (StepMode) -> Unit,
    onSubtask: (Int) -> Unit, onUp: () -> Unit, onDown: () -> Unit, onTomorrow: () -> Unit, onInbox: () -> Unit,
    onClearCompleted: () -> Unit, onDeadline: (String?) -> Unit,
    hasDraft: Boolean = false,
) {
    val subtasks = remember(task.subtasks) { task.readSteps() }
    val slot = requireNotNull(task.focusSlot)
    var options by rememberSaveable(task.id) { mutableStateOf(false) }
    AlertDialog(
        modifier = Modifier.width(plannerDialogWidth()),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        onDismissRequest = { if (options) options = false else onDismiss() },
        shape = TileShape, containerColor = MaterialTheme.colorScheme.surface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = { MicroLabel("PRIORITY 0$slot") },
        text = {
            if (options) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    Text(task.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(8.dp))
                    if (!task.isCompleted && subtasks != null) {
                        DetailAction(if (subtasks.isEmpty()) "Add steps" else "Edit steps", { onEdit(StepMode.Manual) })
                    }
                    DeadlineControl(task.deadline, onDeadline)
                    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    if (slot > 1) DetailAction("Move priority up", onUp)
                    if (slot < 3) DetailAction("Move priority down", onDown)
                    DetailAction("Move to tomorrow", onTomorrow)
                    DetailAction("Move to inbox", onInbox, Modifier.testTag("demote_task_$slot"))
                }
            } else {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    Text(task.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    if (!task.notes.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(task.notes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                    }
                    task.deadline?.let {
                        Spacer(Modifier.height(8.dp))
                        Text("Due $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                    }
                    if (subtasks == null) {
                        Text("Saved steps could not be read.", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (!subtasks.isNullOrEmpty()) Spacer(Modifier.height(12.dp))
                    subtasks.orEmpty().forEachIndexed { index, subtask ->
                        val checked = subtask.startsWith(CHECKED_STEP)
                        Row(
                            Modifier.fillMaxWidth().semantics { toggleableState = ToggleableState(checked) }
                                .pressAction(enabled = !task.isCompleted, role = Role.Checkbox) { onSubtask(index) }
                                .heightIn(min = 40.dp).padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TaskCheck(checked)
                            Spacer(Modifier.width(10.dp))
                            Text(subtask.removePrefix(CHECKED_STEP), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    if (task.isCompleted) {
                        ActionLabel("Clear completed", onClearCompleted, Modifier.fillMaxWidth().testTag("archive_button"))
                    } else if (subtasks != null) {
                        ActionLabel(if (hasDraft) "Review steps" else "Help me start",
                            { onEdit(if (hasDraft) StepMode.Assistant else StepMode.Start) },
                            Modifier.fillMaxWidth(), filled = true)
                    }
                }
            }
        },
        dismissButton = {
            if (options) ActionLabel("Back", { options = false })
            else ActionLabel("More options", { options = true }, Modifier.testTag("task_more"))
        },
        confirmButton = { ActionLabel("Close", onDismiss) },
    )
}

@Composable
private fun DetailAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().heightIn(min = 48.dp).pressAction(onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun InboxDetails(
    task: Task, onDismiss: () -> Unit, onDelete: () -> Unit, onReview: (() -> Unit)? = null,
    onDeadline: (String?) -> Unit,
) {
    AlertDialog(
        modifier = Modifier.width(plannerDialogWidth()),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        shape = TileShape,
        containerColor = MaterialTheme.colorScheme.surface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        onDismissRequest = onDismiss,
        title = { MicroLabel("INBOX") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(task.title, style = MaterialTheme.typography.titleLarge)
                if (!task.notes.isNullOrBlank()) {
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(task.notes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                    }
                }
                val steps = remember(task.subtasks) { task.readSteps() }
                steps.orEmpty().forEach { step -> Text(step, style = MaterialTheme.typography.bodyMedium) }
                if (onReview != null && steps != null) {
                    ActionLabel("Review steps", onReview, Modifier.fillMaxWidth(), filled = true)
                }
                DeadlineControl(task.deadline, onDeadline)
            }
        },
        dismissButton = {
            ActionLabel("Delete task", onDelete, Modifier.testTag("delete_backlog_task_${task.id}"))
        },
        confirmButton = { ActionLabel("Close", onDismiss) },
    )
}

@Composable
internal fun ReplacePriority(
    task: Task, priorities: List<Task>, onDismiss: () -> Unit, onReplace: (Task) -> Unit,
) {
    AlertDialog(
        shape = TileShape,
        containerColor = MaterialTheme.colorScheme.surface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        onDismissRequest = onDismiss,
        title = { Text("Which priority should “${task.title}” replace?", maxLines = 3,
            overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text("Open tasks go back to Inbox. Completed tasks stay in History.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.height(8.dp))
                priorities.sortedBy { it.focusSlot }.forEach { occupant ->
                    val prefix = if (occupant.isCompleted) "✓ " else ""
                    DetailAction("0${occupant.focusSlot}   $prefix${occupant.title}", { onReplace(occupant) },
                        Modifier.testTag("replace_priority_${occupant.focusSlot}"))
                }
            }
        },
        confirmButton = { ActionLabel("Cancel", onDismiss) },
    )
}
