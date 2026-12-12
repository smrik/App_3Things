package com.example

import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ai.LocalCoach
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalCoachDeviceTest {
    @Test fun firstUseAndRepeatedSuggestionsWithPackagedAssets() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val samples = listOf(
            "Book a dentist appointment" to "appointment", "Pay the electricity bill" to "pay",
            "Clean up the kitchen" to "tidy", "Pack for the weekend" to "pack",
        )
        val before = Debug.getPss()
        val start = SystemClock.elapsedRealtimeNanos()
        val coach = LocalCoach(context)
        val first = runBlocking { coach.suggest(samples.first().first) }
        val coldMs = (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000
        assertEquals(3, first.steps.size)
        assertEquals("appointment", first.category)
        val times = runBlocking {
            List(40) { index ->
                val (title, category) = samples[index % samples.size]
                val time = SystemClock.elapsedRealtimeNanos()
                val suggestion = coach.suggest(title)
                val elapsed = SystemClock.elapsedRealtimeNanos() - time
                assertEquals(category, suggestion.category)
                elapsed / 1_000
            }.sorted()
        }
        val after = Debug.getPss()
        val model = if (coach.store.active()) "8M" else "2M"
        val measurement = "Potion $model on ${Build.MODEL} API ${Build.VERSION.SDK_INT}, " +
            "load and first suggestion $coldMs ms, warm median ${times[20]} us, " +
            "process PSS before/after $before/$after KiB"
        instrumentation.sendStatus(0, Bundle().apply { putString("stream", "\n$measurement\n") })
    }
}
