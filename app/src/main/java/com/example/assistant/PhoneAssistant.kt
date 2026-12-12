package com.example.assistant

import android.util.AtomicFile
import com.example.data.Task
import com.example.data.asciiDigits
import com.example.data.localDay
import com.example.data.readSteps
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class PendingSteps(val task: Task, val draft: PhoneDraft)

internal data class PhoneState(
    val origin: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val sharedCount: Int = 0,
    val shareSteps: Boolean = false,
    val shareNotes: Boolean = false,
    val pending: List<PendingSteps> = emptyList(),
    val disconnectPending: Boolean = false,
) {
    val draftCount get() = pending.size
    fun draftFor(task: Task): PhoneDraft? = pending.firstOrNull {
        val snapshot = it.task
        !task.isCompleted && task.isFocus == snapshot.isFocus && task.deadline == snapshot.deadline &&
            task.id == snapshot.id && task.dateCreated == snapshot.dateCreated &&
            task.title == snapshot.title && task.focusSlot == snapshot.focusSlot &&
            task.targetDate == snapshot.targetDate && task.subtasks == snapshot.subtasks
    }?.draft
}

// Keep the phone secret and a separate, never transmitted key in private no-backup storage.
// Even knowing the bearer token cannot turn a task reference into a guess about saved steps.
private data class Session(
    val link: PhoneLink,
    val key: ByteArray,
    val shareSteps: Boolean,
    val shareNotes: Boolean,
    val dismissed: List<String> = emptyList(),
    val stopping: Boolean = false,
) {
    fun reference(task: Task): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        for (field in listOf(task.id, task.dateCreated, task.targetDate, task.focusSlot, task.title,
            task.subtasks, task.deadline, task.isCompleted, task.completedDay, if (shareNotes) task.notes else null)) {
            if (field == null) {
                mac.update(0.toByte())
                continue
            }
            val part = field.toString().toByteArray()
            mac.update("${part.size}:".toByteArray())
            mac.update(part)
        }
        return buildString(64) {
            val digits = "0123456789abcdef"
            for (byte in mac.doFinal()) {
                append(digits[(byte.toInt() and 255) shr 4])
                append(digits[byte.toInt() and 15])
            }
        }
    }
}

private class SessionFile(directory: File) {
    private val file = AtomicFile(File(directory, "phone-assistant-v2"))

    fun load(): Session? {
        val input = try { file.openRead() } catch (_: FileNotFoundException) { return null }
        return DataInputStream(input).use {
            val link = PhoneLink(it.readUTF(), it.readUTF())
            val key = ByteArray(32)
            it.readFully(key)
            val shareSteps = it.readBoolean()
            val shareNotes = it.readBoolean()
            val stopping = it.readBoolean()
            val count = it.readUnsignedByte()
            if (count > 3) throw IOException()
            Session(link, key, shareSteps, shareNotes, List(count) { _ -> it.readUTF() }, stopping)
        }
    }

    fun save(session: Session) {
        val output = file.startWrite()
        try {
            with(DataOutputStream(output)) {
                writeUTF(session.link.origin)
                writeUTF(session.link.token)
                write(session.key)
                writeBoolean(session.shareSteps)
                writeBoolean(session.shareNotes)
                writeBoolean(session.stopping)
                writeByte(session.dismissed.size)
                session.dismissed.forEach(::writeUTF)
                flush()
            }
            file.finishWrite(output)
        } catch (failure: Exception) {
            file.failWrite(output)
            throw failure
        }
    }

    fun clear() = file.delete()
}

