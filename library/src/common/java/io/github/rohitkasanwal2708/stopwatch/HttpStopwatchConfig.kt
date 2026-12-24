package io.github.rohitkasanwal2708.stopwatch

import okhttp3.Request

/**
 * Optional settings of the HTTP Stopwatch. Every value has a default, so an app that is happy with
 * the defaults never builds one. Build it with [Builder] and hand it to [HttpStopwatch.configure]
 * before the first API call.
 *
 * This file is compiled into both the real library and the no-op one, so the two can never differ.
 */
class HttpStopwatchConfig private constructor(builder: Builder) {
    /** False turns the profiler off: no call is timed and nothing is created or kept. */
    val enabled: Boolean = builder.enabled

    /** How many calls are kept, in memory and on disk. The oldest leave first. */
    val maxCalls: Int = builder.maxCalls

    /** How many of the kept calls may be of one API, so a chatty API cannot push the others out. */
    val maxCallsPerApi: Int = builder.maxCallsPerApi

    /** The file is written once, this long after the last call of a burst. */
    val saveDelayMillis: Long = builder.saveDelayMillis

    /** From this total time a call is shown as slow, and the "Over …" filter of the list keeps it. */
    val slowCallMillis: Long = builder.slowCallMillis

    /**
     * True, the default, keeps the values of [sensitiveHeaders] in the cURL text, so the command runs as
     * it is. False replaces them with `<hidden>`.
     */
    val showSensitiveHeaders: Boolean = builder.showSensitiveHeaders

    /** Header names, in lower case, whose values are hidden in a shared HAR file, and in the cURL text when [showSensitiveHeaders] is off. */
    val sensitiveHeaders: Set<String> = builder.sensitiveHeaders.toSet()

    /** Tag of the one logcat line per call. Null writes no line. */
    val logTag: String? = builder.logTag

    /** Names the API of a request. Null uses the method and the path, with ids replaced by `{id}`. */
    val apiName: ApiNamer? = builder.apiName

    /** Says which requests may be sent again from the screen. Null allows only GET and HEAD. */
    val safeToRepeat: RequestMatcher? = builder.safeToRepeat

    /** Marks the app's token refresh call, so calls that waited for it stay out of the averages. */
    val tokenRefresh: RequestMatcher? = builder.tokenRefresh

    /** Picks requests, for example by their path. Called on a background thread. */
    fun interface RequestMatcher {
        fun matches(request: Request): Boolean
    }

    /** Gives a request the name its calls are grouped under. Called on a background thread. */
    fun interface ApiNamer {
        fun nameOf(request: Request): String
    }

    class Builder {
        internal var enabled = true
        internal var maxCalls = DEFAULT_MAX_CALLS
        internal var maxCallsPerApi = DEFAULT_MAX_CALLS_PER_API
        internal var saveDelayMillis = DEFAULT_SAVE_DELAY_MILLIS
        internal var slowCallMillis = DEFAULT_SLOW_CALL_MILLIS
        internal var showSensitiveHeaders = true
        internal val sensitiveHeaders = DEFAULT_SENSITIVE_HEADERS.toMutableSet()
        internal var logTag: String? = DEFAULT_LOG_TAG
        internal var apiName: ApiNamer? = null
        internal var safeToRepeat: RequestMatcher? = null
        internal var tokenRefresh: RequestMatcher? = null

        fun enabled(enabled: Boolean) = apply { this.enabled = enabled }

        fun maxCalls(maxCalls: Int) = apply { this.maxCalls = maxCalls.coerceIn(1, MAX_CALLS_LIMIT) }

        fun maxCallsPerApi(maxCallsPerApi: Int) = apply { this.maxCallsPerApi = maxCallsPerApi.coerceIn(1, MAX_CALLS_LIMIT) }

        fun saveDelayMillis(saveDelayMillis: Long) = apply { this.saveDelayMillis = saveDelayMillis.coerceAtLeast(0) }

        fun slowCallMillis(slowCallMillis: Long) = apply { this.slowCallMillis = slowCallMillis.coerceAtLeast(1) }

        fun showSensitiveHeaders(show: Boolean) = apply { this.showSensitiveHeaders = show }

        /** One more header whose value is hidden where the default four are. */
        fun addSensitiveHeader(name: String) = apply { sensitiveHeaders += name.lowercase() }

        fun logTag(logTag: String?) = apply { this.logTag = logTag }

        fun apiName(apiName: ApiNamer?) = apply { this.apiName = apiName }

        fun safeToRepeat(safeToRepeat: RequestMatcher?) = apply { this.safeToRepeat = safeToRepeat }

        fun tokenRefresh(tokenRefresh: RequestMatcher?) = apply { this.tokenRefresh = tokenRefresh }

        fun build() = HttpStopwatchConfig(this)
    }

    companion object {
        const val DEFAULT_MAX_CALLS = 50
        const val DEFAULT_MAX_CALLS_PER_API = 15
        const val DEFAULT_SAVE_DELAY_MILLIS = 2_000L
        const val DEFAULT_SLOW_CALL_MILLIS = 1_000L
        const val DEFAULT_LOG_TAG = "HttpStopwatch"

        /** Lower case, as HTTP header names do not care about case. */
        @JvmField
        val DEFAULT_SENSITIVE_HEADERS: Set<String> = setOf("authorization", "cookie", "proxy-authorization", "set-cookie")

        private const val MAX_CALLS_LIMIT = 500
    }
}
