package com.example

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ui.components.ActionLabel
import com.example.ui.components.TileShape
import java.util.TimeZone
import kotlinx.coroutines.launch

@Composable
internal fun ReminderDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedTime = remember { Reminders.time(context) }
    var minute by rememberSaveable { mutableStateOf(savedTime ?: 9 * 60) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    fun save(time: Int?) {
        if (saving) return
        saving = true
        scope.launch {
            denied = !Reminders.setTime(context, time)
            saving = false
            if (!denied) onDismiss()
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) save(minute) else denied = true
    }
    fun enable() {
        if (Build.VERSION.SDK_INT >= 33 && !denied &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            save(minute)
        }
    }

    if (picking) {
        val dark = MaterialTheme.colorScheme.background.red < .5f
        DisposableEffect(context, dark) {
            val theme = if (dark) android.R.style.Theme_Material_Dialog_Alert
                else android.R.style.Theme_Material_Light_Dialog_Alert
            val picker = TimePickerDialog(
                context, theme, { _, hour, minutes -> minute = hour * 60 + minutes },
                minute / 60, minute % 60, DateFormat.is24HourFormat(context)
            )
            picker.setOnDismissListener { picking = false }
            picker.show()
            onDispose { picker.dismiss() }
        }
    }
    // This is a wall-clock preference, even on a day when the clock skips an hour.
    val timeLabel = DateFormat.getTimeFormat(context).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(minute * 60_000L)
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        shape = TileShape,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Daily reminder") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Get a reminder around the time you choose if today has unfinished priorities.")
                ActionLabel("Change time · $timeLabel", { picking = true }, Modifier.testTag("reminder_time"), enabled = !saving)
                if (denied) {
                    Text("Allow notifications in Android settings to turn on reminders.")
                    ActionLabel("Notification settings", {
                        val settings = if (Build.VERSION.SDK_INT >= 26) {
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        } else {
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                        }
                        context.startActivity(settings)
                    })
                }
                if (savedTime != null) ActionLabel("Turn off", { save(null) }, enabled = !saving)
            }
        },
        confirmButton = {
            ActionLabel(if (savedTime == null) "Turn on" else "Save", ::enable, filled = true, enabled = !saving)
        },
        dismissButton = { ActionLabel("Cancel", onDismiss, enabled = !saving) },
    )
}
