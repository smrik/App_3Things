package com.example.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.localDay
import com.example.ui.components.*
import java.util.Locale

@Composable
internal fun DeadlineControl(deadline: String?, onChange: (String?) -> Unit) {
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.red < .5f
    var picker by remember { mutableStateOf<DatePickerDialog?>(null) }
    DisposableEffect(Unit) { onDispose { picker?.dismiss() } }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = 40.dp).testTag("choose_deadline").pressAction {
                val (year, month, day) = (deadline ?: localDay()).split("-").map { it.toInt() }
                val theme = if (dark) android.R.style.Theme_Material_Dialog_Alert
                    else android.R.style.Theme_Material_Light_Dialog_Alert
                picker = DatePickerDialog(context, theme, { _, y, m, d ->
                    onChange(String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d))
                }, year, month - 1, day).apply { show() }
            },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(Mark.Calendar, Modifier.size(16.dp))
            Text(deadline?.let { "Due $it" } ?: "Add deadline", style = MaterialTheme.typography.bodyMedium)
        }
        if (deadline != null) IconAction(Mark.Close, "Remove deadline", { onChange(null) })
    }
}
