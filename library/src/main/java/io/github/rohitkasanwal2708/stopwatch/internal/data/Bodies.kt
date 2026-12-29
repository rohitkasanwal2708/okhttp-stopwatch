package io.github.rohitkasanwal2708.stopwatch.internal.data

import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyNote
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyText
import okhttp3.Headers
import okhttp3.MediaType
import okhttp3.Request
import okio.Buffer
import okio.GzipSource
import okio.Sink
import okio.Timeout
import okio.buffer
import java.io.EOFException
import java.io.IOException
import java.util.Locale

/** Turns headers and bodies into the text that is stored. All of it runs on the background queue. */
internal object Bodies {
    const val HIDDEN = "<hidden>"

    fun headers(
        headers: Headers,
        settings: HttpStopwatchConfig,
    ): List<Pair<String, String>> =
        headers.map { (name, value) -> name to if (name.lowercase(Locale.US) in settings.redactedHeaders) HIDDEN else value }

    /** True for text, false for bytes that are not worth copying, null when only the bytes can tell. */
    fun isText(type: MediaType?): Boolean? {
        if (type == null) return null
        val subtype = type.subtype.lowercase(Locale.US)
        return when {
            type.type == "text" || TEXT_SUBTYPES.any { it in subtype } -> true
            type.type in BINARY_TYPES || subtype in BINARY_SUBTYPES -> false
            else -> null
        }
    }

    /** The body of [request], written once more into memory, up to the size limit. */
    fun requestBody(
        request: Request,
        settings: HttpStopwatchConfig,
    ): BodyText {
        val body = request.body ?: return BodyText(null, BodyNote.EMPTY)
        val type = body.contentType()
        val contentType = type?.toString()
        val length = runCatching { body.contentLength() }.getOrDefault(-1L).takeIf { it >= 0 }
        return when {
            !settings.captureBodies -> BodyText(null, BodyNote.OFF, contentType, length)
            length == 0L -> BodyText(null, BodyNote.EMPTY, contentType, 0)
            body.isOneShot() || body.isDuplex() -> BodyText(null, BodyNote.ONE_SHOT, contentType, length)
            isText(type) == false || request.header("Content-Encoding") != null -> BodyText(null, BodyNote.NOT_TEXT, contentType, length)
            else -> {
                val (copy, isCut) = writeLimited(settings.maxBodyBytes) { body.writeTo(it) } ?: return BodyText(null, BodyNote.ONE_SHOT, contentType, length)
                text(copy, isCut, type, length ?: copy.size.takeIf { !isCut }, settings)
            }
        }
    }

    /** What the app read of an answer's body, [captured] up to the size limit out of [total] bytes. */
    fun responseBody(
        captured: Buffer,
        total: Long,
        isCut: Boolean,
        type: MediaType?,
        encoding: String?,
        settings: HttpStopwatchConfig,
    ): BodyText {
        val contentType = type?.toString()
        if (total == 0L) return BodyText(null, if (isCut) BodyNote.NOT_READ else BodyNote.EMPTY, contentType, 0)
        return when (encoding?.lowercase(Locale.US)) {
            null, "", "identity" -> text(captured, isCut, type, total, settings)
            // Only when the app asked for gzip itself; otherwise OkHttp has unpacked it already.
            "gzip" -> {
                val unpacked = Buffer()
                // A copy that was cut ends in the middle of the stream: what came out before that is still good.
                val isWhole = runCatching { GzipSource(captured).use { unpacked.writeAll(it) } }.isSuccess
                text(unpacked, isCut || !isWhole, type, total, settings)
            }
            else -> BodyText(null, BodyNote.ENCODED, contentType, total)
        }
    }

    /** `POST /graphql (HomeFeed)` for a GraphQL request that names its operation, else null. */
    fun graphQlName(request: Request): String? {
        val body = request.body ?: return null
        if (!request.url.encodedPath.trimEnd('/').endsWith("graphql", ignoreCase = true)) return null
        if (body.isOneShot() || body.isDuplex()) return null
        val (copy, _) = writeLimited(GRAPHQL_PROBE_BYTES) { body.writeTo(it) } ?: return null
        val operation = OPERATION_NAME.find(copy.readUtf8())?.groupValues?.get(1) ?: return null
        return "${request.method} ${request.url.encodedPath} ($operation)"
    }

