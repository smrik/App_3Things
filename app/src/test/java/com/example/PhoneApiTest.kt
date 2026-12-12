package com.example

import com.example.assistant.*
import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhoneApiTest {
    private val origin = "https://tasks.example.org:8443"
    private val code = "Ab_-".repeat(8)
    private val invite = "$origin#$code"
    private val link = PhoneLink(origin, "T_-".repeat(14) + "0")
    private val today = "2032-02-29"
    private val row = PhoneTask(
        "a".repeat(64), "Ask \"Lee\" about 🗓", today, 2, "2032-03-01", false, null,
        listOf("✓ Read the draft", "Check dates"), " First line\r\n\tNext line ",
    )
    private val other = PhoneTask("b".repeat(64), "Send notes", null, null, null, false, null, emptyList(), null)
    private val archived = row.copy(ref = "f".repeat(64), slot = null, completed = true, completedDay = today)
    private val id = "c".repeat(32)
    private val dismissed = "d".repeat(32)
    private val requests = mutableListOf<Request>()
    private var status = 200
    private var response = "{}"
    private var length = -1L
    // Respond in the application interceptor, before DNS or sockets.
    private val api = HttpPhoneApi(OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        requests.add(request)
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status).message("test")
            .header("Location", "https://other.example.org")
            .body(Buffer().writeUtf8(response).asResponseBody(contentLength = length)).build()
    }.build())

    private fun request(action: String): JSONObject {
        val sent = requests.last()
        assertEquals("POST", sent.method)
        assertEquals("$origin/phone/$action", sent.url.toString())
        assertEquals(if (action == "connect") null else "Bearer ${link.token}", sent.header("Authorization"))
        val buffer = Buffer()
        sent.body!!.writeTo(buffer)
        return JSONObject(buffer.readUtf8())
    }

    private suspend fun failure(block: suspend () -> Unit): IOException {
        val error = runCatching { block() }.exceptionOrNull()
        assertTrue(error is IOException)
        return error as IOException
    }

    @Test fun onlyTheAgreedFieldsCrossTheBoundary() = runBlocking {
        response = """{"token":"${link.token}"}"""
        assertEquals(link, api.connect(invite))
        val pairing = request("connect")
        assertEquals(1, pairing.length())
        assertEquals(code, pairing.getString("code"))
        assertFalse(link.toString().contains(link.token))

        val longStep = "📚".repeat(120)
        response = """{"drafts":[{"ref":"${row.ref}","steps":["Find the number","$longStep"],"id":"$id"}]}"""
        assertEquals(
            listOf(PhoneDraft(id, row.ref, listOf("Find the number", longStep))),
            api.sync(link, today, listOf(row, other, archived), listOf(dismissed)),
        )
        val sync = request("sync")
        assertEquals(3, sync.length())
        assertEquals(today, sync.getString("today"))
        assertEquals(JSONArray(listOf(dismissed)).toString(), sync.getJSONArray("dismissed").toString())
        val tasks = sync.getJSONArray("tasks")
        assertEquals(3, tasks.length())
        val task = tasks.getJSONObject(0)
        assertEquals(9, task.length())
        assertEquals(phoneTaskBytes(row), task.toString().encodeToByteArray().size)
        assertEquals(row.ref, task.getString("ref"))
        assertEquals(row.slot, task.get("slot"))
        assertEquals(row.title, task.getString("title"))
        assertEquals(row.date, task.getString("date"))
        assertEquals(row.deadline, task.getString("deadline"))
        assertEquals(false, task.get("completed"))
        assertEquals(JSONObject.NULL, task.get("completed_day"))
        assertEquals(JSONArray(row.steps).toString(), task.getJSONArray("steps").toString())
        assertEquals(row.notes, task.getString("notes"))
        for (field in listOf("date", "slot", "deadline", "completed_day", "notes")) {
            assertEquals(JSONObject.NULL, tasks.getJSONObject(1).get(field))
        }
        val done = tasks.getJSONObject(2)
        assertEquals(true, done.get("completed"))
        assertEquals(today, done.getString("date"))
        assertEquals(today, done.getString("completed_day"))
        assertEquals(JSONObject.NULL, done.get("slot"))

        response = """{"drafts":[]}"""
        assertTrue(api.sync(link, today, emptyList(), emptyList()).isEmpty())
        assertEquals(0, request("sync").getJSONArray("tasks").length())
        response = "{}"
        api.disconnect(link)
        assertEquals(0, request("disconnect").length())
        assertEquals(4, requests.size)
    }

    @Test fun rejectAmbiguousInvitesAndInvalidLocalDataBeforeAnyRequest() = runBlocking {
        assertEquals(origin, inviteOrigin(invite))
        assertEquals("https://tasks.example.org", inviteOrigin("https://tasks.example.org#$code"))
        for (invalid in listOf(
            "http://host", "https://user@host", "https://user:pass@host", "https://@host",
            "https://host/", "https://host/.", "https://host?key=value", "https://host#",
            "https://host:0", "https://host:65536", "https://host:443/x", "https://h..test",
            "https://%61.test", "https://host\\other", " https://host", "https://host\n",
        )) {
            assertNull(inviteOrigin("$invalid#$code"))
            failure { api.connect("$invalid#$code") }
            failure { api.disconnect(link.copy(origin = invalid)) }
        }
        for (invalid in listOf(origin, "$origin#", invite.dropLast(1), "$invite=", "$invite#x", "$invite\n")) {
            assertNull(inviteOrigin(invalid))
        }
        failure { api.disconnect(link.copy(token = link.token.dropLast(1))) }
        failure { api.sync(link, "2031-02-29", emptyList(), emptyList()) }
        failure { api.sync(link, today, listOf(row, other.copy(date = today, slot = row.slot)), emptyList()) }
        failure { api.sync(link, today, listOf(row, other.copy(ref = row.ref)), emptyList()) }
        failure { api.sync(link, today, emptyList(), listOf("bad")) }
        failure { api.sync(link, today, emptyList(), listOf(id, id)) }
        failure { api.sync(link, today, emptyList(), (1..4).map { it.toString().repeat(32) }) }
        assertTrue(requests.isEmpty())
    }

    @Test fun validateAssignmentsCalendarDatesAndUtf16LimitsBeforeSending() = runBlocking {
        val longest = "📚".repeat(500)
        assertTrue(validPhoneTask(row.copy(title = "📚".repeat(250), steps = List(50) { longest }, notes = longest.repeat(10))))
        assertTrue(validPhoneTask(other.copy(date = "0001-01-01", deadline = "9999-12-31", completed = true)))
        assertTrue(validPhoneTask(archived.copy(date = "1582-10-10", completedDay = null)))
        val invalid = listOf(
            row.copy(slot = 4), row.copy(date = null), row.copy(slot = null),
            row.copy(completedDay = today), row.copy(ref = row.ref.uppercase()),
            row.copy(date = "0000-01-01"), row.copy(deadline = "1500-02-29"),
            row.copy(date = "2032-04-31"), row.copy(deadline = "2032-4-1"),
            archived.copy(completedDay = "2024-01-01T00:00:00"),
            row.copy(steps = List(51) { "A" }), row.copy(steps = listOf(longest + "x")),
            row.copy(steps = listOf("✓ Call\nLee")), row.copy(steps = listOf(" first")),
            row.copy(notes = longest.repeat(10) + "x"), row.copy(notes = "a\u0000b"),
            row.copy(notes = "a\u2028b"), row.copy(notes = "a\u2066b"), row.copy(notes = "a\ud800b"),
        ) + listOf("", " ", " untrimmed", "Long\nline", "a\u202eb", "📚".repeat(251)).map { row.copy(title = it) }
        for (item in invalid) {
            assertFalse(validPhoneTask(item))
            failure { api.sync(link, today, listOf(item), emptyList()) }
        }
        assertTrue(requests.isEmpty())
    }

    @Test fun limitTheWholeSnapshotByRowCountAndEncodedBytes() = runBlocking {
        val rows = List(1001) { other.copy(ref = it.toString(16).padStart(64, '0')) }
        failure { api.sync(link, today, rows, emptyList()) }
        val notes = "界".repeat(10_000)
        failure { api.sync(link, today, rows.take(70).map { it.copy(notes = notes) }, emptyList()) }
        assertTrue(requests.isEmpty())
        response = """{"drafts":[]}"""
        api.sync(link, today, rows.take(1000), emptyList())
        assertEquals(1000, request("sync").getJSONArray("tasks").length())
    }

    @Test fun allowThreeOpenTasksAcrossDaysAndInboxButRejectCompletedOrExcessDrafts() = runBlocking {
        val tasks = listOf(row, other, row.copy(ref = "1".repeat(64), date = "2032-03-01"), other.copy(ref = "2".repeat(64)))
        fun reply(rows: List<PhoneTask>): String {
            val drafts = rows.mapIndexed { index, task ->
                """{"ref":"${task.ref}","id":"${index.toString().repeat(32)}","steps":["Check the list"]}"""
            }
            return """{"drafts":[${drafts.joinToString()}]}"""
        }
        response = reply(tasks.take(3))
        assertEquals(tasks.take(3).map { it.ref }, api.sync(link, today, tasks, emptyList()).map { it.ref })
        response = reply(tasks)
        failure { api.sync(link, today, tasks, emptyList()) }
        response = reply(listOf(row, archived))
        assertFalse(failure { api.sync(link, today, tasks + archived, emptyList()) } is PhoneRevoked)
    }

    @Test fun refuseRedirectsRevocationAndOversizedOrMalformedResponses() = runBlocking {
        response = """{"token":"${link.token}"}"""
        for (code in listOf(401, 403, 302, 307, 500)) {
            status = code
            val error = failure { api.connect(invite) }
            assertEquals(code == 401 || code == 403, error is PhoneRevoked)
        }
        assertEquals(5, requests.size)
        status = 200
        length = 20_000
        failure { api.connect(invite) }
        length = -1
        for (invalid in listOf(
            response + " ".repeat(20_000), "$response{}", """{"token":123}""",
            """{"token":"${link.token}","token":"${link.token}"}""",
            """{"token":"${link.token}="}""", """{"token":"${link.token}""",
        )) {
            response = invalid
            val error = failure { api.connect(invite) }
            assertFalse(error.toString().contains(link.token))
            assertFalse(error.toString().contains(code))
        }
        assertFalse(failure { api.disconnect(link) } is PhoneRevoked)
    }

    @Test fun rejectTheEntireReplyOnInvalidStepsOrUnknownRepeatedOrDismissedDrafts() = runBlocking {
        fun draft(ref: String = row.ref, key: String = id, steps: String = """["Call"]""") =
            """{"id":"$key","ref":"$ref","steps":$steps}"""
        val invalid = listOf(
            draft("f".repeat(64)), draft(key = id.uppercase()), draft(key = dismissed),
            draft() + "," + draft(other.ref), draft() + "," + draft(key = "e".repeat(32)),
            draft(steps = "[]"), draft(steps = "[1]"), draft(steps = "[null]"),
            draft(steps = """["A","B","C","D"]"""), draft(steps = """["Call Lee","CALL  Lee!"]"""),
            draft(steps = """["\uD800"]"""), draft().dropLast(1) + ""","steps":["Other"]}""",
        ) + listOf(
            " ", "✓ Start", "✓Start", "a\nb", "a\tb", "a\u0085b", "a\u2028b", "a\u2066b", "📚".repeat(120) + "!",
        ).map { draft(steps = JSONArray(listOf(it)).toString()) }
        for (item in invalid) {
            response = """{"drafts":[$item]}"""
            val error = failure { api.sync(link, today, listOf(row, other), listOf(dismissed)) }
            assertFalse(error is PhoneRevoked)
        }
    }
}
