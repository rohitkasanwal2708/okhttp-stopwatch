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
public class HttpStopwatchConfig private constructor(builder: Builder) {
    /**
     * The state the app starts in. False turns the stopwatch off: no call is timed and nothing is
     * created or kept. [HttpStopwatch.setEnabled] changes it while the app runs.
     */
    public val enabled: Boolean = builder.enabled

    /** How many calls are kept. The oldest leave first. */
    public val maxCalls: Int = builder.maxCalls

    /** How many of the kept calls may be of one API, so a chatty API cannot push the others out. */
    public val maxCallsPerApi: Int = builder.maxCallsPerApi

    /** A call older than this is deleted. */
    public val keepForMillis: Long = builder.keepForMillis

    /** The most the kept headers and bodies may take on disk. Over it, the oldest bodies are dropped; their timings stay. */
    public val maxStorageBytes: Long = builder.maxStorageBytes

    /** False keeps timings and headers only: no request or response body is copied or stored. */
    public val captureBodies: Boolean = builder.captureBodies

    /** A body is kept up to this size; the rest is cut. */
    public val maxBodyBytes: Long = builder.maxBodyBytes

    /** Requests the stopwatch leaves alone: not timed, not stored. Null ignores none. */
    public val ignore: RequestMatcher? = builder.ignore

    /** Header names, in lower case, whose values are never stored or shown; they read `<hidden>`. */
    public val redactedHeaders: Set<String> = builder.redactedHeaders.toSet()

    /** JSON field names whose values are replaced by `<hidden>` in stored bodies. */
    public val redactedJsonFields: Set<String> = builder.redactedJsonFields.toSet()

    /** From this total time a call is shown as slow, and the "Over …" filter of the list keeps it. */
    public val slowCallMillis: Long = builder.slowCallMillis

    /** Tag of the one logcat line per call. Null writes no line. */
    public val logTag: String? = builder.logTag

    /** Names the API of a request. Null uses the method and the path, with ids replaced by `{id}`. */
    public val apiNamer: ApiNamer? = builder.apiNamer

    /** True names a GraphQL call after its operation, `POST /graphql (HomeFeed)`, when [apiNamer] gives no name. */
    public val graphQlOperationNames: Boolean = builder.graphQlOperationNames

    /** Says which requests may be sent again from the screen. Null allows only GET and HEAD. */
    public val safeToRepeat: RequestMatcher? = builder.safeToRepeat

    /** Marks the app's token refresh call, so calls that waited for it stay out of the averages. */
    public val tokenRefreshRequests: RequestMatcher? = builder.tokenRefreshRequests

    /** True shows a quiet notification with the latest call; a tap opens the screen. */
    public val showNotification: Boolean = builder.showNotification

    /** Picks requests, for example by their path. Keep it quick: it can run on the thread of the call. */
    public fun interface RequestMatcher {
        public fun matches(request: Request): Boolean
    }

    /** Gives a request the name its calls are grouped under. Called on a background thread. */
    public fun interface ApiNamer {
        public fun nameOf(request: Request): String?
    }

    public class Builder {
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
        internal var apiNamer: ApiNamer? = null
        internal var graphQlOperationNames = false
        internal var safeToRepeat: RequestMatcher? = null
        internal var tokenRefreshRequests: RequestMatcher? = null
        internal var showNotification = false

        public fun enabled(enabled: Boolean): Builder = apply { this.enabled = enabled }

        public fun maxCalls(maxCalls: Int): Builder = apply { this.maxCalls = maxCalls.coerceIn(1, MAX_CALLS_LIMIT) }

        public fun maxCallsPerApi(maxCallsPerApi: Int): Builder = apply { this.maxCallsPerApi = maxCallsPerApi.coerceIn(1, MAX_CALLS_LIMIT) }

        public fun keepFor(
            duration: Long,
            unit: TimeUnit,
        ): Builder = apply { keepForMillis = unit.toMillis(duration).coerceAtLeast(MIN_KEEP_FOR_MILLIS) }

        public fun maxStorageBytes(maxStorageBytes: Long): Builder = apply { this.maxStorageBytes = maxStorageBytes.coerceAtLeast(0) }

        public fun captureBodies(captureBodies: Boolean): Builder = apply { this.captureBodies = captureBodies }

        public fun maxBodyBytes(maxBodyBytes: Long): Builder = apply { this.maxBodyBytes = maxBodyBytes.coerceIn(0, MAX_BODY_BYTES_LIMIT) }

        public fun ignore(ignore: RequestMatcher?): Builder = apply { this.ignore = ignore }

        public fun redactHeaders(vararg names: String): Builder = apply { names.forEach { redactedHeaders += it.lowercase() } }

        public fun redactJsonFields(vararg names: String): Builder = apply { redactedJsonFields += names }

        public fun slowCallMillis(slowCallMillis: Long): Builder = apply { this.slowCallMillis = slowCallMillis.coerceAtLeast(1) }

        public fun logTag(logTag: String?): Builder = apply { this.logTag = logTag }

        public fun apiNamer(apiNamer: ApiNamer?): Builder = apply { this.apiNamer = apiNamer }

        public fun graphQlOperationNames(enabled: Boolean): Builder = apply { graphQlOperationNames = enabled }

        public fun safeToRepeat(safeToRepeat: RequestMatcher?): Builder = apply { this.safeToRepeat = safeToRepeat }

        public fun tokenRefreshRequests(tokenRefreshRequests: RequestMatcher?): Builder = apply { this.tokenRefreshRequests = tokenRefreshRequests }

        public fun showNotification(show: Boolean): Builder = apply { showNotification = show }

        /** For apps that must not store user data: no bodies, and the login headers read `<hidden>`. */
        public fun timingsOnly(): Builder = apply {
            captureBodies = false
            redactedHeaders += LOGIN_HEADERS
        }

        public fun build(): HttpStopwatchConfig = HttpStopwatchConfig(this)
    }

    public companion object {
        public const val DEFAULT_MAX_CALLS: Int = 200
        public const val DEFAULT_MAX_CALLS_PER_API: Int = 50
        public const val DEFAULT_KEEP_FOR_MILLIS: Long = 7 * 24 * 60 * 60 * 1000L
        public const val DEFAULT_MAX_STORAGE_BYTES: Long = 20L * 1024 * 1024
        public const val DEFAULT_MAX_BODY_BYTES: Long = 250_000L
        public const val DEFAULT_SLOW_CALL_MILLIS: Long = 1_000L
        public const val DEFAULT_LOG_TAG: String = "HttpStopwatch"

        /** Lower case. Their values are always hidden in a file that is shared, as a file gets passed on. */
        @JvmField
        public val LOGIN_HEADERS: Set<String> = setOf("authorization", "cookie", "proxy-authorization", "set-cookie")

        private const val MAX_CALLS_LIMIT = 2_000
        private const val MIN_KEEP_FOR_MILLIS = 60_000L

        // Two bodies of this size still fit the 2 MB that Android reads from one database row.
        private const val MAX_BODY_BYTES_LIMIT = 500_000L
    }
}
