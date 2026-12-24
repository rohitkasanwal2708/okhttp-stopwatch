package io.github.rohitkasanwal2708.stopwatch.internal.data

import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.internal.report.HarRequest
import okhttp3.Request
import okhttp3.RequestBody
import okio.Buffer
import java.util.Locale

/**
 * What is kept of a request that went out, for "Copy as cURL". It is the whole request, login headers
 * included, so the command runs as it is. An app that turns `showSensitiveHeaders` off gets their values
 * replaced when this is made, so the token is then never kept.
 */
internal class SentRequest(
    private val method: String,
    private val url: String,
    private val headers: List<Pair<String, String>>,
    private val body: RequestBody?,
    /** The call this request was sent for. */
    val callId: Long = 0,
) {
    /** For an export that is shared as a file: the method, and the headers with every name in [hidden] masked, whatever the app's own setting. */
    fun forExport(hidden: Set<String>): HarRequest =
        HarRequest(method = method, headers = headers.map { (name, value) -> name to if (name.lowercase(Locale.US) in hidden) HIDDEN else value })

    /** The request as a `curl` command that can be pasted into a terminal. */
    fun toCurl(): String {
        val parts = mutableListOf("curl -X $method ${url.inQuotes()}")
        headers.forEach { (name, value) -> parts += "-H ${"$name: $value".inQuotes()}" }
        body?.let { body ->
            runCatching { Buffer().also(body::writeTo).readUtf8() }.getOrNull()?.let { parts += "--data-raw ${it.inQuotes()}" }
        }
        // Asks for a compressed answer as the app does, and prints it as text.
        parts += "--compressed"
        return parts.joinToString(" \\\n  ")
    }

    companion object {
        const val HIDDEN = "<hidden>"

        /** A body larger than this is left out of the command instead of being held in memory. */
        const val MAX_BODY_BYTES = 16 * 1024L

        fun of(
            request: Request,
            config: HttpStopwatchConfig,
            callId: Long = 0,
        ): SentRequest {
            val headers =
                request.headers.mapNotNull { (name, value) ->
                    val lowerName = name.lowercase(Locale.US)
                    when {
                        lowerName in LEFT_OUT_HEADERS -> null
                        !config.showSensitiveHeaders && lowerName in config.sensitiveHeaders -> name to HIDDEN
                        else -> name to value
                    }
                }
            val body =
                request.body?.takeIf { body ->
                    !body.isOneShot() && !body.isDuplex() && runCatching { body.contentLength() }.getOrDefault(-1L) in 0..MAX_BODY_BYTES
                }
            return SentRequest(request.method, request.url.toString(), headers, body, callId)
        }

        /** Inside single quotes a shell changes nothing, so only the quote itself needs care. */
        private fun String.inQuotes(): String = "'" + replace("'", "'\\''") + "'"

        /** curl writes the first four itself; the last two would get an empty "not changed" answer. */
        private val LEFT_OUT_HEADERS =
            setOf("host", "connection", "content-length", "accept-encoding", "if-none-match", "if-modified-since")
    }
}
