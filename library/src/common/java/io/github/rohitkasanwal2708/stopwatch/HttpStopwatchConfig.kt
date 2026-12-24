package io.github.rohitkasanwal2708.stopwatch

import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Optional settings of the HTTP Stopwatch. Every value has a default, so an app that is happy with
 * the defaults never builds one. Build it with [Builder] and hand it to [HttpStopwatch.configure]
 * before the first API call.
 *
 * This file is compiled into both the real library and the no-op one, so the two can never differ.
 */
class HttpStopwatchConfig private constructor(builder: Builder) {
    /** False turns the stopwatch off: no call is timed and nothing is created or kept. */
    val enabled: Boolean = builder.enabled

    /** How many calls are kept. The oldest leave first. */
    val maxCalls: Int = builder.maxCalls

    /** How many of the kept calls may be of one API, so a chatty API cannot push the others out. */
    val maxCallsPerApi: Int = builder.maxCallsPerApi

    /** A call older than this is deleted. */
    val keepForMillis: Long = builder.keepForMillis

    /** The most the kept headers and bodies may take on disk. Over it, the oldest bodies are dropped; their timings stay. */
    val maxStorageBytes: Long = builder.maxStorageBytes

    /** False keeps timings and headers only: no request or response body is copied or stored. */
    val captureBodies: Boolean = builder.captureBodies

    /** A body is kept up to this size; the rest is cut. */
    val maxBodyBytes: Long = builder.maxBodyBytes

    /** Requests the stopwatch leaves alone: not timed, not stored. Null ignores none. */
    val ignore: RequestMatcher? = builder.ignore

    /** Header names, in lower case, whose values are never stored or shown; they read `<hidden>`. */
    val redactedHeaders: Set<String> = builder.redactedHeaders.toSet()

    /** JSON field names whose values are replaced by `<hidden>` in stored bodies. */
    val redactedJsonFields: Set<String> = builder.redactedJsonFields.toSet()

    /** From this total time a call is shown as slow, and the "Over …" filter of the list keeps it. */
    val slowCallMillis: Long = builder.slowCallMillis

    /** Tag of the one logcat line per call. Null writes no line. */
    val logTag: String? = builder.logTag

    /** Names the API of a request. Null uses the method and the path, with ids replaced by `{id}`. */
    val apiName: ApiNamer? = builder.apiName

    /** True names a GraphQL call after its operation, `POST /graphql (HomeFeed)`, when [apiName] gives no name. */
    val graphQlOperationNames: Boolean = builder.graphQlOperationNames

    /** Says which requests may be sent again from the screen. Null allows only GET and HEAD. */
    val safeToRepeat: RequestMatcher? = builder.safeToRepeat

    /** Marks the app's token refresh call, so calls that waited for it stay out of the averages. */
    val tokenRefresh: RequestMatcher? = builder.tokenRefresh

    /** True shows a quiet notification with the latest call; a tap opens the screen. */
    val notification: Boolean = builder.notification

    /** Picks requests, for example by their path. Keep it quick: it can run on the thread of the call. */
    fun interface RequestMatcher {
        fun matches(request: Request): Boolean
    }

    /** Gives a request the name its calls are grouped under. Called on a background thread. */
    fun interface ApiNamer {
        fun nameOf(request: Request): String?
    }

    class Builder {
        internal var enabled = true
        internal var maxCalls = DEFAULT_MAX_CALLS
        internal var maxCallsPerApi = DEFAULT_MAX_CALLS_PER_API
        internal var keepForMillis = DEFAULT_KEEP_FOR_MILLIS
        internal var maxStorageBytes = DEFAULT_MAX_STORAGE_BYTES
        internal var captureBodies = true
        internal var maxBodyBytes = DEFAULT_MAX_BODY_BYTES
        internal var ignore: RequestMatcher? = null
        internal val redactedHeaders = mutableSetOf<String>()
        internal val redactedJsonFields = mutableSetOf<String>()
        internal var slowCallMillis = DEFAULT_SLOW_CALL_MILLIS
        internal var logTag: String? = DEFAULT_LOG_TAG
        internal var apiName: ApiNamer? = null
        internal var graphQlOperationNames = false
        internal var safeToRepeat: RequestMatcher? = null
        internal var tokenRefresh: RequestMatcher? = null
        internal var notification = false

