package com.example.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.Task
import com.example.ui.components.*
import org.json.JSONArray
import org.json.JSONException

@Composable
internal fun TaskDetails(
    task: Task, generating: Boolean, onDismiss: () -> Unit, onBreakDown: () -> Unit,
    onSubtask: (String) -> Unit, onUp: () -> Unit, onDown: () -> Unit, onTomorrow: () -> Unit, onInbox: () -> Unit,
    onClearCompleted: () -> Unit, onDeadline: (String?) -> Unit,
) {
    val subtasks = remember(task.subtasks) {
        try {
            val array = JSONArray(task.subtasks)
            List(array.length()) { array.getString(it) }
        } catch (_: JSONException) { emptyList() }
    }
    val slot = requireNotNull(task.focusSlot)
    val dialogWidth = (LocalConfiguration.current.screenWidthDp.dp - 48.dp).coerceIn(1.dp, 560.dp)
    AlertDialog(
        modifier = Modifier.width(dialogWidth),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        onDismissRequest = onDismiss, shape = TileShape, containerColor = MaterialTheme.colorScheme.surface,
        title = { MicroLabel("PRIORITY 0$slot") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                Text(task.title, style = MaterialTheme.typography.titleLarge)
                if (!task.notes.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(task.notes, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(12.dp))
                DeadlineControl(task.deadline, onDeadline)
                if (generating) LinearProgressIndicator(Modifier.fillMaxWidth())
                else if (subtasks.isEmpty() && !task.isCompleted) DetailAction("Break down", onBreakDown)
                subtasks.forEach { subtask ->
                    val checked = subtask.startsWith("✓ ")
                    Row(
                        Modifier.fillMaxWidth().semantics { toggleableState = ToggleableState(checked) }
                            .pressAction(role = Role.Checkbox) { onSubtask(subtask) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TaskCheck(checked)
                        Spacer(Modifier.width(10.dp))
                        Text(subtask.removePrefix("✓ "), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                if (task.isCompleted) DetailAction("Clear completed", onClearCompleted, Modifier.testTag("archive_button"))
                if (slot > 1) DetailAction("Move priority up", onUp)
                if (slot < 3) DetailAction("Move priority down", onDown)
                DetailAction("Move to tomorrow", onTomorrow)
                DetailAction("Move to inbox", onInbox, Modifier.testTag("demote_task_$slot"))
            }
        },
        confirmButton = { ActionLabel("Done", onDismiss) },
    )
}

@Composable
private fun DetailAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(text, modifier.fillMaxWidth().pressAction(onClick = onClick).padding(vertical = 10.dp),
        style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun InboxDetails(task: Task, onDismiss: () -> Unit, onDeadline: (String?) -> Unit) {
    AlertDialog(
        shape = TileShape,
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { MicroLabel("INBOX") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(task.title, style = MaterialTheme.typography.titleLarge)
                if (!task.notes.isNullOrBlank()) {
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(task.notes, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                DeadlineControl(task.deadline, onDeadline)
            }
        },
        confirmButton = { ActionLabel("Done", onDismiss) },
    )
}

@Composable
internal fun ReplacePriority(
    task: Task, priorities: List<Task>, onDismiss: () -> Unit, onReplace: (Task) -> Unit,
) {
    AlertDialog(
        shape = TileShape,
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
        title = { Text("Which priority should “${task.title}” replace?", maxLines = 3,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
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
