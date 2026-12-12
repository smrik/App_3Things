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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.assistant.PhoneAssistant
import com.example.data.Task
import com.example.data.localDay
import com.example.ui.components.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale

private enum class InboxPanel { Menu, History, Reminders, Models, Assistant }

@Composable
internal fun MainScreen(
    viewModel: TaskViewModel, dark: Boolean, onToggleTheme: () -> Unit, modifier: Modifier = Modifier,
    todayRequested: Boolean = false, onTodayShown: () -> Unit = {},
    sharedText: String? = null, onShareConsumed: () -> Unit = {},
    assistant: PhoneAssistant = viewModel.assistant,
) {
    val phone by assistant.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(assistant) {
        val watch = viewModel.watchPhone(assistant)
        onPauseOrDispose { watch.cancel() }
    }
    val (date, focusTasks) = viewModel.dailyPriorities.collectAsStateWithLifecycle().value
    val inbox by viewModel.backlogTasks.collectAsStateWithLifecycle()
    val today = currentLocalDate(viewModel)
    val days = remember(viewModel, today, Locale.getDefault()) { viewModel.getCalendarDays() }

    var inboxOpen by rememberSaveable { mutableStateOf(false) }
    var panel by rememberSaveable { mutableStateOf<InboxPanel?>(null) }
    var planDay by rememberSaveable { mutableStateOf<String?>(null) }
    var choosingSlot by rememberSaveable { mutableStateOf<Int?>(null) }
    var composeSlot by rememberSaveable { mutableStateOf<Int?>(null) }
    var composing by rememberSaveable { mutableStateOf(false) }
    var detailId by rememberSaveable { mutableStateOf<Int?>(null) }
    var request by rememberSaveable { mutableStateOf<StepRequest?>(null) }
    var replaceId by rememberSaveable { mutableStateOf<Int?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme

    val capture by viewModel.capture.collectAsStateWithLifecycle()
    // Queue incoming intents until the active dialog (including a download) closes.
    val canInterrupt = !composing && planDay == null && detailId == null && replaceId == null &&
        (panel == null || panel == InboxPanel.History)
    val sharing = sharedText != null && canInterrupt
    if (sharing || composing) {
        val slot = if (sharing) null else composeSlot
        fun closeCapture() {
            if (sharing) onShareConsumed() else composing = false
            viewModel.resetCapture()
        }
        TaskComposer(
            status = capture, slot = slot, initialShare = if (sharing) sharedText else null,
            onDismiss = ::closeCapture, onSave = { viewModel.saveCapture(it, slot) },
        )
        LaunchedEffect(capture) {
            if (capture == CaptureState.Saved || capture == CaptureState.Queued) {
                val queued = capture == CaptureState.Queued
                closeCapture()
                if (slot != null) {
                    choosingSlot = null
                    inboxOpen = queued
                    if (inboxOpen) scope.launch { snackbar.showSnackbar("Priority $slot was filled. Saved to inbox.") }
                }
            }
        }
    }
    // A widget or reminder tap must not discard an edit, or change its target day.
    if (todayRequested && sharedText == null && canInterrupt) {
        LaunchedEffect(Unit) {
            viewModel.selectDate(today)
            panel = null
            inboxOpen = false
            choosingSlot = null
            onTodayShown()
        }
    }
    if (panel == InboxPanel.History) {
        val completed by viewModel.completedTasks.collectAsStateWithLifecycle()
        HistoryScreen(completed, today, { panel = null }, modifier)
        return
    }

    fun openComposer(slot: Int? = null) {
        composeSlot = slot
        composing = true
    }
    fun closeInbox() {
        inboxOpen = false
        choosingSlot = null
    }
    BackHandler(enabled = inboxOpen && !composing && panel == null) { closeInbox() }
    LaunchedEffect(viewModel) {
        viewModel.undoMessageEvent.collectLatest { action ->
            val result = snackbar.showSnackbar(action.message, actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.undo(action)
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
                onMenu = if (inboxOpen && choosingSlot == null) ({ panel = InboxPanel.Menu }) else null,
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
                Surface(color = colors.inverseSurface, contentColor = colors.inverseOnSurface, shape = TileShape) {
                    Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(data.visuals.message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        data.visuals.actionLabel?.let { label ->
                            Text(label, Modifier.pressAction(onClick = data::performAction).padding(10.dp))
                        }
                    }
                }
            }
        },
    ) { insets ->
        val viewport = Modifier.fillMaxSize().padding(insets)
        if (inboxOpen) {
            Column(viewport.padding(horizontal = 16.dp, vertical = 12.dp)) {
                if (choosingSlot == null && inbox.isNotEmpty() && focusTasks.size < 3) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        MicroLabel(if (date == today) "TODAY" else date)
                        ActionLabel("Help me choose", { planDay = date }, Modifier.testTag("plan_open"))
                    }
                }
                FullInbox(inbox, choosingSlot, today, onPromote = { task ->
                    val slot = choosingSlot
                    if (slot == null && focusTasks.size >= 3) {
                        replaceId = task.id
                        return@FullInbox
                    }
                    scope.launch {
                        if (viewModel.promoteTask(task, slot)) {
                            if (slot != null) closeInbox()
                        } else {
                            snackbar.currentSnackbarData?.dismiss()
                            snackbar.showSnackbar("This task or priority is no longer available")
                        }
                    }
                }, onDelete = viewModel::deleteTask, onOpen = { detailId = it.id })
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
    inbox.firstOrNull { it.id == replaceId }?.let { task ->
        ReplacePriority(task, focusTasks, { replaceId = null }) { occupant ->
            replaceId = null
            scope.launch {
                if (viewModel.replacePriority(task, occupant)) closeInbox()
                else snackbar.showSnackbar("This task or priority is no longer available")
            }
        }
    }
    planDay?.let { day ->
        ChoosePlan(inbox, focusTasks, day, today, onDismiss = { planDay = null }) { proposed ->
            viewModel.applyPlan(day, proposed).also { if (it) closeInbox() }
        }
    }
    when (panel) {
        InboxPanel.Menu -> InboxMenu(onDismiss = { panel = null }, onOpen = { panel = it })
        InboxPanel.Assistant -> AssistantDialog(
            state = phone,
            onConnect = { invite, steps, notes -> viewModel.phoneAction { assistant.connect(invite, steps, notes) } },
            onRefresh = { viewModel.phoneAction { assistant.refresh() } },
            onDisconnect = { viewModel.phoneAction { assistant.disconnect() } },
            onDismiss = { panel = null },
        )
        InboxPanel.Reminders -> com.example.ReminderDialog { panel = null }
        InboxPanel.Models -> ModelDialog(viewModel.coach.store) {
            panel = null
            scope.launch { viewModel.coach.release() }
        }
        else -> Unit
    }
    if (inboxOpen && request == null) inbox.firstOrNull { it.id == detailId }?.let { task ->
        val draft = phone.draftFor(task)
        InboxDetails(task, onDismiss = { detailId = null }, onReview = draft?.let {
            { request = StepRequest(task, StepMode.Assistant, it) }
        }, onDelete = {
            detailId = null
            viewModel.deleteTask(task)
        }) { viewModel.setDeadline(task, it) }
    }
    val review = request
    val current = focusTasks.firstOrNull { it.id == detailId }
    if (review != null) {
        ReviewSteps(review, viewModel.coach, onDismiss = { request = null }, onReject = {
            request = null
            review.draftId?.let { id -> viewModel.phoneAction { assistant.dismiss(id) } }
        }) { snapshot, steps ->
            // A revoked or replaced draft must not be approved from a restored dialog.
            val id = review.draftId
            if (id != null && assistant.state.value.draftFor(snapshot)?.id != id) false
            else viewModel.saveSteps(snapshot, steps)
        }
    } else if (!inboxOpen && current != null) {
        val task = current
        val draft = phone.draftFor(task)
        TaskDetails(
            task, { detailId = null }, onEdit = { mode ->
                request = StepRequest(task, mode, draft.takeIf { mode == StepMode.Assistant })
            },
            hasDraft = draft != null,
            onSubtask = { viewModel.toggleSubtask(task, it) },
            onUp = { viewModel.moveUp(task) }, onDown = { viewModel.moveDown(task) },
            onTomorrow = { detailId = null; viewModel.moveToNextDay(task) },
            onInbox = { detailId = null; viewModel.demoteTask(task) },
            onDeadline = { viewModel.setDeadline(task, it) },
            onClearCompleted = { detailId = null; viewModel.archiveCompletedFocusTasks() },
        )
    } else if (detailId != null && !inboxOpen) {
        // Recovery or a date change removed the detail row. Release queued share and navigation intents.
        LaunchedEffect(detailId) { detailId = null }
    }
}

@Composable
private fun currentLocalDate(viewModel: TaskViewModel): String {
    val context = LocalContext.current
    var today by remember(viewModel) { mutableStateOf(localDay()) }
    LifecycleResumeEffect(context, viewModel) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                today = viewModel.refreshLocalDate()
            }
        }
        val changes = IntentFilter(Intent.ACTION_DATE_CHANGED).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, changes, ContextCompat.RECEIVER_NOT_EXPORTED)
        today = viewModel.refreshLocalDate()
        onPauseOrDispose { context.unregisterReceiver(receiver) }
    }
    return today
}