    private fun text(
        data: Buffer,
        isCut: Boolean,
        type: MediaType?,
        bytes: Long?,
        settings: HttpStopwatchConfig,
    ): BodyText {
        val contentType = type?.toString()
        if (isText(type) == false || (isText(type) == null && !data.isProbablyText())) return BodyText(null, BodyNote.NOT_TEXT, contentType, bytes)
        val text = runCatching { data.readString(type?.charset() ?: Charsets.UTF_8) }.getOrNull() ?: return BodyText(null, BodyNote.NOT_TEXT, contentType, bytes)
        return BodyText(redact(text, settings), if (isCut) BodyNote.CUT else BodyNote.COMPLETE, contentType, bytes)
    }

    private fun redact(
        text: String,
        settings: HttpStopwatchConfig,
    ): String {
        val fields = settings.redactedJsonFields
        if (fields.isEmpty()) return text
        val pattern = redactor?.takeIf { it.first === fields }?.second ?: jsonFields(fields).also { redactor = fields to it }
        return pattern.replace(text) { "\"${it.groupValues[1]}\":\"$HIDDEN\"" }
    }

    private fun jsonFields(names: Set<String>) =
        Regex("\"(" + names.joinToString("|") { Regex.escape(it) } + ")\"\\s*:\\s*(\"(?:[^\"\\\\]|\\\\.)*\"|[^,}\\]\\s]+)")

    /** Null when writing failed; the flag is true when the limit cut it short. */
    private fun writeLimited(
        limit: Long,
        write: (okio.BufferedSink) -> Unit,
    ): Pair<Buffer, Boolean>? {
        val out = Buffer()
        return try {
            val sink = LimitedSink(out, limit).buffer()
            write(sink)
            sink.flush()
            out to false
        } catch (reached: LimitReached) {
            out to true
        } catch (failed: Exception) {
            null
        }
    }

    /** As OkHttp's own logging does it: text has no control characters in its first few letters. */
    private fun Buffer.isProbablyText(): Boolean =
        try {
            val prefix = Buffer()
            copyTo(prefix, 0, size.coerceAtMost(PROBE_BYTES))
            var isText = true
            var read = 0
            while (isText && read++ < PROBE_CHARS && !prefix.exhausted()) {
                val codePoint = prefix.readUtf8CodePoint()
                isText = !(Character.isISOControl(codePoint) && !Character.isWhitespace(codePoint))
            }
            isText
        } catch (cutInsideALetter: EOFException) {
            false
        }

    private class LimitedSink(
        private val out: Buffer,
        private val limit: Long,
    ) : Sink {
        override fun write(
            source: Buffer,
            byteCount: Long,
        ) {
            val room = limit - out.size
            if (byteCount > room) {
                if (room > 0) out.write(source, room)
                throw LimitReached()
            }
            out.write(source, byteCount)
        }

        override fun flush() = Unit

        override fun timeout(): Timeout = Timeout.NONE

        override fun close() = Unit
    }

    private class LimitReached : IOException()

    private var redactor: Pair<Set<String>, Regex>? = null
    private val TEXT_SUBTYPES = listOf("json", "xml", "html", "javascript", "x-www-form-urlencoded", "graphql", "csv", "yaml", "event-stream")
    private val BINARY_TYPES = setOf("image", "audio", "video", "font")
    private val BINARY_SUBTYPES = setOf("octet-stream", "pdf", "zip", "gzip", "protobuf", "x-protobuf", "grpc")
    private val OPERATION_NAME = Regex("\"operationName\"\\s*:\\s*\"([A-Za-z0-9_]{1,80})\"")
    private const val PROBE_BYTES = 64L
    private const val PROBE_CHARS = 16
    private const val GRAPHQL_PROBE_BYTES = 64 * 1024L
}
