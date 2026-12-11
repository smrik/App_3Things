package com.example.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Task
import com.example.ui.components.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun MainScreen(viewModel: TaskViewModel, dark: Boolean, onToggleTheme: () -> Unit, modifier: Modifier = Modifier) {
    val (date, focusTasks) = viewModel.dailyPriorities.collectAsStateWithLifecycle().value
    val inbox by viewModel.backlogTasks.collectAsStateWithLifecycle()
    val yesterday by viewModel.yesterdayIncompleteTasks.collectAsStateWithLifecycle()
    val generating by viewModel.generatingTasks.collectAsStateWithLifecycle()
    val today = currentLocalDate(viewModel)
    val days = remember(viewModel, today, Locale.getDefault()) { viewModel.getCalendarDays() }

    var inboxOpen by rememberSaveable { mutableStateOf(false) }
    var choosingSlot by rememberSaveable { mutableStateOf<Int?>(null) }
    var composeSlot by rememberSaveable { mutableStateOf<Int?>(null) }
    var composing by rememberSaveable { mutableStateOf(false) }
    var detailId by rememberSaveable { mutableStateOf<Int?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme

    fun openComposer(slot: Int? = null) {
        composeSlot = slot
        composing = true
    }
    fun closeInbox() {
        inboxOpen = false
        choosingSlot = null
    }
    BackHandler(enabled = inboxOpen && !composing) { closeInbox() }
    LaunchedEffect(viewModel) {
        viewModel.undoMessageEvent.collectLatest { message ->
            val result = snackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.undoLastAction()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(), containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        topBar = {
            PlannerTopRail(
                days = days, date = date, today = today, onSelect = viewModel::selectDate,
                inboxTitle = if (!inboxOpen) null else if (choosingSlot == null) "Inbox" else "Choose from inbox",
                dark = dark, onToggleTheme = onToggleTheme,
            )
        },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().background(colors.surfaceContainerLow).testTag("bottom_rail")
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                val label = if (inboxOpen) "PRIORITIES" else "INBOX · ${inbox.size}"
                RailButton(Modifier, primary = false, label = label, onClick = {
                    if (inboxOpen) closeInbox() else inboxOpen = true
                }) {
                    Text(label, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurface, maxLines = 1)
                }
                val captureLabel = choosingSlot?.let { "Create priority $it" } ?: "Quick capture"
                RailButton(Modifier.width(40.dp), primary = true, label = captureLabel, onClick = { openComposer(choosingSlot) }) {
                    Glyph(Mark.Add, Modifier.size(18.dp), colors.onPrimary)
                }
            }
        },
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                if (inboxOpen) {
                    Surface(color = colors.inverseSurface, contentColor = colors.inverseOnSurface, shape = TileShape) {
                        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(data.visuals.message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            data.visuals.actionLabel?.let { label ->
                                Text(label, Modifier.pressAction(onClick = data::performAction).padding(10.dp))
                            }
                        }
                    }
                }
            }
        },
    ) { insets ->
        val viewport = Modifier.fillMaxSize().padding(insets)
        if (inboxOpen) {
            Column(viewport.padding(horizontal = 16.dp, vertical = 12.dp)) {
                if (choosingSlot == null && yesterday.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Unfinished from yesterday · ${yesterday.size}", Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium)
                        ActionLabel("Roll over", viewModel::rolloverYesterdayTasks)
                        IconAction(Mark.Close, "Dismiss yesterday banner", viewModel::dismissRollover)
                    }
                }
                FullInbox(inbox, choosingSlot, focusTasks.size < 3, onPromote = { task ->
                    val slot = choosingSlot
                    scope.launch {
                        if (viewModel.promoteTask(task, slot)) {
                            if (slot != null) closeInbox()
                        } else {
                            snackbar.currentSnackbarData?.dismiss()
                            snackbar.showSnackbar("This task or priority is no longer available")
                        }
                    }
                }, onDelete = viewModel::deleteTask)
            }
        } else {
            Column(viewport.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 24.dp)) {
                Priorities(
                    tasks = focusTasks, onChoose = { slot ->
                        if (inbox.isEmpty()) openComposer(slot) else {
                            choosingSlot = slot
                            inboxOpen = true
                        }
                    },
                    onOpen = { detailId = it.id }, onComplete = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.toggleCompletion(it)
                    }, onDemote = viewModel::demoteTask,
                )
            }
        }
    }
    if (composing) {
        TaskComposer(slot = composeSlot, onDismiss = { composing = false }) { title, notes ->
            val slot = composeSlot
            composing = false
            if (slot == null) viewModel.addTaskToBacklog(title, notes)
            else scope.launch {
                val assigned = viewModel.addPriorityAtSlot(slot, title, notes)
                closeInbox()
                if (!assigned) {
                    inboxOpen = true
                    snackbar.showSnackbar("Priority $slot was filled. Saved to inbox.")
                }
            }
        }
    }
    focusTasks.firstOrNull { it.id == detailId }?.let { task ->
        TaskDetails(
            task, task.id in generating, { detailId = null },
            onBreakDown = { viewModel.breakDownTask(task) },
            onSubtask = { viewModel.toggleSubtask(task, it) },
            onUp = { viewModel.moveUp(task) }, onDown = { viewModel.moveDown(task) },
            onTomorrow = { detailId = null; viewModel.moveToNextDay(task) },
            onInbox = { detailId = null; viewModel.demoteTask(task) },
            onClearCompleted = { detailId = null; viewModel.archiveCompletedFocusTasks() },
        )
    }
}

