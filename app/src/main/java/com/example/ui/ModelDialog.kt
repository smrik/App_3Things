package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.ai.ModelStore
import com.example.ai.potion8M
import com.example.ui.components.ActionLabel
import com.example.ui.components.MicroLabel
import com.example.ui.components.TileShape
import java.io.IOException
import kotlinx.coroutines.*

@Composable
internal fun ModelDialog(store: ModelStore, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var installed by remember(store) { mutableStateOf(false) }
    var active by remember(store) { mutableStateOf(false) }
    var ready by remember(store) { mutableStateOf(false) }
    var operation by remember(store) { mutableStateOf<Job?>(null) }
    var progress by remember(store) { mutableStateOf<Float?>(null) }
    var failure by remember(store) { mutableStateOf<String?>(null) }
    var licenses by remember { mutableStateOf(false) }
    val idle = ready && operation == null

    suspend fun refresh() {
        val state = withContext(Dispatchers.IO) { store.installed() to store.active() }
        installed = state.first
        active = state.second
        ready = true
    }

    LaunchedEffect(store) { refresh() }

    fun perform(error: String, action: suspend () -> Unit) {
        if (!ready || operation != null) return
        failure = null
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failure = error
            } finally {
                // Cancellation can race with the final rename. Read the actual installed state.
                withContext(NonCancellable) { refresh() }
                progress = null
                operation = null
            }
        }
        operation = job
        job.start()
    }

    AlertDialog(
        modifier = Modifier.width(plannerDialogWidth()),
        textContentColor = MaterialTheme.colorScheme.secondary,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        shape = TileShape,
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = {
            when {
                licenses -> licenses = false
                progress != null -> operation?.cancel()
                idle -> onDismiss()
            }
        },
        title = { Text(if (licenses) "Model licenses" else "Offline models") },
        text = {
            if (licenses) {
                ModelLicenses()
            } else {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (ready) MicroLabel(if (active) "IN USE · POTION 8M" else "IN USE · POTION 2M")
                    failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    progress?.let { fraction ->
                        MicroLabel("DOWNLOADING · ${(fraction * 100).toInt()}%")
                        Box(Modifier.fillMaxWidth().height(2.dp).progressSemantics(fraction)
                            .background(MaterialTheme.colorScheme.outlineVariant)) {
                            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                        }
                    }
                    Text("Both models match English task titles to suggested steps. Matching happens on this phone.")
                    Text("Potion 2M comes with the app (7.6 MB).")
                    Text(if (installed) "Potion 8M is installed (30.2 MB)."
                        else "Potion 8M is an optional 30.2 MB download. Allow 30.3 MB of storage.")
                    Text("Both support Android 7 and later. Results vary by task.")
                    if (installed) {
                        ActionLabel("Remove Potion 8M", onClick = {
                            perform("Couldn’t remove Potion 8M. Try again.") {
                                withContext(Dispatchers.IO) { store.remove() }
                            }
                        }, enabled = idle)
                    }
                    ActionLabel("Model licenses", { licenses = true }, enabled = idle)
                }
            }
        },
        dismissButton = {
            if (!licenses && progress == null) ActionLabel("Close", onDismiss, enabled = idle)
        },
        confirmButton = {
            when {
                licenses -> ActionLabel("Back", { licenses = false })
                progress != null -> ActionLabel("Cancel download", { operation?.cancel() })
                installed -> ActionLabel(if (active) "Use Potion 2M" else "Use Potion 8M", onClick = {
                    val useLarger = !active
                    perform("Couldn’t switch models. Try again.") {
                        withContext(Dispatchers.IO) { store.setActive(useLarger) }
                    }
                }, enabled = idle, filled = true)
                else -> ActionLabel(if (failure == null) "Download" else "Retry", onClick = {
                    perform("Download failed. Check your connection and free space, then retry.") {
                        progress = 0f
                        store.download { progress = (it.toFloat() / potion8M.bytes).coerceIn(0f, 1f) }
                    }
                }, enabled = idle, filled = true)
            }
        },
    )
}

@Composable
private fun ModelLicenses() {
    val assets = LocalContext.current.assets
    val notice = remember(assets) {
        try {
            assets.open("coach/NOTICE.txt").bufferedReader().use { it.readText() }
        } catch (_: IOException) {
            "Couldn’t open the model licenses."
        }
    }
    Text(notice, Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodySmall)
}
