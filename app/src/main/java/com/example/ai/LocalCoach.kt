package com.example.ai

import android.content.Context
import java.io.DataInputStream
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal val potion8M = ModelSpec(
    "potion-8m",
    "https://huggingface.co/minishlab/potion-base-8M/resolve/bf8b056651a2c21b8d2565580b8569da283cab23/model.safetensors",
    30_236_760,
    "f65d0f325faadc1e121c319e2faa41170d3fa07d8c89abd48ca5358d9a223de2",
)

internal class LocalCoach(context: Context, val store: ModelStore = ModelStore(context, potion8M)) {
    private val assets = context.applicationContext.assets
    private val lock = Mutex()
    private var cached: Pair<Boolean, TaskCoach>? = null

    suspend fun suggest(title: String): Suggestion = withContext(Dispatchers.IO) {
        lock.withLock {
            val expanded = store.active()
            val coach = cached?.takeIf { it.first == expanded }?.second
                ?: load(expanded).also { cached = expanded to it }
            coach.suggest(title)
        }
    }

    suspend fun release() = lock.withLock { cached = null }

    private fun load(expanded: Boolean): TaskCoach {
        val weights = if (expanded) {
            FileInputStream(store.installedFile()).channel.use {
                it.map(FileChannel.MapMode.READ_ONLY, 0, potion8M.bytes)
            }
        } else {
            // Stream the exact bundled payload, including on devices with compressed assets.
            val buffer = ByteArray(7_559_256)
            DataInputStream(assets.open("coach/potion-2m.safetensors")).use { it.readFully(buffer) }
            ByteBuffer.wrap(buffer)
        }
        fun lines(name: String) = assets.open("coach/$name").bufferedReader().use { it.readLines() }
        return ActionMatcher(PotionEncoder(lines("vocab.txt"), weights), lines("actions.tsv"))
    }
}
