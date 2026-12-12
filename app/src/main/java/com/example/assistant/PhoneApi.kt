package com.example.assistant

import android.util.JsonReader
import android.util.JsonToken
import java.io.IOException
import java.io.StringReader
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject

internal data class PhoneLink(val origin: String, val token: String) {
    override fun toString() = "PhoneLink(redacted)"
}

internal data class PhoneTask(
    val ref: String, val title: String, val date: String?, val slot: Int?, val deadline: String?,
    val completed: Boolean, val completedDay: String?, val steps: List<String>, val notes: String?,
)
internal data class PhoneDraft(val id: String, val ref: String, val steps: List<String>)
internal class PhoneRevoked : IOException("Phone access was refused.")

internal interface PhoneApi {
    suspend fun connect(invite: String): PhoneLink
    suspend fun sync(link: PhoneLink, today: String, tasks: List<PhoneTask>, dismissed: List<String>): List<PhoneDraft>
    suspend fun disconnect(link: PhoneLink)
}

private val originSyntax = Regex("""https://(?:[a-zA-Z0-9.-]+|\[[a-fA-F0-9:.]+\])(?::[1-9][0-9]{0,4})?""")
private val codeSyntax = Regex("[A-Za-z0-9_-]{32}")
private val tokenSyntax = Regex("[A-Za-z0-9_-]{43}")
private val reference = Regex("[0-9a-f]{64}")
private val draftId = Regex("[0-9a-f]{32}")
private val dateSyntax = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
private val unsafe = Regex("""[\p{Cc}\p{Cs}\u2028\u2029\u061c\u200e\u200f\u202a-\u202e\u2066-\u2069]""")
private val unsafeNotes = Regex("""(?![\t\r\n])${unsafe.pattern}""")
private val whitespace = Regex("\\s+")
private const val MAX_REQUEST_BYTES = 2 * 1024 * 1024
private const val MAX_RESPONSE_BYTES = 16_384L

// Reject credentials, paths and encoded separators before OkHttp can normalize them.
private fun validOrigin(origin: String): Boolean {
    if (origin.length > 267 || !originSyntax.matches(origin)) return false
    val host = origin.toHttpUrlOrNull()?.host ?: return false
    return ':' in host || (host.length <= 253 && host.split('.').all {
        it.length in 1..63 && !it.startsWith('-') && !it.endsWith('-')
    })
}

internal fun inviteOrigin(invite: String): String? {
    if (invite.length > 300 || !codeSyntax.matches(invite.substringAfter('#', ""))) return null
    return invite.substringBefore('#').takeIf(::validOrigin)
}

private fun validLine(text: String, limit: Int): Boolean =
    text.length in 1..limit && text.trim() == text && !unsafe.containsMatchIn(text)

// Proleptic Gregorian dates, including before the default Android calendar cutover.
private fun validDay(value: String): Boolean {
    if (!dateSyntax.matches(value)) return false
    val year = value.substring(0, 4).toInt()
    val days = when (value.substring(5, 7).toInt()) {
        2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
        4, 6, 9, 11 -> 30
        in 1..12 -> 31
        else -> return false
    }
    return year > 0 && value.substring(8).toInt() in 1..days
}

internal fun validPhoneTask(task: PhoneTask): Boolean {
    if (!reference.matches(task.ref) || !validLine(task.title, 500)) return false
    if (task.date != null && !validDay(task.date)) return false
    if (task.slot != null && (task.date == null || task.slot !in 1..3)) return false
    if (task.date != null && task.slot == null && !task.completed) return false
    if (task.deadline != null && !validDay(task.deadline)) return false
    if (task.completedDay != null && (!task.completed || !validDay(task.completedDay))) return false
    if (task.steps.size > 50 || task.steps.any { !validLine(it, 1000) }) return false
    return task.notes == null || (task.notes.length <= 10_000 && !unsafeNotes.containsMatchIn(task.notes))
}

private fun PhoneTask.serialize(): ByteArray = JSONObject()
    .put("ref", ref).put("title", title)
    .put("date", date ?: JSONObject.NULL).put("slot", slot ?: JSONObject.NULL)
    .put("deadline", deadline ?: JSONObject.NULL).put("completed", completed)
    .put("completed_day", completedDay ?: JSONObject.NULL)
    .put("steps", JSONArray(steps)).put("notes", notes ?: JSONObject.NULL)
    .toString().encodeToByteArray()

internal fun phoneTaskBytes(task: PhoneTask): Int = task.serialize().size

private fun verify(valid: Boolean) {
    if (!valid) throw IOException("Invalid phone connection data.")
}

