package com.example.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Task
import com.example.ui.components.ConfettiOverlay
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Editorial-Minimal Daily Focus Screen ("3 Things")
 * Polish pass:
 * 1. Compact header with real date & swipeable horizontal day strip with day numbers
 * 2. ONE expanded ranked list container filling vertical canvas with full-row tap targets
 * 3. 64dp peek bottom sheet with scrim overlay, swipe-down collapse, and task counter badge
 * 4. Micro-interaction celebration overlay on completing all 3 tasks
 * 5. High contrast >4.5:1, 200ms completion transitions, visible keyboard focus indicators
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: TaskViewModel,
    modifier: Modifier = Modifier
) {
    val focusTasks by viewModel.focusTasks.collectAsStateWithLifecycle()
    val backlogTasks by viewModel.backlogTasks.collectAsStateWithLifecycle()
    val confettiTrigger by viewModel.confettiTrigger.collectAsStateWithLifecycle()
    val yesterdayIncomplete by viewModel.yesterdayIncompleteTasks.collectAsStateWithLifecycle()
    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
    val requestedSlot by viewModel.requestedAddSlot.collectAsStateWithLifecycle()

    var editingSlotId by remember { mutableStateOf<Int?>(null) }
    var backlogInputText by remember { mutableStateOf("") }
    var isBacklogExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(requestedSlot) {
        val slot = requestedSlot
        if (slot != null && slot in 1..3) {
            editingSlotId = slot
            viewModel.setRequestedAddSlot(null)
        }
    }

    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.undoMessageEvent.collectLatest { message ->
            coroutineScope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.undoLastAction()
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
        }
    }

    val focusTaskMap = remember(focusTasks) {
        focusTasks.associateBy { it.focusSlot }
    }

    val completedFocusCount = focusTasks.count { it.isCompleted }

    var horizontalDragOffset by remember { mutableFloatStateOf(0f) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = EditorialCharcoal,
                    contentColor = EditorialBg,
                    actionColor = EditorialAccent,
                    shape = RoundedCornerShape(8.dp)
                )
            }
        },
        containerColor = EditorialBg
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 20.dp)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (horizontalDragOffset < -60f) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.selectNextDay()
                                } else if (horizontalDragOffset > 60f) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.selectPreviousDay()
                                }
                                horizontalDragOffset = 0f
                            },
                            onDragCancel = { horizontalDragOffset = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                horizontalDragOffset += dragAmount
                            }
                        )
                    },
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Compact Editorial Header (Eyebrow, Main Heading, Real Date)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp, bottom = 2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "3 THINGS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.5.sp,
                                color = EditorialMuted,
                                fontSize = 11.sp
                            )
                        )
                        if (completedFocusCount == 3) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = EditorialAccentSubtle,
                                border = BorderStroke(1.dp, EditorialAccent.copy(alpha = 0.25f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = EditorialSuccess,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "All 3 done",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = EditorialCharcoal
                                        )
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = if (selectedDate == viewModel.getCurrentDateString()) "Today" else formatDisplayDayName(selectedDate),
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = EditorialCharcoal
                        )
                    )

                    Text(
                        text = formatDisplayDate(selectedDate),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            color = EditorialMuted,
                            fontSize = 14.5.sp
                        )
                    )
                }

                // 2. Unboxed Horizontal Day Selector Strip with date numbers & swipe support
                WeeklyProgressRibbon(viewModel = viewModel)

                // Morning Ritual / Unfinished Tasks Banner
                AnimatedVisibility(
                    visible = yesterdayIncomplete.isNotEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = EditorialSurface,
                        border = BorderStroke(1.dp, EditorialBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Unfinished from yesterday",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = EditorialCharcoal
                                )
                                Text(
                                    text = "${yesterdayIncomplete.size} task(s) can be rolled over",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EditorialMuted
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.rolloverYesterdayTasks()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        "Roll Over",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = EditorialAccent
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.dismissRollover() },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Dismiss yesterday banner",
                                        tint = EditorialMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Priorities Section Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "TODAY'S PRIORITIES",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = EditorialMuted,
                                letterSpacing = 0.8.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "$completedFocusCount of 3 completed",
                            style = MaterialTheme.typography.labelSmall.copy(color = EditorialMuted)
                        )
                    }

                    if (completedFocusCount > 0) {
                        Text(
                            text = "Clear completed",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = EditorialAccent,
                                fontWeight = FontWeight.Medium
                            ),
                            modifier = Modifier
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.archiveCompletedFocusTasks()
                                }
                                .padding(vertical = 4.dp, horizontal = 2.dp)
                                .testTag("archive_button")
                        )
                    }
                }

                // 4. ONE Unified Seamless Ranked List (Continuous Screen Background, Inset Hairline Dividers)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("priorities_ranked_list")
                ) {
                    listOf(1, 2, 3).forEachIndexed { index, slotId ->
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 74.dp),
                                thickness = 1.dp,
                                color = EditorialBorder
                            )
                        }
                        val task = focusTaskMap[slotId]
                        FocusSlotRow(
                            slotId = slotId,
                            task = task,
                            isEditing = editingSlotId == slotId,
                            onStartEditing = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                editingSlotId = slotId
                            },
                            onSave = { title, notes ->
                                if (title.isNotBlank()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.setFocusTaskTitleAtSlot(slotId, title, notes)
                                }
                                editingSlotId = null
                            },
                            onCancelEditing = {
                                editingSlotId = null
                            },
                            onToggleComplete = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.toggleCompletion(it)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.height(72.dp))
            }

            // Scrim overlay behind expanded bottom sheet
            AnimatedVisibility(
                visible = isBacklogExpanded,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f))
                        .clickable { isBacklogExpanded = false }
                )
            }

            // 5. Bottom Sheet (Peek view ~64dp anchored near bottom, rendered above scrim)
            BacklogDrawerSection(
                isExpanded = isBacklogExpanded,
                onToggleExpand = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    isBacklogExpanded = !isBacklogExpanded
                },
                backlogTasks = backlogTasks,
                inputText = backlogInputText,
                onInputChange = { backlogInputText = it },
                onAddTask = {
                    if (backlogInputText.isNotBlank()) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.addTaskToBacklog(backlogInputText)
                        backlogInputText = ""
                        focusManager.clearFocus()
                    }
                },
                onPromoteTask = { task ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.promoteTask(task)
                },
                onDeleteTask = { task ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.deleteTask(task)
                },
                activeFocusCount = focusTasks.size,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp)
            )

            // Confetti celebration overlay
            ConfettiOverlay(
                triggerCount = confettiTrigger,
                modifier = Modifier.matchParentSize()
            )
        }
    }

}

