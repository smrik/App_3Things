package com.example.ai

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

internal data class ModelSpec(val id: String, val url: String, val bytes: Long, val sha256: String) {
    init {
        require(id.matches(Regex("[a-zA-Z0-9_-][a-zA-Z0-9_.-]{0,99}")))
        require(url.toHttpUrl().isHttps)
        require(bytes > 0 && sha256.matches(Regex("[a-fA-F0-9]{64}")))
    }
}

internal class ModelStore(
    context: Context,
    private val spec: ModelSpec,
    private val client: Call.Factory = downloadClient,
) {
    private val root = File(context.noBackupFilesDir, "models")
    private val model = File(root, "${spec.id}-${spec.sha256.lowercase()}.bin")
    private val staging = File(root, "${model.name}.part")
    private val selection = AtomicFile(File(root, "active"))

    fun installedFile(): File = model

    // Only verified files are renamed to the content-addressed destination.
    fun installed(): Boolean = model.isFile && model.length() == spec.bytes

    private fun selected(): Boolean = try {
        selection.readFully().decodeToString() == model.name
    } catch (_: IOException) {
        false
    }

    fun active(): Boolean = synchronized(downloads) { installed() && selected() }

    fun setActive(active: Boolean) = synchronized(downloads) {
        if (!active) {
            if (selected()) selection.delete()
            return@synchronized
        }
        check(installed()) { "Download this model first." }
        val stream = selection.startWrite()
        try {
            stream.write(model.name.encodeToByteArray())
            selection.finishWrite(stream)
        } catch (failure: IOException) {
            selection.failWrite(stream)
            throw failure
        }
    }

    fun remove() {
        synchronized(downloads) {
            downloads[model]?.cancel()
            if (selected()) selection.delete()
            if (model.exists() && !model.delete()) throw IOException("Could not remove the model.")
            staging.delete()
        }
    }

    suspend fun download(onProgress: (Long) -> Unit) {
        val caller = currentCoroutineContext().minusKey(Job)
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url(spec.url).header("Accept-Encoding", "identity").build()
            val call = client.newCall(request)
            synchronized(downloads) {
                if (model in downloads) throw IOException("This model is already downloading.")
                downloads[model] = call
            }
            // Interrupt an in-flight read even when the server has stopped sending bytes.
            val cancellation = launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    call.cancel()
                }
            }
            try {
                if (!root.isDirectory && !root.mkdirs() && !root.isDirectory) throw IOException("Storage unavailable.")
                staging.delete() // Recover space after a process was stopped mid-download.
                if (root.usableSpace < spec.bytes) throw IOException("Free up space to download this model.")
                stream(call) { received -> withContext(caller) { onProgress(received) } }
                synchronized(downloads) {
                    coroutineContext.ensureActive()
                    if (call.isCanceled()) throw CancellationException("Download cancelled.")
                    if (!installed() && selected()) selection.delete()
                    if (!staging.renameTo(model)) throw IOException("Could not install the model.")
                }
            } catch (failure: IOException) {
                if (call.isCanceled()) throw CancellationException("Download cancelled.")
                throw failure
            } finally {
                cancellation.cancel()
                staging.delete()
                synchronized(downloads) { downloads.remove(model) }
            }
        }
    }

    private suspend fun stream(call: Call, progress: suspend (Long) -> Unit) {
        call.execute().use { response ->
            if (response.code != 200 || !response.request.url.isHttps) {
                throw IOException("Model download failed (HTTP ${response.code}).")
            }
            val body = response.body ?: throw IOException("Missing model data.")
            if (body.contentLength() >= 0 && body.contentLength() != spec.bytes) {
                throw IOException("Unexpected model size.")
            }
            val digest = MessageDigest.getInstance("SHA-256")
            val input = body.byteStream()
            val buffer = ByteArray(64 * 1024)
            var received = 0L
            var reported = 0L
            staging.outputStream().use { output ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count > spec.bytes - received) throw IOException("Unexpected model size.")
                    output.write(buffer, 0, count)
                    digest.update(buffer, 0, count)
                    received += count
                    if (received - reported >= 1024 * 1024 || received == spec.bytes) {
                        progress(received)
                        reported = received
                    }
                }
                if (received != spec.bytes) throw IOException("Incomplete model download.")
                val hash = digest.digest().joinToString("") { "%02x".format(it) }
                if (!hash.equals(spec.sha256, ignoreCase = true)) throw IOException("Model verification failed.")
                output.fd.sync()
            }
        }
    }

    private companion object {
        // Multiple dialogs or activities may refer to the same install.
        val downloads = mutableMapOf<File, Call>()
        val downloadClient by lazy {
            OkHttpClient.Builder().followSslRedirects(false).readTimeout(60, TimeUnit.SECONDS).build()
        }
    }
}
