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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.MAX_DRAFT_CHARS
import com.example.ui.components.*
import java.io.Serializable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal enum class StepMode { Start, Manual, Assistant }

private const val CHECKED = "✓ "
private val whitespace = Regex("\\s+")

private fun String.stepKey() = trim().removePrefix(CHECKED).trim().trimEnd('.', '!', '?')
    .replace(whitespace, " ").lowercase()

private enum class StepError(val message: String) {
    TooLong("The list is too long. Shorten or remove a step."),
    SaveFailed("Couldn’t save. Your draft is here. Try again."),
}

// Keep completion separate from editable text, even when two rows have the same title.
private data class DraftStep(val id: Int, val text: String, val done: Boolean = false) : Serializable {
    fun encoded() = (if (done) CHECKED else "") + text.trim()
}

@Composable
internal fun StepEditor(
    taskTitle: String,
    initial: List<String>,
    mode: StepMode,
    onDismiss: () -> Unit,
    existing: List<String> = emptyList(),
    onReject: (() -> Unit)? = null,
    onSave: suspend (List<String>) -> Boolean,
) {
    // Help me start only appends. Manual editing owns the full list, including any repeated titles.
    val retained = if (mode != StepMode.Manual) existing else emptyList()
    val retainedLength = remember(retained) { retained.sumOf { it.length } }
    val savedKeys = remember(retained) { retained.mapTo(mutableSetOf()) { it.stepKey() } }
    val choices = remember(initial, mode, savedKeys) {
        if (mode == StepMode.Manual) initial else initial
            .map { it.trim().removePrefix(CHECKED).trim() }
            .filter { it.isNotBlank() && it.stepKey() !in savedKeys }
            .distinctBy { it.stepKey() }
    }
    var expanded by rememberSaveable(taskTitle, mode) { mutableStateOf(false) }
    var steps by rememberSaveable(taskTitle, mode) {
        val visible = if (mode == StepMode.Start) choices.take(1) else choices
        mutableStateOf(visible.ifEmpty { listOf("") }.mapIndexed { index, text ->
            DraftStep(index, text.removePrefix(CHECKED), text.startsWith(CHECKED))
        })
    }
    var focusId by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<StepError?>(null) }
    val scope = rememberCoroutineScope()
    val draftKeys = if (mode != StepMode.Manual) steps.filter { it.text.isNotBlank() }.map { it.text.stepKey() } else emptyList()
    val duplicate = draftKeys.any { it in savedKeys } || draftKeys.size != draftKeys.distinct().size
    val remaining = if (mode == StepMode.Start && !expanded) {
        choices.drop(1).filterNot { it.stepKey() in draftKeys }
    } else emptyList()
    val clearing = mode == StepMode.Manual && initial.isNotEmpty() && steps.isEmpty()
    // The full list becomes part of the task snapshot on the next edit. Count
    // both previously saved text and suggestions revealed without typing.
    val totalLength = retainedLength + steps.sumOf { it.text.length + if (it.done) CHECKED.length else 0 }
    val tooLong = totalLength > MAX_DRAFT_CHARS || error == StepError.TooLong
    val ready = clearing || (steps.isNotEmpty() && steps.all { it.text.isNotBlank() } && !duplicate && !tooLong)
    val title = when {
        mode == StepMode.Assistant -> "Assistant draft"
        mode == StepMode.Manual -> "Edit steps"
        choices.isEmpty() -> "Add a step"
        expanded || steps.size > 1 -> "Review steps"
        retained.isNotEmpty() -> "Suggested next step"
        else -> "Suggested first step"
    }
    fun submit() {
        if (saving || !ready) return
        val approved = retained + steps.map { it.encoded() }
        saving = true
        error = null
        scope.launch {
            val saved = try {
                onSave(approved)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            } finally {
                saving = false
            }
            if (saved) onDismiss() else error = StepError.SaveFailed
        }
    }

    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val colors = MaterialTheme.colorScheme
        val focus = LocalFocusManager.current
        Surface(
            Modifier.padding(16.dp).imePadding().widthIn(max = 520.dp).fillMaxWidth().testTag("step_editor"),
            shape = TileShape, color = colors.surface,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Keep the approval controls reachable with a keyboard on a short screen.
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    Text(taskTitle, style = MaterialTheme.typography.bodyLarge, color = colors.secondary,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (mode != StepMode.Manual && choices.isEmpty()) {
                        Text("No new suggestions. You can write your own step.", style = MaterialTheme.typography.bodyMedium)
                    } else if (retained.isNotEmpty()) {
                        Text("Your saved steps will stay in place.", style = MaterialTheme.typography.bodyMedium)
                    }
                    steps.forEachIndexed { index, step ->
                        key(step.id) {
                            val requester = remember { FocusRequester() }
                            val number = index + 1
                            val next = steps.getOrNull(index + 1)
                            TextField(
                                value = step.text,
                                enabled = !saving,
                                onValueChange = { value ->
                                    val size = totalLength - step.text.length + value.length
                                    if (size > MAX_DRAFT_CHARS && size > totalLength) {
                                        error = StepError.TooLong
                                    } else {
                                        error = null
                                        val updated = step.copy(text = value.trimStart().removePrefix(CHECKED))
                                        steps = steps.map { if (it.id == step.id) updated else it }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().focusRequester(requester).testTag("step_input_$number"),
                                textStyle = MaterialTheme.typography.bodyLarge,
                                label = { Text(if (step.done) "Step $number · Done" else "Step $number") },
                                trailingIcon = {
                                    if (!saving) IconAction(
                                        Mark.Close, "Remove step $number",
                                        onClick = {
                                            error = null
                                            steps = steps.filterNot { it.id == step.id }
                                        },
                                        modifier = Modifier.testTag("step_remove_$number"),
                                    )
                                },
                                maxLines = 4,
                                keyboardOptions = KeyboardOptions(imeAction = if (next == null) ImeAction.Done else ImeAction.Next),
                                keyboardActions = KeyboardActions(
                                    onNext = { focusId = next?.id },
                                    onDone = { focus.clearFocus() },
                                ),
                                shape = TileShape,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = colors.background,
                                    unfocusedContainerColor = colors.background,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    unfocusedLabelColor = colors.secondary,
                                ),
                            )
                            LaunchedEffect(focusId) {
                                if (focusId == step.id) {
                                    requester.requestFocus()
                                    focusId = null
                                }
                            }
                        }
                    }
                    if (clearing) Text("This will remove all steps from the task.", style = MaterialTheme.typography.bodyMedium)
                    if (remaining.isNotEmpty()) {
                        ActionLabel(
                            "Show more steps", modifier = Modifier.testTag("step_show_more"), enabled = !saving,
                            onClick = {
                                if (!expanded) {
                                    focus.clearFocus()
                                    val firstId = (steps.lastOrNull()?.id ?: -1) + 1
                                    steps = steps + remaining.mapIndexed { i, text -> DraftStep(firstId + i, text) }
                                    expanded = true
                                }
                            },
                        )
                    } else {
                        ActionLabel(
                            "Add step", modifier = Modifier.testTag("step_add"), enabled = !saving,
                            onClick = {
                                error = null
                                val empty = steps.firstOrNull { it.text.isBlank() }
                                if (empty != null) {
                                    focusId = empty.id
                                } else {
                                    val step = DraftStep((steps.lastOrNull()?.id ?: -1) + 1, "")
                                    steps = steps + step
                                    focusId = step.id
                                }
                            },
                        )
                    }
                }
                val issue = when {
                    tooLong -> StepError.TooLong.message
                    duplicate -> "This step is already on the list."
                    else -> error?.message
                }
                issue?.let {
                    Text(it, Modifier.testTag("step_save_error").semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium)
                }
                Row(
                    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    ActionLabel(if (onReject != null) "Discard draft" else "Cancel", onReject ?: onDismiss,
                        Modifier.testTag("step_cancel"), enabled = !saving)
                    ActionLabel(
                        when {
                            saving -> "Saving…"
                            clearing -> "Clear steps"
                            steps.size == 1 -> "Save step"
                            else -> "Save steps"
                        },
                        onClick = { focus.clearFocus(); submit() },
                        modifier = Modifier.testTag("step_save"), filled = true, enabled = !saving && ready,
                    )
                }
            }
        }
    }
}