// 1. Unboxed Horizontal Day Selector Strip with date numbers & active underline
@Composable
fun WeeklyProgressRibbon(
    viewModel: TaskViewModel,
    modifier: Modifier = Modifier
) {
    val allTasks by viewModel.allTasks.collectAsStateWithLifecycle()
    val history = remember(allTasks) {
        viewModel.getCalendarDays()
    }
    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (14 - 3).coerceAtLeast(0))

    val selectedIndex = remember(history, selectedDate) {
        history.indexOfFirst { it.dateString == selectedDate }
    }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex >= 0) {
            listState.animateScrollToItem((selectedIndex - 2).coerceAtLeast(0))
        }
    }

    LazyRow(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .testTag("weekly_ribbon")
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(history) { dayState ->
            val isSelected = dayState.dateString == selectedDate
            val dayNum = remember(dayState.dateString) {
                dayState.dateString.split("-").lastOrNull()?.toIntOrNull()?.toString() ?: ""
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { viewModel.selectDate(dayState.dateString) }
                    .padding(horizontal = 9.dp, vertical = 6.dp)
            ) {
                // Day label (e.g. "Today" or "Sun", "Mon")
                Text(
                    text = if (dayState.isToday) "Today" else dayState.dayLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = if (isSelected) 15.sp else 14.5.sp
                    ),
                    color = if (isSelected) EditorialCharcoal else EditorialMuted
                )

                Spacer(modifier = Modifier.height(2.dp))

                // Date number (e.g. "30", "31", "1")
                Text(
                    text = dayNum,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 13.sp
                    ),
                    color = if (isSelected) EditorialAccent else EditorialLightMuted
                )

                Spacer(modifier = Modifier.height(3.dp))

                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .width(20.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(EditorialAccent)
                    )
                } else if (dayState.completedFocus >= 3) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(EditorialSuccess)
                    )
                } else if (dayState.completedFocus > 0) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(EditorialAccent.copy(alpha = 0.45f))
                    )
                } else {
                    Spacer(modifier = Modifier.height(2.5.dp))
                }
            }
        }
    }
}

