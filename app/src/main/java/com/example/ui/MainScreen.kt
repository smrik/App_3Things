package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Task
import com.example.ui.theme.Metadata
import kotlinx.coroutines.flow.collectLatest
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Locale

private enum class Sheet { Inbox, Capture, Priority }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: TaskViewModel, dark: Boolean, onToggleTheme: () -> Unit, modifier: Modifier = Modifier) {
    val focus by viewModel.focusTasks.collectAsStateWithLifecycle()
    val backlog by viewModel.backlogTasks.collectAsStateWithLifecycle()
    val all by viewModel.allTasks.collectAsStateWithLifecycle()
    val date by viewModel.selectedDate.collectAsStateWithLifecycle()
    val yesterday by viewModel.yesterdayIncompleteTasks.collectAsStateWithLifecycle()
    val generating by viewModel.generatingTasks.collectAsStateWithLifecycle()
    val days = remember(all, date) { viewModel.getCalendarDays() }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    var target by rememberSaveable { mutableStateOf<Int?>(null) }
    val snacks = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.undoMessageEvent.collectLatest { message ->
            if (snacks.showSnackbar(message, "Undo", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed)
                viewModel.undoLastAction()
        }
    }
    val colors = MaterialTheme.colorScheme
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snacks) },
        topBar = { DateRail(days, date, viewModel::selectDate, dark, onToggleTheme) },
        bottomBar = {
            Box(Modifier.fillMaxWidth().background(colors.surfaceContainerLow).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                TextButton(onClick = { target = null; sheet = Sheet.Inbox }, modifier = Modifier.align(Alignment.Center),
                    shape = MaterialTheme.shapes.small, colors = ButtonDefaults.textButtonColors(containerColor = colors.primary, contentColor = colors.onPrimary)) {
                    Text("INBOX", Modifier.padding(horizontal = 8.dp), style = Metadata)
                }
                IconButton(onClick = { sheet = Sheet.Capture }, modifier = Modifier.align(Alignment.CenterEnd).background(colors.surface, MaterialTheme.shapes.small).semantics { contentDescription = "Quick capture" }) {
                    Text("+", fontSize = 23.sp)
                }
            }
        }
    ) { insets ->
        Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 32.dp)) {
                if (yesterday.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().background(colors.surface).padding(12.dp)) {
                        Text("Unfinished from yesterday", style = MaterialTheme.typography.bodyMedium)
                        Row {
                            TextButton(onClick = viewModel::rolloverYesterdayTasks) { Text("Roll over") }
                            TextButton(onClick = viewModel::dismissRollover) { Text("Dismiss") }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                val done = focus.count { it.isCompleted }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Meta("PRIORITIES")
                    if (done > 0) {
                        TextButton(onClick = viewModel::archiveCompletedFocusTasks, modifier = Modifier.testTag("archive_button")) {
                            Text("Clear completed")
                        }
                    }
                    Meta("$done / 3 DONE")
                }
                Spacer(Modifier.height(8.dp))
                Column(Modifier.fillMaxWidth().background(colors.surface).padding(horizontal = 16.dp)) {
                    for (slot in 1..3) {
                        if (slot > 1) HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)
                        val task = focus.find { it.focusSlot == slot }
                        key(slot, task?.id) {
                            PriorityRow(slot, task, task?.id in generating, viewModel) {
                                target = slot
                                sheet = if (backlog.isEmpty()) Sheet.Priority else Sheet.Inbox
                            }
                        }
                    }
                }
            }
        }
    }
    val current = sheet ?: return
    ModalBottomSheet(onDismissRequest = { sheet = null }, shape = RectangleShape, containerColor = colors.surface,
        dragHandle = { Box(Modifier.padding(12.dp).size(32.dp, 3.dp).background(colors.onSurfaceVariant)) }) {
        var title by rememberSaveable(current) { mutableStateOf("") }
        var notes by rememberSaveable(current) { mutableStateOf("") }
        val submit = {
            if (title.isNotBlank()) {
                if (current == Sheet.Priority) viewModel.setFocusTaskTitleAtSlot(target ?: 1, title.trim(), notes.trim().ifEmpty { null })
                else viewModel.addTaskToBacklog(title.trim())
                title = ""
                if (current != Sheet.Inbox) sheet = null
            }
        }
        LazyColumn(Modifier.fillMaxWidth().imePadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
            item {
                Text(when(current) { Sheet.Inbox -> "Inbox"; Sheet.Capture -> "Quick capture"; Sheet.Priority -> "Priority ${target ?: 1}" }, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                TextField(title, { title = it }, Modifier.fillMaxWidth().testTag(if (current == Sheet.Priority) "new_focus_input" else "backlog_input_field"),
                    singleLine = true, placeholder = { Text("Task title") }, colors = fieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { submit() }))
                if (current == Sheet.Priority) {
                    Spacer(Modifier.height(8.dp))
                    TextField(notes, { notes = it }, Modifier.fillMaxWidth(), placeholder = { Text("Notes (optional)") }, colors = fieldColors())
                }
                Row {
                    TextButton(onClick = submit, enabled = title.isNotBlank(), modifier = Modifier.testTag("confirm_focus_add")) { Text("Add task") }
                    if (current == Sheet.Inbox && target != null) TextButton(onClick = { sheet = Sheet.Priority }) { Text("New priority") }
                }
                if (current == Sheet.Inbox && backlog.isEmpty()) Text("Inbox is clear", style = MaterialTheme.typography.bodyMedium)
            }
            if (current == Sheet.Inbox) items(backlog, key = { it.id }) { task ->
                InboxRow(task, focus.size < 3, onPick = {
                    if (viewModel.promoteTask(task, target)) sheet = null
                }, onDelete = { viewModel.deleteTask(task) })
            }
        }
    }
}

