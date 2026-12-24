package io.github.rohitkasanwal2708.stopwatch.internal.data

import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.Source
import okio.buffer
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Copies the answer's body while the app reads it. It never reads ahead and never waits: a stream
 * that goes on for ever, or a large download, passes through as before, and only the first bytes,
 * up to the size limit, are copied.
 */
internal class BodyCaptureInterceptor(
    private val isEnabled: () -> Boolean,
    private val recorder: () -> Recorder,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        // The app's call must fail exactly as it would without the stopwatch, so this is outside any catch.
        val response = chain.proceed(chain.request())
        if (!isEnabled()) return response
        return runCatching { recorder().capture(chain.call(), response) }.getOrDefault(response)
    }
}

/** The start of a body, filled on the thread that reads the answer and handed over once, at its end. */
internal class ResponseCapture(
    val contentType: MediaType?,
    val encoding: String?,
    private val limit: Long,
    private val onDone: (ResponseCapture) -> Unit,
) {
    val bytes = Buffer()

    /** Everything the app read, also what was over the limit. */
    var total = 0L
        private set

    /** True when the app stopped before the end of the body. */
    var endedEarly = false
        private set

    val isCut: Boolean
        get() = endedEarly || total > bytes.size

    private val isDone = AtomicBoolean()

    fun take(
        from: Buffer,
        offset: Long,
        count: Long,
    ) {
        total += count
        val room = limit - bytes.size
        if (room > 0) from.copyTo(bytes, offset, minOf(room, count))
    }

    fun done(early: Boolean) {
        if (!isDone.compareAndSet(false, true)) return
        endedEarly = early
        onDone(this)
    }
}

internal class TeeResponseBody(
    private val body: ResponseBody,
    private val capture: ResponseCapture,
) : ResponseBody() {
    private val tee: BufferedSource by lazy { TeeSource(body.source(), capture).buffer() }

    override fun contentType(): MediaType? = body.contentType()

    override fun contentLength(): Long = body.contentLength()

    override fun source(): BufferedSource = tee
}

private class TeeSource(
    source: Source,
    private val capture: ResponseCapture,
) : ForwardingSource(source) {
    override fun read(
        sink: Buffer,
        byteCount: Long,
    ): Long {
        val read =
            try {
                super.read(sink, byteCount)
            } catch (failed: IOException) {
                capture.done(early = true)
                throw failed
            }
        if (read == -1L) {
            capture.done(early = false)
        } else {
            capture.take(sink, sink.size - read, read)
        }
        return read
    }

    override fun close() {
        capture.done(early = true)
        super.close()
    }
}