        fun enabled(enabled: Boolean) = apply { this.enabled = enabled }

        fun maxCalls(maxCalls: Int) = apply { this.maxCalls = maxCalls.coerceIn(1, MAX_CALLS_LIMIT) }

        fun maxCallsPerApi(maxCallsPerApi: Int) = apply { this.maxCallsPerApi = maxCallsPerApi.coerceIn(1, MAX_CALLS_LIMIT) }

        fun keepFor(
            duration: Long,
            unit: TimeUnit,
        ) = apply { keepForMillis = unit.toMillis(duration).coerceAtLeast(MIN_KEEP_FOR_MILLIS) }

        fun maxStorageBytes(maxStorageBytes: Long) = apply { this.maxStorageBytes = maxStorageBytes.coerceAtLeast(0) }

        fun captureBodies(captureBodies: Boolean) = apply { this.captureBodies = captureBodies }

        fun maxBodyBytes(maxBodyBytes: Long) = apply { this.maxBodyBytes = maxBodyBytes.coerceIn(0, MAX_BODY_BYTES_LIMIT) }

        fun ignore(ignore: RequestMatcher?) = apply { this.ignore = ignore }

        fun redactHeaders(vararg names: String) = apply { names.forEach { redactedHeaders += it.lowercase() } }

        fun redactJsonFields(vararg names: String) = apply { redactedJsonFields += names }

        fun slowCallMillis(slowCallMillis: Long) = apply { this.slowCallMillis = slowCallMillis.coerceAtLeast(1) }

        fun logTag(logTag: String?) = apply { this.logTag = logTag }

        fun apiName(apiName: ApiNamer?) = apply { this.apiName = apiName }

        fun graphQlOperationNames(enabled: Boolean) = apply { graphQlOperationNames = enabled }

        fun safeToRepeat(safeToRepeat: RequestMatcher?) = apply { this.safeToRepeat = safeToRepeat }

        fun tokenRefresh(tokenRefresh: RequestMatcher?) = apply { this.tokenRefresh = tokenRefresh }

        fun notification(notification: Boolean) = apply { this.notification = notification }

        /** For apps that must not store user data: no bodies, and the login headers read `<hidden>`. */
        fun timingsOnly() = apply {
            captureBodies = false
            redactedHeaders += LOGIN_HEADERS
        }

        fun build() = HttpStopwatchConfig(this)
    }

    companion object {
        const val DEFAULT_MAX_CALLS = 200
        const val DEFAULT_MAX_CALLS_PER_API = 50
        const val DEFAULT_KEEP_FOR_MILLIS = 7 * 24 * 60 * 60 * 1000L
        const val DEFAULT_MAX_STORAGE_BYTES = 20L * 1024 * 1024
        const val DEFAULT_MAX_BODY_BYTES = 250_000L
        const val DEFAULT_SLOW_CALL_MILLIS = 1_000L
        const val DEFAULT_LOG_TAG = "HttpStopwatch"

        /** Lower case. Their values are always hidden in a file that is shared, as a file gets passed on. */
        @JvmField
        val LOGIN_HEADERS: Set<String> = setOf("authorization", "cookie", "proxy-authorization", "set-cookie")

        private const val MAX_CALLS_LIMIT = 2_000
        private const val MIN_KEEP_FOR_MILLIS = 60_000L

        // Two bodies of this size still fit the 2 MB that Android reads from one database row.
        private const val MAX_BODY_BYTES_LIMIT = 500_000L
    }
}
