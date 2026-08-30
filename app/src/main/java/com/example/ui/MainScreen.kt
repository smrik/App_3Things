package com.example.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Task
import com.example.ui.components.ConfettiOverlay

// Custom Styling Constants removed, rely on MaterialTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: TaskViewModel,
    modifier: Modifier = Modifier
) {
    val focusTasks by viewModel.focusTasks.collectAsStateWithLifecycle()
    val backlogTasks by viewModel.backlogTasks.collectAsStateWithLifecycle()
    val confettiTrigger by viewModel.confettiTrigger.collectAsStateWithLifecycle()

    var showAddDialog by remember { mutableStateOf(false) }
    var targetSlotForNewTask by remember { mutableStateOf<Int?>(null) }
    var backlogInputText by remember { mutableStateOf("") }
    
    // Bottom Sheet / Expansion State for "Everything Else" Inbox
    var isBacklogExpanded by remember { mutableStateOf(true) }

    val focusManager = LocalFocusManager.current

    // Group focus tasks by slot ID
    val focusTaskMap = remember(focusTasks) {
        focusTasks.associateBy { it.focusSlot }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "3 THINGS",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 3.sp,
                                fontFamily = FontFamily.Monospace
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "strict priority focus",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Screen responsive body with peak width limiting for Tablets / Foldables
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 0.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top Content: 1. Weekly Tracker Ribbon
                Column(modifier = Modifier.fillMaxWidth()) {
                    WeeklyProgressRibbon(viewModel = viewModel)
                    
                    Spacer(modifier = Modifier.height(16.dp))

                    // Priority Headline
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "CORE FOCUS",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.5.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        
                        val completedFocusCount = focusTasks.count { it.isCompleted }
                        if (completedFocusCount > 0) {
                            TextButton(
                                onClick = { viewModel.archiveCompletedFocusTasks() },
                                modifier = Modifier.testTag("archive_button"),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Clear Completed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Core 2. The Rule of 3 Focus slots (Permanent 3 entries matrix)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        listOf(1, 2, 3).forEach { slotId ->
                            val task = focusTaskMap[slotId]
                            val slotAccentColor = MaterialTheme.colorScheme.primary
                            
                            val generatingTasks by viewModel.generatingTasks.collectAsStateWithLifecycle()
                            FocusSlotCard(
                                slotId = slotId,
                                task = task,
                                isGenerating = task?.id?.let { it in generatingTasks } ?: false,
                                onToggleComplete = { viewModel.toggleCompletion(it) },
                                onDemote = { viewModel.demoteTask(it) },
                                onMoveNextDay = { viewModel.moveToNextDay(it) },
                                onMoveUp = if (slotId > 1) { { viewModel.moveUp(it) } } else null,
                                onMoveDown = if (slotId < 3) { { viewModel.moveDown(it) } } else null,
                                onBreakDown = { viewModel.breakDownTask(it) },
                                onAddClick = {
                                    targetSlotForNewTask = slotId
                                    showAddDialog = true
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Bottom Content: 3. Everything Else Backlog Drawer
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    BacklogDrawerSection(
                        isExpanded = isBacklogExpanded,
                        onToggleExpand = { isBacklogExpanded = !isBacklogExpanded },
                        backlogTasks = backlogTasks,
                        inputText = backlogInputText,
                        onInputChange = { backlogInputText = it },
                        onAddTask = {
                            if (backlogInputText.isNotBlank()) {
                                viewModel.addTaskToBacklog(backlogInputText)
                                backlogInputText = ""
                                focusManager.clearFocus()
                            }
                        },
                        onPromoteTask = { task ->
                            val success = viewModel.promoteTask(task)
                            if (!success) {
                                // Handled gracefully, let UI know
                            }
                        },
                        onDeleteTask = { viewModel.deleteTask(it) },
                        activeFocusCount = focusTasks.size
                    )
                }
            }

            // Confetti Overlay Layer
            ConfettiOverlay(
                triggerCount = confettiTrigger,
                modifier = Modifier.matchParentSize()
            )
        }
    }

    // Modal popup to directly add priority task to a slot
    if (showAddDialog) {
        var newTaskTitle by remember { mutableStateOf("") }
        var newTaskNotes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = {
                showAddDialog = false
                targetSlotForNewTask = null
            },
            title = { Text("Set Slot $targetSlotForNewTask Priority") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTaskTitle,
                        onValueChange = { newTaskTitle = it },
                        placeholder = { Text("What is your core objective?") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_focus_input"),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    )
                    OutlinedTextField(
                        value = newTaskNotes,
                        onValueChange = { newTaskNotes = it },
                        placeholder = { Text("Notes or context (optional)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 80.dp),
                        maxLines = 5,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            val slot = targetSlotForNewTask
                            if (slot != null && newTaskTitle.isNotBlank()) {
                                viewModel.setFocusTaskTitleAtSlot(slot, newTaskTitle, newTaskNotes.takeIf { it.isNotBlank() })
                            }
                            showAddDialog = false
                            targetSlotForNewTask = null
                        })
                    )
                }
            },
            confirmButton = {
                Button(
                    modifier = Modifier.testTag("confirm_focus_add"),
                    onClick = {
                        val slot = targetSlotForNewTask
                        if (slot != null && newTaskTitle.isNotBlank()) {
                            viewModel.setFocusTaskTitleAtSlot(slot, newTaskTitle, newTaskNotes.takeIf { it.isNotBlank() })
                        }
                        showAddDialog = false
                        targetSlotForNewTask = null
                    }
                ) {
                    Text("Set Priority")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddDialog = false
                    targetSlotForNewTask = null
                }) {
                    Text("Cancel")
                }
            }
        )
    }
}

// 1. Weekly Tracker Ribbon Component
@Composable
fun WeeklyProgressRibbon(
    viewModel: TaskViewModel,
    modifier: Modifier = Modifier
) {
    val history = remember(viewModel.allTasks.collectAsStateWithLifecycle().value) {
        viewModel.getCalendarDays()
    }
    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = 14 - 3) // roughly center Today

    LazyRow(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .testTag("weekly_ribbon")
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(history) { dayState ->
            val isSelected = dayState.dateString == selectedDate
            
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { viewModel.selectDate(dayState.dateString) }
                    .background(if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else Color.Transparent)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (dayState.isToday) "Today" else dayState.dayLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (dayState.isToday || isSelected) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
                
                Spacer(modifier = Modifier.height(6.dp))
                
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                dayState.completedFocus >= 3 -> MaterialTheme.colorScheme.primary
                                dayState.completedFocus > 0 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                dayState.totalFocus > 0 -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                            }
                        )
                )
            }
        }
    }
}

