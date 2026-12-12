package com.example

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.ai.ModelSpec
import com.example.ai.ModelStore
import com.example.ui.ModelDialog
import com.example.ui.theme.MyApplicationTheme
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w320dp-h568dp-port-mdpi")
class ModelDialogTest {
    @get:Rule val ui = createComposeRule()
    private val requests = AtomicInteger()
    private var dismissed = false

    private fun open(dark: Boolean = false, onRequest: (Int) -> Unit = {}): ModelStore {
        val bytes = "sample weights".encodeToByteArray()
        val spec = ModelSpec(
            "test", "https://models.example.org/weights", bytes.size.toLong(),
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) },
        )
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            onRequest(requests.incrementAndGet())
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(bytes.toResponseBody()).build()
        }.build()
        val store = ModelStore(ApplicationProvider.getApplicationContext<Context>(), spec, client)
        ui.setContent { MyApplicationTheme(darkTheme = dark) { ModelDialog(store) { dismissed = true } } }
        awaitButton("Download")
        return store
    }

    private fun awaitButton(text: String): SemanticsNodeInteraction {
        val enabled = hasText(text) and isEnabled()
        ui.waitUntil(10_000) { ui.onAllNodes(enabled).fetchSemanticsNodes().isNotEmpty() }
        return ui.onNode(enabled)
    }

    @Test fun detailsAndLicensesWorkOfflineOnASmallPhone() {
        val store = open()
        ui.onNodeWithText("IN USE · POTION 2M").assertIsDisplayed()
        ui.onNodeWithText("30.3 MB", substring = true).assertExists()
        ui.onNodeWithText("Model licenses").performScrollTo().performClick()
        ui.onNodeWithText("MIT License", substring = true).assertExists()
        ui.onNodeWithText("Back").performClick()
        assertFalse(dismissed)
        ui.onNodeWithText("Close").performClick()
        ui.runOnIdle { assertTrue(dismissed) }
        assertEquals(0, requests.get())
        assertFalse(store.installed())
    }

    @Test fun retryDoesNotSwitchModelsUntilExplicitlySelected() {
        val store = open(dark = true) { attempt ->
            if (attempt == 1) throw IOException("Offline")
        }
        ui.onNodeWithText("Download").performClick()
        awaitButton("Retry")
        ui.onNodeWithText("Download failed", substring = true).assertExists()
        assertFalse(store.installed())
        ui.onNodeWithText("Retry").performClick()
        awaitButton("Use Potion 8M")
        assertTrue(store.installed())
        assertFalse(store.active())
        ui.onNodeWithText("Use Potion 8M").performClick()
        awaitButton("Use Potion 2M")
        assertTrue(store.active())
        ui.onNodeWithText("IN USE · POTION 8M").assertExists()
        ui.onNodeWithText("Use Potion 2M").performClick()
        awaitButton("Use Potion 8M")
        assertFalse(store.active())
        assertTrue(store.installed())
        ui.onNodeWithText("Remove Potion 8M").performScrollTo().performClick()
        awaitButton("Download")
        assertFalse(store.installed())
        assertEquals(2, requests.get())
    }

    @Test fun cancellationReturnsToStarterWithoutInstalling() {
        val release = CountDownLatch(1)
        val store = open {
            if (!release.await(15, TimeUnit.SECONDS)) throw IOException("Timed out")
        }
        try {
            ui.onNodeWithText("Download").performClick()
            ui.waitUntil(10_000) { requests.get() == 1 }
            awaitButton("Cancel download")
            ui.onNodeWithText("DOWNLOADING · 0%").assertIsDisplayed()
            ui.onNodeWithText("Cancel download").performClick()
        } finally {
            release.countDown()
        }
        awaitButton("Download")
        assertFalse(store.installed())
        assertFalse(store.active())
        assertFalse(dismissed)
    }
}