@Composable
private fun PlannerTopRail(
    days: List<DayState>, date: String, today: String, onSelect: (String) -> Unit,
    inboxTitle: String?, dark: Boolean, onToggleTheme: () -> Unit,
    onMenu: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val todayIndex = days.indexOfFirst { it.dateString == today }
    val selectedIndex = days.indexOfFirst { it.dateString == date }
    val visibleIndex = if (selectedIndex >= 0) selectedIndex else todayIndex
    val pager = key(days.first().dateString) {
        rememberPagerState(initialPage = visibleIndex / 7) { days.size / 7 }
    }
    val scope = rememberCoroutineScope()
    LaunchedEffect(visibleIndex) {
        if (pager.settledPage != visibleIndex / 7) pager.scrollToPage(visibleIndex / 7)
    }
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
                Box(
                    Modifier.size(28.dp).semantics {
                        contentDescription = if (dark) "Switch to light mode" else "Switch to dark mode"
                    }.pressAction(onClick = onToggleTheme).background(colors.surface, TileShape),
                    contentAlignment = Alignment.Center,
                ) { Glyph(if (dark) Mark.Sun else Mark.Moon, Modifier.size(16.dp)) }
            } else if (onMenu != null) {
                ActionLabel("Menu", onMenu, Modifier.testTag("inbox_menu"))
            }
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
private fun InboxMenu(onDismiss: () -> Unit, onOpen: (InboxPanel) -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        modifier = Modifier.width(plannerDialogWidth()),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        shape = TileShape,
        containerColor = colors.surface,
        textContentColor = colors.onSurface,
        onDismissRequest = onDismiss,
        title = { MicroLabel("INBOX MENU", color = colors.secondary) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                MenuAction("History") { onOpen(InboxPanel.History) }
                MenuAction("Reminders") { onOpen(InboxPanel.Reminders) }
                MenuAction("On-device models") { onOpen(InboxPanel.Models) }
                MenuAction("ChatGPT") { onOpen(InboxPanel.Assistant) }
            }
        },
        confirmButton = { ActionLabel("Close", onDismiss) },
    )
}

@Composable
private fun MenuAction(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).pressAction(onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun FullInbox(tasks: List<Task>, choosingSlot: Int?, today: String, onPromote: (Task) -> Unit, onDelete: (Task) -> Unit, onOpen: (Task) -> Unit) {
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
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("backlog_item_row_${task.id}")
                    .pressAction(label = "Choose for priority $choosingSlot") { onPromote(task) }
                    .background(colors.surface).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    InboxTaskTitle(task, today)
                }
            } else {
                SwipeTask(onLeft = { onDelete(task) }, leftLabel = "Delete") {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).background(colors.surface)
                            .testTag("backlog_item_row_${task.id}").padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        InboxTaskTitle(task, today, Modifier.weight(1f).heightIn(min = 48.dp).pressAction { onOpen(task) })
                        ActionLabel(
                            "Plan", { onPromote(task) },
                            Modifier.heightIn(min = 48.dp).testTag("promote_task_${task.id}")
                                .semantics { contentDescription = "Plan ${task.title}" },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InboxTaskTitle(task: Task, today: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.Center) {
        Text(task.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        task.deadline?.let { MicroLabel(if (it == today) "DUE TODAY" else "DUE $it", color = MaterialTheme.colorScheme.secondary) }
    }
}