// 2. The Rule of 3 Focus Slot Card
@Composable
fun FocusSlotCard(
    slotId: Int,
    task: Task?,
    isGenerating: Boolean,
    onToggleComplete: (Task) -> Unit,
    onDemote: (Task) -> Unit,
    onMoveNextDay: (Task) -> Unit,
    onMoveUp: ((Task) -> Unit)?,
    onMoveDown: ((Task) -> Unit)?,
    onBreakDown: (Task) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (task != null) {
        val subtasksList = remember(task.subtasks) {
            val list = mutableListOf<String>()
            try {
                val array = org.json.JSONArray(task.subtasks)
                for (i in 0 until array.length()) {
                    list.add(array.getString(i))
                }
            } catch (e: Exception) {
                // ignore
            }
            list
        }
        // Active focus task card representation
        Card(
            modifier = modifier
                .fillMaxWidth()
                .testTag("focus_slot_$slotId")
                .clickable { onToggleComplete(task) },
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(
                defaultElevation = 0.dp
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Focus slot branding layout
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.weight(1f)
                ) {
                    // Checkbox or priority circular indicator
                    IconButton(
                        onClick = { onToggleComplete(task) },
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("complete_checkbox_$slotId")
                    ) {
                        if (task.isCompleted) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Toggle completion",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Transparent)
                                    .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "PRIORITY $slotId",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium, letterSpacing = 1.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                            if (subtasksList.isEmpty() && !isGenerating && !task.isCompleted) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    onClick = { onBreakDown(task) },
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Star,
                                            contentDescription = "Break down task",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Break down",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Normal,
                                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f) else MaterialTheme.colorScheme.onSurface
                        )

                        if (!task.notes.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = task.notes,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                        
                        if (isGenerating) {
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(0.5f).height(2.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                            )
                        } else if (subtasksList.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            subtasksList.forEach { st ->
                                Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(bottom = 4.dp)) {
                                    Box(modifier = Modifier.padding(top = 6.dp).size(4.dp).clip(CircleShape).background(if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=0.3f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=0.6f)))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = st,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                        ),
                                        color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Interactive Management Menu
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onMoveUp != null || onMoveDown != null) {
                        Column(verticalArrangement = Arrangement.Center) {
                            if (onMoveUp != null) {
                                IconButton(onClick = { onMoveUp(task) }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Up", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (onMoveDown != null) {
                                IconButton(onClick = { onMoveDown(task) }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Down", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    IconButton(
                        onClick = { onMoveNextDay(task) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowForward,
                            contentDescription = "Move to Next Day",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { onDemote(task) },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("demote_task_$slotId")
                    ) {
                        Icon(
                            imageVector = Icons.Default.List,
                            contentDescription = "Move to Everything Else backlog",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    } else {
        // Unfilled inactive priority slot. Offers tactile action to select
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .testTag("empty_slot_$slotId")
                .clickable { onAddClick() },
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp, horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Register slot priority",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "DEFINE OBJECTIVE",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }
        }
    }
}

// 3. Backlog Everything Else Section Drawer
@Composable
fun BacklogDrawerSection(
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    backlogTasks: List<Task>,
    inputText: String,
    onInputChange: (String) -> Unit,
    onAddTask: () -> Unit,
    onPromoteTask: (Task) -> Unit,
    onDeleteTask: (Task) -> Unit,
    activeFocusCount: Int,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxSize()
            .testTag("backlog_section"),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.background
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // Header Toggle Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onToggleExpand() }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.List,
                        contentDescription = "Inbox backlog panel",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "EVERYTHING ELSE INBOX",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${backlogTasks.size}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                    contentDescription = "Toggle inbox backlog drawer",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(animationSpec = spring()) + fadeIn(),
                exit = shrinkVertically(animationSpec = spring()) + fadeOut(),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Spacer(modifier = Modifier.height(12.dp))

                    // Minimal Quick Add input row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = onInputChange,
                            placeholder = { Text("Log chore, idea, or future task...", fontSize = 14.sp) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(max = 56.dp)
                                .testTag("backlog_input_field"),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { onAddTask() })
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onAddTask,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("backlog_add_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Dumps to Everything Else list")
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Scrolled tasks lists
                    if (backlogTasks.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag("empty_backlog_state"),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.List,
                                contentDescription = "Cleared Backlog",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Inbox backlog is completely clear.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                            Text(
                                text = "Dumping thoughts here protects daily focus.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag("backlog_lazy_column"),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(backlogTasks, key = { it.id }) { task ->
                                BacklogItemRow(
                                    task = task,
                                    onPromote = { onPromoteTask(task) },
                                    onDelete = { onDeleteTask(task) },
                                    isFocusAtLimit = activeFocusCount >= 3
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// List Row inside Everything Else Backlog
@Composable
fun BacklogItemRow(
    task: Task,
    onPromote: () -> Unit,
    onDelete: () -> Unit,
    isFocusAtLimit: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("backlog_item_row_${task.id}"),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                // Focus slot promotion action
                IconButton(
                    onClick = onPromote,
                    enabled = !isFocusAtLimit,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("promote_task_${task.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Promote to Today's core three focus",
                        tint = if (isFocusAtLimit) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                               else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Delete item action
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("delete_backlog_task_${task.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remove task from backup backlog",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
