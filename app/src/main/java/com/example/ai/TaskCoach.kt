package com.example.ai

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.Normalizer
import java.util.Locale
import kotlin.math.sqrt

internal data class Suggestion(val category: String, val steps: List<String>)

internal fun interface TaskCoach {
    fun suggest(title: String): Suggestion
}

// The two pinned English Potion models have identical vocabularies and a single
// little-endian F32 matrix. No native runtime, network or model-supplied code.
internal class PotionEncoder(vocabulary: List<String>, weights: ByteBuffer) {
    private val tokens = vocabulary.withIndex().associate { it.value to it.index }
    private val data = weights.asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN)
    private val start = 88
    val dimensions = (data.limit() - start) / (vocabulary.size * Float.SIZE_BYTES)

    init {
        require(tokens.size == 29528 && dimensions in setOf(64, 256))
        require(data.getLong(0) == 80L && data.limit() == start + tokens.size * dimensions * Float.SIZE_BYTES)
        val header = ByteArray(80).also { data.position(8); data.get(it) }.decodeToString()
        require(header.contains("\"dtype\":\"F32\"") && header.contains("[29528,$dimensions]"))
    }

    private val accents = Regex("\\p{Mn}")
    private val words = Regex("""[\p{L}\p{M}\p{N}]+|[^\p{Z}\s\p{C}]""")
    private val englishWords = Regex("[a-z]+")

    // Bound the work on a pasted title. Keep the whole word only when every
    // greedy WordPiece matches. Potion skips unknowns and adds no special tokens.
    fun tokenIds(text: String): List<Int> {
        val normalized = accents.replace(
            Normalizer.normalize(text.take(512).lowercase(Locale.ROOT), Normalizer.Form.NFD), ""
        )
        val result = ArrayList<Int>()
        words.findAll(normalized).forEach { match ->
            val word = match.value
            if (word.length > 100) return@forEach
            val previous = result.size
            var i = 0
            while (i < word.length) {
                val prefix = if (i == 0) "" else "##"
                var j = word.length
                while (j > i && prefix + word.substring(i, j) !in tokens) j--
                if (i == j) {
                    result.subList(previous, result.size).clear()
                    break
                }
                result.add(tokens.getValue(prefix + word.substring(i, j)))
                i = j
            }
        }
        return result
    }

    fun opening(text: String): List<String> =
        englishWords.findAll(text.take(512).lowercase(Locale.ROOT)).take(3).map { it.value }.toList()

    fun encode(text: String): FloatArray {
        val vector = FloatArray(dimensions)
        for (id in tokenIds(text)) {
            var offset = start + id * dimensions * Float.SIZE_BYTES
            for (i in vector.indices) {
                vector[i] += data.getFloat(offset)
                offset += Float.SIZE_BYTES
            }
        }
        // Normalizing the sum yields the same unit vector as normalizing the mean.
        val norm = sqrt(dot(vector, vector))
        require(norm.isFinite())
        if (norm > 0) for (i in vector.indices) vector[i] /= norm
        return vector
    }
}

private fun dot(a: FloatArray, b: FloatArray): Float {
    var sum = 0f
    for (i in a.indices) sum += a[i] * b[i]
    return sum
}

internal class ActionMatcher(private val encoder: PotionEncoder, rows: List<String>) : TaskCoach {
    private class Example(val first: String, val vector: FloatArray)
    private class Group(val examples: List<Example>, val suggestion: Suggestion)
    private val groups = rows.map { line ->
        val fields = line.split('\t')
        require(fields.size == 5 && fields.none { it.isBlank() })
        val examples = fields[1].split('|').map { Example(it.substringBefore(' '), encoder.encode(it)) }
        Group(examples, Suggestion(fields[0], fields.drop(2)))
    }
    private val fallback = groups.single { it.suggestion.category == "generic" }.suggestion
    private val weakOpeners = setOf("a", "to", "put", "get", "make", "take", "do", "look", "check", "go")

    override fun suggest(title: String): Suggestion {
        val words = encoder.opening(title)
        if (words.isEmpty()) return fallback
        val sentence = encoder.encode(title)
        val opening = encoder.encode(words.joinToString(" "))
        val first = words.first().takeUnless { it in weakOpeners }
        var best = if (encoder.dimensions == 64) .45f else .38f
        var suggestion = fallback
        for (group in groups) {
            // Give the opening verb extra weight, so “call about a bill” and
            // “pay a bill” can lead to different first actions.
            val scores = group.examples.map { example ->
                .78f * dot(sentence, example.vector) + .22f * dot(opening, example.vector) +
                    (if (first == example.first) .12f else 0f)
            }.sortedDescending()
            val score = .7f * scores.first() + .3f * scores.take(3).average().toFloat()
            if (score > best) {
                best = score
                suggestion = group.suggestion
            }
        }
        return suggestion
    }
}