internal class HttpPhoneApi(client: OkHttpClient = OkHttpClient()) : PhoneApi {
    private val http = client.newBuilder()
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS).callTimeout(20, TimeUnit.SECONDS).build()

    override suspend fun connect(invite: String): PhoneLink {
        val origin = inviteOrigin(invite) ?: throw IOException("Invalid phone invitation.")
        val body = JSONObject().put("code", invite.substringAfter('#')).toString().encodeToByteArray()
        return post(origin, "connect", body) {
            verify(nextName() == "token")
            val token = stringValue()
            verify(tokenSyntax.matches(token))
            PhoneLink(origin, token)
        }
    }

    override suspend fun sync(
        link: PhoneLink, today: String, tasks: List<PhoneTask>, dismissed: List<String>,
    ): List<PhoneDraft> = withContext(Dispatchers.IO) {
        verify(validDay(today) && tasks.size <= 1000 && dismissed.size <= 3)
        val seen = dismissed.toMutableSet()
        verify(seen.size == dismissed.size && seen.all(draftId::matches))
        val open = mutableMapOf<String, Boolean>()
        val slots = mutableSetOf<Pair<String?, Int>>()
        // Encode one row at a time so an oversized snapshot cannot exhaust the heap.
        val body = Buffer().writeUtf8("""{"today":"$today","tasks":[""")
        for ((index, task) in tasks.withIndex()) {
            ensureActive()
            verify(validPhoneTask(task) && open.put(task.ref, !task.completed) == null)
            if (task.slot != null) verify(slots.add(task.date to task.slot))
            if (index > 0) body.writeUtf8(",")
            body.write(task.serialize())
            verify(body.size <= MAX_REQUEST_BYTES)
        }
        body.writeUtf8("""],"dismissed":${JSONArray(dismissed)}}""")
        verify(body.size <= MAX_REQUEST_BYTES)
        post(link.origin, "sync", body.readByteArray(), link.token) {
            verify(nextName() == "drafts")
            upToThree {
                val draft = draft()
                verify(open.remove(draft.ref) == true && seen.add(draft.id))
                draft
            }
        }
    }

    override suspend fun disconnect(link: PhoneLink) {
        post(link.origin, "disconnect", "{}".encodeToByteArray(), link.token) { Unit }
    }

    private suspend fun <T> post(
        origin: String, action: String, body: ByteArray, token: String? = null, read: JsonReader.() -> T,
    ): T = withContext(Dispatchers.IO) {
        verify(validOrigin(origin) && (token == null || tokenSyntax.matches(token)))
        val request = Request.Builder().url("$origin/phone/$action")
            .post(body.toRequestBody("application/json".toMediaType()))
            .apply { if (token != null) header("Authorization", "Bearer $token") }.build()
        val call = http.newCall(request)
        val cancellation = launch(start = CoroutineStart.UNDISPATCHED) {
            try { awaitCancellation() } finally { call.cancel() }
        }
        try {
            call.execute().use { response ->
                if (response.code == 401 || response.code == 403) throw PhoneRevoked()
                verify(response.code == 200)
                val payload = response.body ?: throw IOException()
                verify(payload.contentLength() <= MAX_RESPONSE_BYTES)
                val source = payload.source()
                // Bound the decoded stream too, even for compressed or chunked replies.
                verify(!source.request(MAX_RESPONSE_BYTES + 1))
                val json = source.readByteArray().decodeToString(throwOnInvalidSequence = true)
                JsonReader(StringReader(json)).use { reader ->
                    reader.beginObject()
                    val result = reader.read()
                    reader.endObject()
                    verify(reader.peek() == JsonToken.END_DOCUMENT)
                    result
                }
            }
        } catch (failure: PhoneRevoked) {
            throw failure
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Parser and network errors can contain private server data.
            throw IOException("Couldn’t complete the phone request.")
        } finally {
            cancellation.cancel()
        }
    }
}

private fun JsonReader.stringValue(): String {
    verify(peek() == JsonToken.STRING)
    return nextString()
}

private fun <T> JsonReader.upToThree(read: JsonReader.() -> T): List<T> {
    val items = mutableListOf<T>()
    beginArray()
    while (hasNext()) {
        verify(items.size < 3)
        items.add(read())
    }
    endArray()
    return items
}

private fun JsonReader.draft(): PhoneDraft {
    var id = ""
    var ref = ""
    var steps = emptyList<String>()
    val fields = mutableSetOf<String>()
    beginObject()
    while (hasNext()) {
        val name = nextName()
        verify(fields.add(name))
        when (name) {
            "id" -> id = stringValue()
            "ref" -> ref = stringValue()
            "steps" -> steps = upToThree {
                val step = stringValue()
                verify(validLine(step, 240) && !step.startsWith("✓"))
                step
            }
            else -> throw IOException()
        }
    }
    endObject()
    verify(draftId.matches(id) && reference.matches(ref) && steps.isNotEmpty())
    verify(steps.distinctBy { it.trimEnd('.', '!', '?').replace(whitespace, " ").lowercase() }.size == steps.size)
    return PhoneDraft(id, ref, steps)
}