@Composable
private fun fieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.background, unfocusedContainerColor = MaterialTheme.colorScheme.background,
    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent, unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent
)

@Composable
private fun Meta(value: String) = Text(value, style = Metadata, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun DateRail(days: List<DayState>, date: String, onSelect: (String) -> Unit, dark: Boolean, onToggleTheme: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val locale = Locale.getDefault()
    val parsed = remember(date, locale) { SimpleDateFormat("yyyy-MM-dd", locale).parse(date)!! }
    val index = days.indexOfFirst { it.dateString == date }
    val today = days.indexOfFirst { it.isToday }
    val title = when (index) {
        today -> "Today"
        today + 1 -> "Tomorrow"
        else -> SimpleDateFormat("EEEE", locale).format(parsed)
    }
    Column(Modifier.fillMaxWidth().background(colors.surfaceContainerLow).statusBarsPadding().padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
            Meta(SimpleDateFormat("EEE · dd MMM", locale).format(parsed).uppercase(locale))
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = onToggleTheme, modifier = Modifier.semantics {
                contentDescription = if (dark) "Switch to light mode" else "Switch to dark mode"
            }) {
                Text(if (dark) "LIGHT" else "DARK", style = Metadata)
            }
        }
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints {
            val width = (maxWidth / 7).coerceAtLeast(48.dp)
            val state = rememberLazyListState(initialFirstVisibleItemIndex = (index - 3).coerceAtLeast(0))
            LaunchedEffect(index) { state.animateScrollToItem((index - 3).coerceAtLeast(0)) }
            LazyRow(state = state, modifier = Modifier.testTag("weekly_ribbon")) {
                items(days, key = { it.dateString }) { day ->
                    val selected = day.dateString == date
                    Column(Modifier.width(width).heightIn(min = 56.dp)
                        .background(if (selected) colors.surfaceVariant else colors.surfaceContainerLow)
                        .selectable(selected, role = Role.Tab, onClick = { onSelect(day.dateString) })
                        .semantics { contentDescription = "${day.dateString}, ${day.completedFocus} completed" },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Meta(day.dayLabel.uppercase(locale))
                        Text(day.dateString.takeLast(2), style = Metadata.copy(fontSize = 16.sp, lineHeight = 24.sp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PriorityRow(slot: Int, task: Task?, generating: Boolean, vm: TaskViewModel, onPick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    if (task == null) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("empty_slot_$slot").clickable(onClick = onPick)
            .semantics { contentDescription = "Set priority $slot" }, verticalAlignment = Alignment.CenterVertically) {
            Rank(slot)
            Text("Choose from inbox", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
            Text("+")
        }
        return
    }
    var menu by remember { mutableStateOf(false) }
    val subtasks = remember(task.subtasks) {
        runCatching { val array = JSONArray(task.subtasks); List(array.length()) { array.getString(it) } }.getOrDefault(emptyList())
    }
    val swipe = rememberSwipeToDismissBoxState(confirmValueChange = { direction ->
        when (direction) {
            SwipeToDismissBoxValue.StartToEnd -> vm.toggleCompletion(task)
            SwipeToDismissBoxValue.EndToStart -> vm.demoteTask(task)
            else -> Unit
        }
        false
    })
    SwipeToDismissBox(state = swipe, backgroundContent = {
        val complete = swipe.dismissDirection == SwipeToDismissBoxValue.StartToEnd
        Box(Modifier.fillMaxSize().background(colors.surfaceVariant), contentAlignment = if (complete) Alignment.CenterStart else Alignment.CenterEnd) {
            Meta(if (complete) "TOGGLE COMPLETE" else "TO INBOX")
        }
    }) {
        Column(Modifier.background(colors.surface)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Rank(slot)
                Box(Modifier.weight(1f)) {
                    Text(task.title, Modifier.fillMaxWidth().clickable(onClickLabel = "Task actions") { menu = true }.padding(vertical = 12.dp),
                        style = MaterialTheme.typography.bodyLarge, color = if (task.isCompleted) colors.onSurfaceVariant else colors.onSurface,
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null)
                    DropdownMenu(menu, { menu = false }, containerColor = colors.surface) {
                        if (subtasks.isEmpty() && !generating && !task.isCompleted) Action("Break down") { menu = false; vm.breakDownTask(task) }
                        if (slot > 1) Action("Move up") { menu = false; vm.moveUp(task) }
                        if (slot < 3) Action("Move down") { menu = false; vm.moveDown(task) }
                        Action("Move to next day") { menu = false; vm.moveToNextDay(task) }
                        Action("Move to inbox") { menu = false; vm.demoteTask(task) }
                    }
                }
                val fill by animateColorAsState(if (task.isCompleted) colors.primary else colors.background, tween(200))
                Box(Modifier.size(48.dp).testTag("complete_checkbox_$slot")
                    .toggleable(task.isCompleted, role = Role.Checkbox) { vm.toggleCompletion(task) }
                    .semantics { contentDescription = task.title }, contentAlignment = Alignment.CenterEnd) {
                    Box(Modifier.size(20.dp).background(fill).border(1.5.dp, if (task.isCompleted) colors.primary else colors.onSurfaceVariant), contentAlignment = Alignment.Center) {
                        if (task.isCompleted) Text("✓", style = Metadata, color = colors.onPrimary)
                    }
                }
            }
            task.notes?.takeIf { it.isNotBlank() }?.let { Text(it, Modifier.padding(start = 36.dp, bottom = 8.dp), style = MaterialTheme.typography.bodyMedium) }
            if (generating) LinearProgressIndicator(Modifier.fillMaxWidth())
            subtasks.forEach { step ->
                Text(step, Modifier.fillMaxWidth().clickable { vm.toggleSubtask(task, step) }.padding(start = 36.dp, top = 8.dp, bottom = 8.dp),
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Rank(slot: Int) {
    Box(Modifier.width(36.dp)) { Meta(slot.toString().padStart(2, '0')) }
}

@Composable
private fun Action(label: String, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(label) }, onClick = onClick)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InboxRow(task: Task, canPick: Boolean, onPick: () -> Unit, onDelete: () -> Unit) {
    val swipe = rememberSwipeToDismissBoxState(confirmValueChange = {
        if (it == SwipeToDismissBoxValue.EndToStart) onDelete()
        false
    })
    SwipeToDismissBox(swipe, enableDismissFromStartToEnd = false, backgroundContent = {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) { Meta("REMOVE") }
    }) {
        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface), verticalAlignment = Alignment.CenterVertically) {
            Text(task.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onPick, enabled = canPick) { Text("Focus") }
            IconButton(onClick = onDelete, modifier = Modifier.semantics { contentDescription = "Remove ${task.title}" }) { Text("×") }
        }
    }
}