// 2. Focused Priority Row inside the unified ranked list with elegant inline editing
@Composable
fun FocusSlotRow(
    slotId: Int,
    task: Task?,
    isEditing: Boolean,
    onStartEditing: () -> Unit,
    onSave: (String, String?) -> Unit,
    onCancelEditing: () -> Unit,
    onToggleComplete: (Task) -> Unit,
    modifier: Modifier = Modifier
) {
    val isP1 = slotId == 1
    val rowPadding = if (isP1) {
        PaddingValues(horizontal = 0.dp, vertical = 20.dp)
    } else {
        PaddingValues(horizontal = 0.dp, vertical = 16.dp)
    }

    val titleStyle = if (isP1) {
        MaterialTheme.typography.titleLarge.copy(
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold
        )
    } else {
        MaterialTheme.typography.titleMedium.copy(
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium
        )
    }

    // 200ms animated color transitions for completion micro-interaction
    val isDone = task?.isCompleted == true
    val animatedTextColor by animateColorAsState(
        targetValue = if (isDone) EditorialMuted else EditorialCharcoal,
        animationSpec = tween(durationMillis = 200),
        label = "textColorAnimation"
    )
    val animatedCheckboxColor by animateColorAsState(
        targetValue = if (isDone) EditorialSuccess else Color.Transparent,
        animationSpec = tween(durationMillis = 200),
        label = "checkboxColorAnimation"
    )

    // Inline editing states
    var inputTitle by remember(task?.title, isEditing) { mutableStateOf(task?.title ?: "") }
    var inputNotes by remember(task?.notes, isEditing) { mutableStateOf(task?.notes ?: "") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isEditing) {
        if (isEditing) {
            focusRequester.requestFocus()
        }
    }

    fun submitEdit() {
        if (inputTitle.isNotBlank()) {
            onSave(inputTitle.trim(), inputNotes.trim().takeIf { it.isNotBlank() })
        } else {
            onCancelEditing()
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (isP1) 84.dp else 74.dp)
            .then(
                if (!isEditing) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple()
                    ) {
                        if (task != null) {
                            if (isDone) {
                                onToggleComplete(task)
                            } else {
                                onStartEditing()
                            }
                        } else {
                            onStartEditing()
                        }
                    }
                } else Modifier
            )
            .padding(rowPadding)
            .testTag(if (task != null) "focus_slot_$slotId" else "empty_slot_$slotId"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            // Visual Circular Checkbox (Hit area toggles task when not editing)
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = false, radius = 18.dp),
                        enabled = task != null && !isEditing
                    ) {
                        if (task != null) onToggleComplete(task)
                    }
                    .testTag("complete_checkbox_$slotId"),
                contentAlignment = Alignment.Center
            ) {
                if (isDone) {
                    Surface(
                        shape = CircleShape,
                        color = animatedCheckboxColor,
                        modifier = Modifier.size(22.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Completed",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .border(
                                1.5.dp,
                                if (isP1 && (task != null || isEditing)) EditorialAccent else EditorialBorder,
                                CircleShape
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Prominent restrained Rank Badge
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = when {
                    isP1 && !isDone -> EditorialAccent.copy(alpha = 0.12f)
                    else -> EditorialSurfaceSubtle
                },
                modifier = Modifier.size(if (isP1) 26.dp else 24.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "$slotId",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isP1) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = if (isP1) 12.5.sp else 11.5.sp
                        ),
                        color = when {
                            isP1 && !isDone -> EditorialAccent
                            isDone -> EditorialMuted
                            else -> EditorialCharcoal
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            // Task Content Area: Inline Editor vs Resting Display
            Column(modifier = Modifier.weight(1f)) {
                if (isEditing) {
                    // Inline Title Input
                    BasicTextField(
                        value = inputTitle,
                        onValueChange = { inputTitle = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .testTag("new_focus_input"),
                        textStyle = titleStyle.copy(color = EditorialCharcoal),
                        cursorBrush = SolidColor(EditorialAccent),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { submitEdit() }
                        ),
                        decorationBox = { innerTextField ->
                            Box {
                                if (inputTitle.isEmpty()) {
                                    Text(
                                        text = when (slotId) {
                                            1 -> "Add your top priority"
                                            2 -> "Add your second priority"
                                            else -> "Add your supporting priority"
                                        },
                                        style = titleStyle.copy(
                                            fontWeight = FontWeight.Normal,
                                            color = EditorialLightMuted
                                        )
                                    )
                                }
                                innerTextField()
                            }
                        }
                    )

                    // Optional Notes inline below title
                    Spacer(modifier = Modifier.height(4.dp))
                    BasicTextField(
                        value = inputNotes,
                        onValueChange = { inputNotes = it },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodySmall.copy(color = EditorialMuted),
                        cursorBrush = SolidColor(EditorialAccent),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { submitEdit() }
                        ),
                        decorationBox = { innerTextField ->
                            Box {
                                if (inputNotes.isEmpty()) {
                                    Text(
                                        text = "Add note (optional)...",
                                        style = MaterialTheme.typography.bodySmall.copy(color = EditorialLightMuted)
                                    )
                                }
                                innerTextField()
                            }
                        }
                    )
                } else {
                    if (task != null) {
                        Text(
                            text = task.title,
                            style = titleStyle.copy(
                                textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = animatedTextColor
                        )
                        if (!task.notes.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = task.notes,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = EditorialMuted
                            )
                        }
                    } else {
                        Text(
                            text = when (slotId) {
                                1 -> "Add your top priority"
                                2 -> "Add your second priority"
                                else -> "Add your supporting priority"
                            },
                            style = titleStyle.copy(
                                fontWeight = FontWeight.Normal,
                                color = EditorialLightMuted
                            )
                        )
                    }
                }
            }
        }

        // Inline Action Controls when editing
        if (isEditing) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(start = 8.dp)
            ) {
                // Done Pill Button
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = EditorialCharcoal,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { submitEdit() }
                        .testTag("confirm_focus_add")
                ) {
                    Text(
                        text = "Done",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = EditorialBg
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                // Cancel Button
                IconButton(
                    onClick = { onCancelEditing() },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancel editing",
                        tint = EditorialMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

// 3. Compact Bottom-Sheet Preview ("Everything Else" with ~64dp peek & expandable drawer)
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
    var verticalDragOffset by remember { mutableFloatStateOf(0f) }
    val draggableState = rememberDraggableState { delta ->
        verticalDragOffset += delta
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("backlog_section")
            .draggable(
                state = draggableState,
                orientation = Orientation.Vertical,
                onDragStopped = {
                    if (verticalDragOffset < -20f && !isExpanded) {
                        onToggleExpand()
                    } else if (verticalDragOffset > 20f && isExpanded) {
                        onToggleExpand()
                    }
                    verticalDragOffset = 0f
                }
            ),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        color = EditorialSurface,
        border = BorderStroke(1.dp, EditorialBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Subtle drag handle affordance
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(3.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(EditorialBorder)
                )
            }

            // Peek Header Row (~64dp total component height in peek view)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onToggleExpand() }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Everything Else",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Medium,
                            color = EditorialCharcoal,
                            fontSize = 14.sp
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))

                    // Count badge on peek view
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (backlogTasks.isNotEmpty()) EditorialAccentSubtle else EditorialSurfaceSubtle,
                        border = if (backlogTasks.isNotEmpty()) BorderStroke(1.dp, EditorialAccent.copy(alpha = 0.2f)) else null
                    ) {
                        Text(
                            text = "${backlogTasks.size}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            ),
                            color = if (backlogTasks.isNotEmpty()) EditorialAccent else EditorialMuted,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                        contentDescription = "Toggle everything else backlog",
                        tint = EditorialMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Expanded Drawer Content
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(animationSpec = spring()) + fadeIn(),
                exit = shrinkVertically(animationSpec = spring()) + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 340.dp)
                        .padding(bottom = 8.dp)
                ) {
                    Spacer(modifier = Modifier.height(4.dp))

                    // Single-line capture field: "Capture a task..."
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        placeholder = {
                            Text(
                                "Capture a task...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = EditorialLightMuted
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backlog_input_field"),
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = EditorialSurface,
                            unfocusedContainerColor = EditorialSurfaceSubtle,
                            focusedBorderColor = EditorialAccent,
                            unfocusedBorderColor = EditorialBorder
                        ),
                        trailingIcon = {
                            if (inputText.isNotBlank()) {
                                IconButton(
                                    onClick = onAddTask,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("backlog_add_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Save to inbox",
                                        tint = EditorialAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { onAddTask() })
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    if (backlogTasks.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(vertical = 16.dp)
                                .testTag("empty_backlog_state"),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Inbox is clear",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = EditorialMuted
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag("backlog_lazy_column"),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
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

// Backlog item row with promote and delete actions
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
        shape = RoundedCornerShape(6.dp),
        color = EditorialSurfaceSubtle,
        border = BorderStroke(1.dp, EditorialBorder)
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
                color = EditorialCharcoal,
                modifier = Modifier.weight(1f)
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isFocusAtLimit) {
                    Text(
                        text = "Focus",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = EditorialAccent
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onPromote() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("promote_task_${task.id}")
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("delete_backlog_task_${task.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remove task",
                        tint = EditorialMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

private fun formatDisplayDate(dateStr: String): String {
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val date = parser.parse(dateStr)
        val formatter = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault())
        if (date != null) formatter.format(date) else dateStr
    } catch (e: Exception) {
        dateStr
    }
}

private fun formatDisplayDayName(dateStr: String): String {
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val date = parser.parse(dateStr)
        val formatter = SimpleDateFormat("EEEE", Locale.getDefault())
        if (date != null) formatter.format(date) else dateStr
    } catch (e: Exception) {
        dateStr
    }
}


