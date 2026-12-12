package com.example

import com.example.assistant.HttpPhoneApi
import com.example.assistant.PhoneAssistant
import com.example.data.Task
import com.example.data.localDay
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Optional cross-language test. Pipe the production HTTP client into the actual ASGI
// app before sockets, so the two sides can be checked without hosting any test data.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhoneInteropTest {
    @get:Rule val folder = TemporaryFolder()

    @Test(timeout = 45000) fun assistantProposesToTheRealPhoneClient() {
        val root = File("../connector")
        val python = File(root, ".venv/bin/python").absoluteFile
        assumeTrue("Set up the test connector with uv sync --locked", python.canExecute())
        val driver = ProcessBuilder(python.path, "-u", "-m", "tests.phone_driver")
            .directory(root).redirectError(ProcessBuilder.Redirect.INHERIT).start()
        try {
            val input = driver.inputStream.bufferedReader()
            val output = driver.outputStream.bufferedWriter()
            fun exchange(payload: String): String {
                output.write(payload)
                output.newLine()
                output.flush()
                return checkNotNull(input.readLine())
            }
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                val body = Buffer()
                request.body!!.writeTo(body)
                val headers = JSONObject().put("Content-Type", request.body!!.contentType().toString())
                request.header("Authorization")?.let { headers.put("Authorization", it) }
                val packet = JSONObject().put("path", request.url.encodedPath).put("headers", headers)
                    .put("body", body.readUtf8())
                val reply = JSONObject(exchange(packet.toString()))
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(reply.getInt("status")).message("ASGI").body(reply.getString("body").toResponseBody()).build()
            }.build()
            val task = Task(9, "Finally deal with those emails",
                notes = "https://example.org/thread?id=42&view=recent\nShared text from Mail\nCheck the project update.",
                isFocus = true, focusSlot = 2, targetDate = localDay(), subtasks = """["✓ Open mail"]""")
            val phone = PhoneAssistant(folder.root, HttpPhoneApi(client)) {
                listOf(task, Task(10, "Inbox", deadline = "2032-01-03"),
                    Task(11, "Finished", isCompleted = true, completedDay = localDay()))
            }
            runBlocking {
                phone.connect(checkNotNull(input.readLine()), shareSteps = true, shareNotes = true)
                assertEquals(3, phone.state.value.sharedCount)
                val id = exchange("\"suggest\"")
                phone.refresh()
                val draft = checkNotNull(phone.state.value.draftFor(task))
                assertEquals(id, draft.id)
                assertEquals("Open one unread email.", draft.steps.first())
                phone.dismiss(id)
                phone.refresh()
                assertEquals(0, phone.state.value.draftCount)
                phone.disconnect()
                assertNull(phone.state.value.origin)
            }
            output.close()
            assertTrue(driver.waitFor(10, TimeUnit.SECONDS))
            assertEquals(0, driver.exitValue())
        } finally {
            driver.destroy()
        }
    }
}
