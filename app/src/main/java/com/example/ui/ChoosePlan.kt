package com.example.ui

import android.database.sqlite.SQLiteException
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.PlanSuggestions
import com.example.data.Task
import com.example.data.freePrioritySlots
import com.example.data.plannerDateFormat
import com.example.ui.components.ActionLabel
import com.example.ui.components.MicroLabel
import com.example.ui.components.TileShape
import com.example.ui.components.pressAction
import java.util.Date
import kotlinx.coroutines.launch

@Composable
internal fun ChoosePlan(
    inbox: List<Task>,
    priorities: List<Task>,
    day: String,
    today: String,
    onDismiss: () -> Unit,
    onConfirm: suspend (List<Task>) -> Boolean,
) {
    val plan = remember(day) { PlanSuggestions(inbox, priorities) }
    val limit = plan.slots.size
    var selected by rememberSaveable(day) { mutableStateOf(plan.suggested.map { it.id }) }
    var applying by remember(day) { mutableStateOf(false) }
    var stale by rememberSaveable(day) { mutableStateOf(false) }
    var saveFailed by rememberSaveable(day) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val message = when {
        stale -> "The day or Inbox changed. Reopen Help me choose to review the latest tasks."
        limit == 0 -> "All three priorities are filled for $day."
        plan.choices.isEmpty() -> "Add a task to Inbox to get a suggestion."
        else -> null
    }

    fun applySelection() {
        if (applying || stale || selected.isEmpty()) return
        saveFailed = false
        val tasks = plan.choices.filter { it.id in selected }
        if (tasks.size != selected.size || plan.slots != freePrioritySlots(priorities)) {
            stale = true
            return
        }
        applying = true
        scope.launch {
            val saved = try {
                onConfirm(tasks)
            } catch (_: SQLiteException) {
                saveFailed = true
                return@launch
            } finally {
                applying = false
            }
            if (saved) onDismiss() else stale = true
        }
    }

    AlertDialog(
        modifier = Modifier.width(plannerDialogWidth()),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        shape = TileShape,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = { if (!applying) onDismiss() },
        title = {
            Column {
                Text("Help me choose", style = MaterialTheme.typography.titleLarge)
                if (saveFailed) Text(
                    "Couldn’t save the plan. Your choices are here. Try again.",
                    Modifier.testTag("plan_save_error"), color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        text = {
            if (message != null) {
                Text(message, Modifier.testTag("plan_message"))
            } else {
                val added = remember { plannerDateFormat() }
                LazyColumn(Modifier.fillMaxWidth().testTag("plan_choices")) {
                    item {
                        MicroLabel("$day · ${selected.size} OF $limit SELECTED")
                        Text(
                            "Earliest deadlines first, then oldest tasks. Uncheck a task to swap it.",
                            Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    itemsIndexed(plan.choices, key = { _, task -> task.id }) { index, task ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        val checked = task.id in selected
                        val enabled = !applying && (checked || selected.size < limit)
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("plan_task_${task.id}")
                                .semantics { toggleableState = ToggleableState(checked) }
                                .pressAction(role = Role.Checkbox, enabled = enabled) {
                                    if (task.id in selected) selected = selected - task.id
                                    else if (selected.size < limit) selected = selected + task.id
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(task.title, style = MaterialTheme.typography.bodyLarge,
                                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    task.deadline?.let { if (it == today) "Due today" else "Due $it" } ?: "Added ${added.format(Date(task.dateCreated))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                            TaskCheck(checked)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (message == null) {
                ActionLabel(
                    if (selected.size == 1) "Plan 1 task" else "Plan ${selected.size} tasks",
                    ::applySelection, Modifier.testTag("plan_confirm"),
                    filled = true, enabled = !applying && selected.isNotEmpty(),
                )
            }
        },
        dismissButton = { ActionLabel(if (message == null) "Cancel" else "Close", onDismiss, enabled = !applying) },
    )
}
