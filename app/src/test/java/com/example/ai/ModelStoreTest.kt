package com.example.ai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ModelStoreTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val bytes = "sample weights".encodeToByteArray()
    private val spec = ModelSpec(
        "upgrade", "https://models.example.org/weights", bytes.size.toLong(),
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) },
    )
    private var requests = 0

    // Intercept the request before any DNS or network access.
    private fun store(model: ModelSpec = spec, response: ByteArray = bytes, length: Long = -1): ModelStore {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            requests++
            val request = chain.request()
            assertEquals("GET", request.method)
            assertEquals(model.url, request.url.toString())
            assertNull(request.body)
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(Buffer().write(response).asResponseBody(contentLength = length)).build()
        }.build()
        return ModelStore(context, model, client)
    }

    @Test fun offlineStarterSurvivesOptionalInstallSwitchAndRemoval() = runBlocking {
        val file = java.io.File("build/coach/potion-8m.safetensors")
        val store = store(potion8M, if (file.exists()) file.readBytes() else bytes)
        val coach = LocalCoach(context, store)
        val title = "Book a dentist appointment"
        val first = coach.suggest(title)
        assertEquals("appointment", first.category)
        assertEquals(0, requests)
        if (file.exists()) {
            store.download { }
            assertFalse(store.active())
            store.setActive(true)
            assertEquals("pay", coach.suggest("Pay the electricity bill").category)
            assertTrue(LocalCoach(context, store).store.active())
            store.remove()
            assertEquals(first, coach.suggest(title))
            assertEquals(1, requests)
        }
    }

    private fun assertClean() {
        val files = context.noBackupFilesDir.resolve("models").listFiles().orEmpty()
        assertFalse(files.any { it.extension == "part" })
    }

    @Test fun installationIsExplicitAndSelectionPersistsUntilSwitchedOrRemoved() = runBlocking {
        val model = store()
        assertFalse(model.installed())
        assertFalse(model.active())
        assertEquals(0, requests)
        assertThrows(IllegalStateException::class.java) { model.setActive(true) }
        val progress = mutableListOf<Long>()
        model.download { progress.add(it) }
        assertEquals(listOf(spec.bytes), progress)
        assertTrue(model.installedFile().startsWith(context.noBackupFilesDir))
        assertArrayEquals(bytes, model.installedFile().readBytes())
        assertFalse(model.active())
        model.setActive(true)
        val reopened = store()
        assertTrue(reopened.active())
        reopened.setActive(false)
        assertFalse(model.active())
        assertTrue(model.installed())
        reopened.setActive(true)
        model.remove()
        assertFalse(reopened.active())
        assertFalse(reopened.installed())
        reopened.download {}
        assertFalse(reopened.active())
        assertClean()
    }

    @Test fun failedIntegrityOrSizeChecksKeepTheWorkingVersion() = runBlocking {
        val model = store()
        model.download {}
        model.setActive(true)
        val corrupt = bytes.clone().apply { set(0, 0) }
        val attempts = listOf(
            store(spec.copy(sha256 = "0".repeat(64))),
            store(response = corrupt),
            store(response = bytes.dropLast(1).toByteArray()),
            store(response = bytes + 1.toByte()),
            store(length = spec.bytes + 1),
        )
        for (attempt in attempts) {
            assertTrue(runCatching { attempt.download {} }.exceptionOrNull() is IOException)
            assertTrue(model.active())
            assertArrayEquals(bytes, model.installedFile().readBytes())
            assertClean()
        }
    }

    @Test fun downloadingAnotherModelDoesNotSwitchTheActiveChoice() = runBlocking {
        val first = store()
        val second = store(spec.copy(id = "alternative"))
        first.download {}
        first.setActive(true)
        second.download {}
        assertTrue(first.active())
        assertFalse(second.active())
        second.setActive(true)
        assertFalse(first.active())
        first.remove()
        assertTrue(second.active())
    }

    @Test fun cancellationAndRemovalDuringTransferLeaveNoPartialInstallAndAllowRetry() = runBlocking {
        val model = store()
        val job = launch { model.download { cancel() } }
        job.join()
        assertTrue(job.isCancelled)
        assertFalse(model.installed())
        assertClean()
        val result = runCatching { model.download { model.remove() } }
        assertTrue(result.exceptionOrNull() is CancellationException)
        assertFalse(model.installed())
        assertClean()
        model.download {}
        assertTrue(model.installed())
    }

    @Test fun storageAndTransportChecksHappenBeforeAnyRequest() = runBlocking {
        assertThrows(IllegalArgumentException::class.java) { spec.copy(url = "http://models.example.org/weights") }
        val model = store(spec.copy(bytes = Long.MAX_VALUE))
        assertTrue(runCatching { model.download {} }.exceptionOrNull() is IOException)
        assertEquals(0, requests)
        assertFalse(model.installed())
        assertClean()
    }
}
