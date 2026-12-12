package com.example.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PriorityProgress
import com.example.data.Task
import com.example.ui.components.*

@Composable
internal fun Priorities(
    tasks: List<Task>, onChoose: (Int) -> Unit, onOpen: (Task) -> Unit,
    onComplete: (Task) -> Unit, onDemote: (Task) -> Unit,
) {
    val progress = PriorityProgress(tasks)
    val colors = MaterialTheme.colorScheme

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        MicroLabel("PRIORITIES", Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(progress.total) { index ->
                val fill by animateFloatAsState(if (index < progress.done) 1f else 0f, tonalTween(), label = "Done tick")
                Spacer(Modifier.size(12.dp, 2.dp).testTag("progress_tick")
                    .background(lerp(colors.outlineVariant, colors.primary, fill)))
            }
        }
        Spacer(Modifier.width(8.dp))
        MicroLabel(progress.label)
    }
    Spacer(Modifier.height(8.dp))
    Column(Modifier.fillMaxWidth().clip(TileShape).background(colors.surface).testTag("priority_card")) {
        for (slot in 1..3) {
            val task = progress.slots[slot]
            Box(Modifier.fillMaxWidth().height(56.dp).clipToBounds()) {
                if (task == null) {
                    PriorityRow(slot, null, onOpen = { onChoose(slot) })
                } else {
                    key(task.id) {
                        SwipeTask(
                            onLeft = { onDemote(task) }, leftLabel = "To inbox",
                            onRight = { onComplete(task) }, rightLabel = if (task.isCompleted) "Reopen" else "Complete",
                        ) {
                            PriorityRow(slot, task, onOpen = { onOpen(task) }, onCheck = { onComplete(task) })
                        }
                    }
                }
                if (slot > 1) HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)
            }
        }
    }
}

@Composable
private fun PriorityRow(slot: Int, task: Task?, onOpen: () -> Unit, onCheck: () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    val checked = task?.isCompleted == true
    val label = if (task == null) "Choose from inbox for priority $slot" else "Open priority $slot details"
    Row(
        Modifier.fillMaxSize().testTag(if (task == null) "empty_slot_$slot" else "focus_slot_$slot")
            .then(if (task == null) Modifier.semantics { contentDescription = "Set priority $slot" } else Modifier)
            .pressAction(label = label, onClick = onOpen).background(colors.surface).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "0$slot", Modifier.width(20.dp), style = MaterialTheme.typography.labelMedium,
            letterSpacing = 0.sp, color = colors.onSurfaceVariant, maxLines = 1,
        )
        Text(
            task?.title ?: "Choose from inbox", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
            color = if (task == null || checked) colors.onSurfaceVariant else colors.onSurface,
            textDecoration = if (checked) TextDecoration.LineThrough else null,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (task == null) {
            Glyph(Mark.Add, Modifier.size(16.dp), colors.onSurfaceVariant)
        } else {
            Box(
                Modifier.testTag("complete_checkbox_$slot")
                    .semantics {
                        contentDescription = if (checked) "Reopen ${task.title}" else "Complete ${task.title}"
                        toggleableState = ToggleableState(checked)
                    }
                    .pressAction(role = Role.Checkbox, onClick = onCheck),
            ) { TaskCheck(checked) }
        }
    }
}

@Composable
internal fun TaskCheck(checked: Boolean) {
    val colors = MaterialTheme.colorScheme
    val fill = if (checked) colors.primary else colors.surface
    Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 1.5.dp.toPx()
            val radius = 2.dp.toPx()
            drawRoundRect(fill, cornerRadius = CornerRadius(radius))
            drawRoundRect(
                colors.primary, topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(size.width - stroke, size.height - stroke),
                cornerRadius = CornerRadius(radius - stroke / 2), style = Stroke(stroke),
            )
        }
        if (checked) Glyph(Mark.Check, Modifier.size(13.dp), colors.onPrimary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeTask(
    onLeft: () -> Unit, leftLabel: String,
    onRight: (() -> Unit)? = null, rightLabel: String = "",
    content: @Composable RowScope.() -> Unit,
) {
    val left by rememberUpdatedState(onLeft)
    val right by rememberUpdatedState(onRight)
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        when (value) {
            SwipeToDismissBoxValue.StartToEnd -> right?.invoke()
            SwipeToDismissBoxValue.EndToStart -> left()
            SwipeToDismissBoxValue.Settled -> Unit
        }
        false
    })
    SwipeToDismissBox(
        state, enableDismissFromStartToEnd = onRight != null,
        backgroundContent = {
            if (state.dismissDirection == SwipeToDismissBoxValue.Settled) return@SwipeToDismissBox
            val toRight = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary).padding(horizontal = 16.dp),
                contentAlignment = if (toRight) Alignment.CenterStart else Alignment.CenterEnd) {
                Text(if (toRight) rightLabel else leftLabel, color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelMedium)
            }
        },
        content = content,
    )
}
