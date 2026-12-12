package com.example.ai

import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlin.system.measureNanoTime
import org.junit.Assert.*
import org.junit.Test

class PotionTest {
    private val source = File("src/main/assets/coach")
    private val starter = source.resolve("potion-2m.safetensors")
    private val vocabulary = source.resolve("vocab.txt")
    private val actions = source.resolve("actions.tsv")
    private val cases = File("src/test/resources/coach")

    @Test fun bundledFilesMatchPublishedWeightsAndReferenceEmbedding() {
        assertEquals("f95ffde02ad06f63ae38eb9d400038cd5ccaf8411ec3cb650c6025113f96cbb8", digest(starter))
        assertEquals("1394523a67ddd404a825428018c0582a6998bcfa044ecbcbf1f4d71adb94c61c", digest(vocabulary))
        val encoder = PotionEncoder(vocabulary.readLines(), ByteBuffer.wrap(starter.readBytes()))
        val title = "Book a dentist appointment"
        assertEquals(listOf(1344, 43, 23391, 5104), encoder.tokenIds(title))
        assertArrayEquals(floatArrayOf(.21578117f, .16518433f, -.03734753f, .20009193f),
            encoder.encode(title).copyOf(4), .00001f)
        assertEquals(encoder.tokenIds("Cafe"), encoder.tokenIds("CAFÉ"))
        val coach = ActionMatcher(encoder, actions.readLines())
        assertEquals("Find the dentist’s phone number or booking page.", coach.suggest(title).steps.first())
        assertEquals("generic", coach.suggest("   ").category)
        assertEquals("generic", coach.suggest("x".repeat(65536)).category)
        assertEquals("pay", coach.suggest("Pay the electricity bill").category)
    }

    private fun digest(file: File) = MessageDigest.getInstance("SHA-256")
        .digest(file.readBytes()).joinToString("") { "%02x".format(it) }

    @Test fun measureMatchingOnSyntheticTitles() {
        benchmark(starter, "2m")
        // Supply the optional public weights locally to run the same benchmark offline.
        val optional = File("build/coach/potion-8m.safetensors")
        if (optional.exists()) {
            assertEquals(potion8M.sha256, digest(optional))
            benchmark(optional, "8m")
        }
    }

    private fun benchmark(file: File, id: String) {
        lateinit var coach: TaskCoach
        val cold = measureNanoTime {
            val engine = PotionEncoder(vocabulary.readLines(), ByteBuffer.wrap(file.readBytes()))
            coach = ActionMatcher(engine, actions.readLines())
        }
        // The device smoke test exercises the same four tasks on the chosen model.
        assertEquals("appointment", coach.suggest("Book a dentist appointment").category)
        assertEquals("pay", coach.suggest("Pay the electricity bill").category)
        assertEquals("tidy", coach.suggest("Clean up the kitchen").category)
        assertEquals("pack", coach.suggest("Pack for the weekend").category)
        // A backlog calls for one small decision before composing a message.
        for (title in listOf("Finally deal with those emails", "Catch up on email", "Sort my inbox")) {
            val suggestion = coach.suggest(title)
            assertEquals("$id: $title", "triage", suggestion.category)
            assertEquals("Open the most recent unread email.", suggestion.steps.first())
        }
        assertEquals("message", coach.suggest("Reply to an email").category)
        assertEquals("message", coach.suggest("Email landlord").category)
        assertEquals("generic", coach.suggest("Finally deal with that thing").category)
        val report = File("build/reports/coach/$id.tsv")
        report.parentFile?.mkdirs()
        report.printWriter().use { out ->
            out.println("set\texpected\tmatched\ttitle\tfirst step")
            for (set in listOf("development", "calibration", "validation")) {
                val titles = cases.resolve("$set.tsv").readLines()
                var correct = 0
                val elapsed = titles.map { row ->
                    val (expected, title) = row.split('\t')
                    lateinit var result: Suggestion
                    val time = measureNanoTime { result = coach.suggest(title) }
                    assertEquals(3, result.steps.distinct().size)
                    assertTrue(result.steps.all { it.isNotBlank() })
                    if (expected == result.category) correct++
                    out.println("$set\t$expected\t${result.category}\t$title\t${result.steps.first()}")
                    time
                }.sorted()
                println("$id $set $correct/${titles.size} matches, cold load ${cold / 1000000} ms, " +
                    "median ${elapsed[elapsed.size / 2] / 1000} us, p95 ${elapsed[(elapsed.size - 1) * 95 / 100] / 1000} us")
                assertTrue("Unexpected matching regression on $set", correct >= titles.size * .70)
            }
        }
    }
}
