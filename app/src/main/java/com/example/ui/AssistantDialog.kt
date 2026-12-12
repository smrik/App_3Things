package com.example.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.BuildConfig
import com.example.assistant.PhoneState
import com.example.assistant.inviteOrigin
import com.example.ui.components.ActionLabel
import com.example.ui.components.TileShape
import com.example.ui.components.pressAction

@Composable
internal fun AssistantDialog(
    state: PhoneState,
    onConnect: (String, Boolean, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit,
    includeDetails: Boolean = BuildConfig.BUILD_TYPE == "pilot",
) {
    val pending = state.disconnectPending
    val connected = state.origin != null
    // The one-time code belongs only to the open dialog. Drop it on submit, close or recreation.
    var invite by remember(state.origin, pending) { mutableStateOf("") }
    // The owner trial starts with both requested fields. A new host still needs Connect.
    var shareSteps by remember(state.origin, pending) { mutableStateOf(includeDetails) }
    var shareNotes by remember(state.origin, pending) { mutableStateOf(includeDetails) }
    val parsed = remember(invite) { if (invite.isBlank()) null else inviteOrigin(invite.trim()) }
    val host = state.origin ?: parsed
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        modifier = Modifier.width(plannerDialogWidth()).testTag("assistant_dialog"),
        properties = DialogProperties(usePlatformDefaultWidth = false, securePolicy = SecureFlagPolicy.SecureOn),
        onDismissRequest = onDismiss,
        shape = TileShape,
        containerColor = colors.surface,
        textContentColor = colors.onSurface,
        title = { Text("ChatGPT", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!connected && !pending) {
                    // Exclude the text field's own saved state as well as our input value.
                    CompositionLocalProvider(LocalSaveableStateRegistry provides null) {
                        PhoneInviteField(invite, !state.busy) { value ->
                            // Never carry private-field permissions over to another invitation.
                            if (parsed != null && value.trim() != invite.trim()) {
                                shareSteps = false
                                shareNotes = false
                            }
                            invite = value
                        }
                    }
                    if (invite.isNotBlank() && parsed == null) {
                        Text("Check the connection string and try again.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (host != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("HOST", style = MaterialTheme.typography.labelSmall, color = colors.secondary)
                        Text(host, Modifier.testTag("assistant_origin"), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                when {
                    pending -> Text("Sharing has stopped on this phone.")
                    connected -> {
                        val shared = if (state.sharedCount == 1) "1 shared task" else "${state.sharedCount} shared tasks"
                        val drafts = if (state.draftCount == 1) "1 draft" else "${state.draftCount} drafts"
                        Text("$shared · $drafts", style = MaterialTheme.typography.bodyLarge)
                        Text(when {
                            state.shareSteps && state.shareNotes -> "Sharing saved steps and notes."
                            state.shareSteps -> "Sharing saved steps. Notes stay private."
                            state.shareNotes -> "Sharing notes. Saved steps stay private."
                            else -> "Saved steps and notes stay private."
                        })
                        Text("Refresh to check for drafts. Open a task to review its suggested steps.")
                        Text("Disconnect to change sharing.", style = MaterialTheme.typography.bodyMedium)
                    }
                    else -> {
                        Text("The host and ChatGPT can see task titles, plans, deadlines and status, including Inbox and History.",
                            style = MaterialTheme.typography.bodyMedium)
                        Text("ChatGPT can only draft steps for open tasks.", style = MaterialTheme.typography.bodyMedium)
                        Column {
                            SharingOption("Include saved steps", shareSteps, !state.busy) { shareSteps = !shareSteps }
                            SharingOption("Include notes", shareNotes, !state.busy) { shareNotes = !shareNotes }
                            if (shareNotes) Text("Notes include links and text shared from other apps.",
                                style = MaterialTheme.typography.bodyMedium, color = colors.secondary)
                        }
                    }
                }
                val status = when {
                    !state.busy -> state.error
                    pending -> "Disconnecting…"
                    connected -> "Updating…"
                    else -> "Connecting…"
                }
                if (status != null) {
                    Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium)
                }
                if (connected && !pending) {
                    ActionLabel("Disconnect", onDisconnect, Modifier.fillMaxWidth(), enabled = !state.busy)
                }
            }
        },
        dismissButton = { ActionLabel("Close", onDismiss) },
        confirmButton = {
            when {
                pending -> ActionLabel("Retry disconnect", onDisconnect, filled = true, enabled = !state.busy)
                connected -> ActionLabel("Refresh", onRefresh, filled = true, enabled = !state.busy)
                else -> ActionLabel("Connect", onClick = {
                    val value = invite.trim()
                    if (!state.busy && value.isNotEmpty() && parsed != null) {
                        invite = ""
                        onConnect(value, shareSteps, shareNotes)
                        shareSteps = false
                        shareNotes = false
                    }
                }, filled = true, enabled = !state.busy && parsed != null)
            }
        },
    )
}

@Composable
private fun SharingOption(label: String, checked: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().semantics { toggleableState = ToggleableState(checked) }
            .pressAction(role = Role.Checkbox, enabled = enabled, onClick = onClick)
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TaskCheck(checked)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun PhoneInviteField(value: String, enabled: Boolean, onChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    TextField(
        value = value, onValueChange = onChange, enabled = enabled, singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("assistant_invite").semantics { password() },
        label = { Text("Phone connection string") },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        textStyle = MaterialTheme.typography.bodyLarge,
        shape = TileShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.background,
            unfocusedContainerColor = colors.background,
            unfocusedIndicatorColor = Color.Transparent,
            unfocusedLabelColor = colors.secondary,
        ),
    )
}
