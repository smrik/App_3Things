package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.Task
import com.example.data.plannerDateFormat
import com.example.ui.components.*
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@Composable
internal fun HistoryScreen(
    tasks: List<Task>,
    today: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    var query by rememberSaveable { mutableStateOf("") }
    val zone = TimeZone.getDefault()
    val history = remember(tasks, today, zone) { completionHistory(tasks, today, zone) }
    val groups = remember(history, query) { history.search(query) }
    val locale = Locale.getDefault()
    val dayLabel = remember(locale) {
        val utc = TimeZone.getTimeZone("UTC")
        val key = plannerDateFormat().apply { timeZone = utc }
        val display = SimpleDateFormat("EEE, d MMM yyyy", locale).apply { timeZone = utc }
        fun(day: String): String {
            val date = key.parse(day, ParsePosition(0)) ?: return day
            return display.format(date).uppercase(locale)
        }
    }
    val colors = MaterialTheme.colorScheme
    Scaffold(
        modifier = modifier.fillMaxSize().testTag("history_screen"),
        containerColor = colors.background,
        topBar = { HistoryRail(query, { query = it }, onBack) },
    ) { insets ->
        val state = rememberLazyListState()
        LaunchedEffect(query) { state.scrollToItem(0) }
        LazyColumn(
            Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).imePadding(),
            state = state,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (query.isBlank()) item(key = "summary") { WeeklySummary(history, dayLabel) }
            if (groups.isEmpty()) {
                item {
                    Text(
                        if (query.isBlank()) "Complete a priority to see it here." else "No matching tasks.",
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyLarge, color = colors.secondary,
                    )
                }
            }
            groups.forEach { (day, finished) ->
                item(key = day) { CompletedDay(dayLabel(day), finished) }
            }
        }
    }
}

@Composable
private fun HistoryRail(query: String, onQuery: (String) -> Unit, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    Column(
        Modifier.fillMaxWidth().background(colors.surfaceContainerLow)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("History", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Row(
                Modifier.heightIn(min = 48.dp).pressAction(label = "Back to inbox", onClick = onBack),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Glyph(Mark.ArrowUp, Modifier.size(16.dp).rotate(-90f))
                Text("INBOX", style = MaterialTheme.typography.labelMedium)
            }
        }
        TextField(
            value = query, onValueChange = onQuery, singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("history_search"),
            placeholder = { Text("Search completed tasks", style = MaterialTheme.typography.bodyLarge) },
            trailingIcon = {
                if (query.isNotEmpty()) IconAction(Mark.Close, "Clear search", { onQuery("") })
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            shape = TileShape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = colors.surface, unfocusedContainerColor = colors.surface,
                unfocusedIndicatorColor = Color.Transparent, focusedIndicatorColor = colors.primary,
                unfocusedPlaceholderColor = colors.secondary, focusedPlaceholderColor = colors.secondary,
            ),
        )
    }
}

@Composable
private fun WeeklySummary(history: CompletionHistory, dayLabel: (String) -> String) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text("THIS WEEK", style = MaterialTheme.typography.labelSmall, color = colors.secondary)
                Text(doneCount(history.thisWeek), style = MaterialTheme.typography.titleMedium)
            }
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text("LAST 7 DAYS", style = MaterialTheme.typography.labelSmall, color = colors.secondary)
                val count = history.activeDays
                Text(if (count == 1) "1 active day" else "$count active days", style = MaterialTheme.typography.titleMedium)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            history.lastSevenDays.forEach { day ->
                val count = history.byDay[day].orEmpty().size
                val label = "${dayLabel(day)}, ${doneCount(count)}"
                Column(
                    Modifier.weight(1f).clearAndSetSemantics { contentDescription = label },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(day.takeLast(2), style = MaterialTheme.typography.labelMedium,
                        color = if (count > 0) colors.primary else colors.secondary)
                    Spacer(Modifier.fillMaxWidth().height(4.dp).background(
                        if (count > 0) colors.primary else colors.outlineVariant,
                    ))
                }
            }
        }
    }
}

private fun doneCount(count: Int) = if (count == 1) "1 priority done" else "$count priorities done"

@Composable
private fun CompletedDay(label: String, tasks: List<Task>) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.semantics { heading() }, color = colors.secondary, style = MaterialTheme.typography.labelSmall)
        Column(Modifier.fillMaxWidth().clip(TileShape).background(colors.surface)) {
            tasks.forEachIndexed { index, task ->
                if (index > 0) HorizontalDivider(color = colors.outlineVariant)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph(Mark.Check, Modifier.size(16.dp), colors.secondary)
                    Text(task.title, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                }
            }
        }
    }
}