@Composable
private fun currentLocalDate(viewModel: TaskViewModel): String {
    val context = LocalContext.current
    var today by remember(viewModel) { mutableStateOf(viewModel.getCurrentDateString()) }
    LifecycleResumeEffect(context, viewModel) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                today = viewModel.getCurrentDateString()
            }
        }
        val changes = IntentFilter(Intent.ACTION_DATE_CHANGED).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, changes, ContextCompat.RECEIVER_NOT_EXPORTED)
        today = viewModel.getCurrentDateString()
        onPauseOrDispose { context.unregisterReceiver(receiver) }
    }
    return today
}

@Composable
private fun PlannerTopRail(
    days: List<DayState>, date: String, today: String, onSelect: (String) -> Unit,
    inboxTitle: String?, dark: Boolean, onToggleTheme: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val todayIndex = days.indexOfFirst { it.dateString == today }
    val selectedIndex = days.indexOfFirst { it.dateString == date }
    val visibleIndex = if (selectedIndex >= 0) selectedIndex else todayIndex
    val pager = key(days.first().dateString) {
        rememberPagerState(initialPage = visibleIndex / 7) { days.size / 7 }
    }
    val scope = rememberCoroutineScope()
    val latestIndex by rememberUpdatedState(visibleIndex)
    LaunchedEffect(pager, pager.settledPage) {
        if (selectedIndex < 0) {
            onSelect(today)
        } else if (pager.settledPage != latestIndex / 7) {
            onSelect(days[pager.settledPage * 7 + latestIndex % 7].dateString)
        }
    }
    Column(
        Modifier.fillMaxWidth().background(colors.surfaceContainerLow).testTag("top_rail")
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val returnToToday = if (inboxTitle == null && date != today) Modifier.pressAction(label = "Return to today") {
                scope.launch {
                    pager.scrollToPage(todayIndex / 7)
                    onSelect(today)
                }
            } else Modifier
            Text(inboxTitle ?: "Today", Modifier.weight(1f).then(returnToToday),
                style = MaterialTheme.typography.titleLarge, color = colors.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (inboxTitle == null) {
                MicroLabel(days[visibleIndex].caption)
                Spacer(Modifier.width(12.dp))
            }
            Box(
                Modifier.size(28.dp).semantics {
                    contentDescription = if (dark) "Switch to light mode" else "Switch to dark mode"
                }.pressAction(onClick = onToggleTheme).background(colors.surface, TileShape),
                contentAlignment = Alignment.Center,
            ) { Glyph(if (dark) Mark.Sun else Mark.Moon, Modifier.size(16.dp)) }
        }
        if (inboxTitle == null) {
            HorizontalPager(
                pager, flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = tonalTween()),
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                    .testTag("weekly_ribbon"),
            ) { page ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (index in page * 7 until (page + 1) * 7) {
                        val day = days[index]
                        val active = day.dateString == date
                        val isToday = day.dateString == today
                        val fill = if (active) colors.primary else Color.Transparent
                        Box(
                            Modifier.weight(1f).semantics {
                                selected = active
                                contentDescription = day.dateString
                                if (isToday) stateDescription = "Today"
                            }
                                .pressAction(role = Role.Tab) { onSelect(day.dateString) }
                                .background(fill, TileShape),
                        ) {
                            if (isToday) {
                                Spacer(Modifier.matchParentSize().padding(2.dp).border(1.dp, colors.outline, TileShape))
                            }
                            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(day.weekday, style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp, lineHeight = 14.sp, maxLines = 1,
                                    color = if (active) colors.onPrimary else colors.onSurfaceVariant)
                                Text(day.number, style = MaterialTheme.typography.labelMedium,
                                    fontSize = 14.sp, lineHeight = 18.sp, letterSpacing = 0.sp,
                                    color = if (active) colors.onPrimary else colors.secondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FullInbox(tasks: List<Task>, choosingSlot: Int?, canPromote: Boolean, onPromote: (Task) -> Unit, onDelete: (Task) -> Unit) {
    val colors = MaterialTheme.colorScheme
    if (tasks.isEmpty()) {
        Row(Modifier.fillMaxWidth().height(44.dp).testTag("empty_backlog_state"),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Glyph(Mark.Inbox, Modifier.size(16.dp), colors.onSurfaceVariant)
            Text("Inbox is clear", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
    LazyColumn(Modifier.fillMaxWidth().clip(TileShape).testTag("backlog_lazy_column")) {
        itemsIndexed(tasks, key = { _, task -> task.id }) { index, task ->
            if (index > 0) HorizontalDivider(color = colors.outlineVariant)
            if (choosingSlot != null) {
                Row(Modifier.fillMaxWidth().height(48.dp).testTag("backlog_item_row_${task.id}")
                    .pressAction(label = "Choose for priority $choosingSlot") { onPromote(task) }
                    .background(colors.surface).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    InboxTaskTitle(task)
                }
            } else {
                SwipeTask(onLeft = { onDelete(task) }, leftLabel = "Delete") {
                    Row(
                        Modifier.fillMaxWidth().height(48.dp).background(colors.surface)
                            .testTag("backlog_item_row_${task.id}").padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        InboxTaskTitle(task, Modifier.weight(1f))
                        if (canPromote) IconAction(Mark.ArrowUp, "Promote to focus", { onPromote(task) },
                            Modifier.testTag("promote_task_${task.id}"))
                        IconAction(Mark.Close, "Remove task", { onDelete(task) }, Modifier.testTag("delete_backlog_task_${task.id}"))
                    }
                }
            }
        }
    }
}

@Composable
private fun InboxTaskTitle(task: Task, modifier: Modifier = Modifier) {
    Text(task.title, modifier, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null)
}