// One ordered stream of requests. A late refresh must not restore a dismissed draft or
// overwrite a more recent set of priorities. There is deliberately no Room write path here.
internal class PhoneAssistant(
    directory: File,
    private val api: PhoneApi,
    private val readTasks: suspend () -> List<Task>,
) {
    private val sessions = SessionFile(directory)
    private val lock = Mutex()
    private val status = MutableStateFlow(PhoneState())
    val state = status.asStateFlow()

    suspend fun connect(invite: String, shareSteps: Boolean = false, shareNotes: Boolean = false) = run {
        if (sessions.load() != null) return@run
        val link = api.connect(invite.trim())
        val session = Session(link, ByteArray(32).also { SecureRandom().nextBytes(it) }, shareSteps, shareNotes)
        sessions.save(session)
        exchange(session)
    }

    suspend fun refresh() = run {
        val session = sessions.load() ?: return@run
        if (session.stopping) stop(session) else exchange(session)
    }

    suspend fun dismiss(id: String) = run {
        val session = sessions.load() ?: return@run
        if (session.stopping || status.value.pending.none { it.draft.id == id }) return@run
        val updated = session.copy(dismissed = session.dismissed + id)
        sessions.save(updated)
        status.value = status.value.copy(pending = status.value.pending.filterNot { it.draft.id == id })
        exchange(updated)
    }

    suspend fun disconnect() = run {
        val session = sessions.load() ?: return@run
        // Mark this link unusable before waiting for the host, including across restarts.
        val stopped = session.copy(stopping = true)
        sessions.save(stopped)
        stop(stopped)
    }

    private suspend fun stop(session: Session) {
        status.value = PhoneState(origin = session.link.origin, busy = true, disconnectPending = true)
        try {
            api.disconnect(session.link)
        } catch (_: PhoneRevoked) {
            // An earlier attempt may already have reached the server.
        }
        sessions.clear()
        status.value = PhoneState()
    }

    private suspend fun exchange(session: Session) {
        val day = localDay()
        status.value = status.value.copy(origin = session.link.origin, shareSteps = session.shareSteps,
            shareNotes = session.shareNotes, error = null)
        val tasks = readTasks().sortedBy { task ->
            when {
                task.isCompleted -> 3
                task.targetDate?.asciiDigits() == day -> 0
                task.isFocus -> 1
                else -> 2
            }
        }
        val byRef = mutableMapOf<String, Task>()
        val rows = mutableListOf<PhoneTask>()
        val slots = mutableSetOf<Pair<String?, Int>>()
        // Reserve space for the envelope, separators and acknowledgements.
        var budget = 2 * 1024 * 1024 - 4096
        for (task in tasks) {
            if (rows.size == 1000) break
            val row = PhoneTask(session.reference(task), task.title, task.targetDate?.asciiDigits(),
                task.focusSlot, task.deadline?.asciiDigits(), task.isCompleted, task.completedDay?.asciiDigits(),
                if (session.shareSteps) task.readSteps() ?: continue else emptyList(),
                if (session.shareNotes) task.notes else null)
            if (!validPhoneTask(row)) continue
            val bytes = phoneTaskBytes(row)
            if (bytes > budget || row.slot != null && !slots.add(row.date to row.slot)) continue
            budget -= bytes
            rows.add(row)
            byRef[row.ref] = task
        }
        status.value = status.value.copy(pending = status.value.pending.filter { it.draft.ref in byRef })
        val drafts = api.sync(session.link, day, rows, session.dismissed)
        if (session.dismissed.isNotEmpty()) sessions.save(session.copy(dismissed = emptyList()))
        val pending = drafts.mapNotNull { draft ->
            byRef[draft.ref]?.let { PendingSteps(it.copy(notes = null), draft) }
        }
        status.value = status.value.copy(
            sharedCount = rows.size, pending = pending,
            error = if (tasks.size == rows.size) null else "Shared ${rows.size} of ${tasks.size} tasks. Some items exceed the pilot limits.",
        )
    }

    private suspend fun run(block: suspend () -> Unit) = withContext(Dispatchers.IO) {
        lock.withLock {
            status.value = status.value.copy(busy = true)
            try {
                block()
            } catch (_: PhoneRevoked) {
                sessions.clear()
                status.value = PhoneState(error = "Connection expired. Use a new invitation.")
            } catch (_: android.database.sqlite.SQLiteException) {
                status.value = status.value.copy(error = "Couldn’t load tasks. Try refreshing.")
            } catch (_: IOException) {
                val message = when {
                    status.value.disconnectPending -> "Sharing stopped. Retry to remove the server copy."
                    status.value.origin == null -> "Couldn’t connect. Check the invitation and try again."
                    else -> "Couldn’t refresh. Check your connection and try again."
                }
                status.value = status.value.copy(error = message)
            } finally {
                status.value = status.value.copy(busy = false)
            }
        }
    }
}
