package com.example.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.Task
import com.example.ui.components.*
import org.json.JSONArray
import org.json.JSONException

@Composable
internal fun TaskComposer(slot: Int?, onDismiss: () -> Unit, onSave: (String, String?) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val submit = { if (title.isNotBlank()) onSave(title.trim(), notes.trim().ifEmpty { null }) }
    val dialogWidth = (LocalConfiguration.current.screenWidthDp.dp - 48.dp).coerceIn(1.dp, 560.dp)
    AlertDialog(
        modifier = Modifier.width(dialogWidth),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        onDismissRequest = onDismiss, shape = TileShape,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(slot?.let { "Priority $it" } ?: "Add to inbox") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    title, { title = it }, singleLine = true, label = { Text("Task title") }, shape = TileShape,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus)
                        .testTag(if (slot == null) "backlog_input_field" else "new_focus_input"),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
                LaunchedEffect(focus) { focus.requestFocus() }
                OutlinedTextField(
                    notes, { notes = it }, label = { Text("Notes (optional)") }, maxLines = 3, shape = TileShape,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                )
            }
        },
        confirmButton = {
            ActionLabel(
                "Add task", submit,
                Modifier.testTag(if (slot == null) "backlog_add_button" else "confirm_focus_add"),
                filled = true, enabled = title.isNotBlank(),
            )
        },
        dismissButton = { ActionLabel("Cancel", onDismiss) },
    )
}

@Composable
internal fun TaskDetails(
    task: Task, generating: Boolean, onDismiss: () -> Unit, onBreakDown: () -> Unit,
    onSubtask: (String) -> Unit, onUp: () -> Unit, onDown: () -> Unit, onTomorrow: () -> Unit, onInbox: () -> Unit,
    onClearCompleted: () -> Unit,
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
