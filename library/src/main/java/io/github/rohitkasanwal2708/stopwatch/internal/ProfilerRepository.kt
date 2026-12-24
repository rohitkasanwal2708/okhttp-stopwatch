package io.github.rohitkasanwal2708.stopwatch.internal

import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.RepeatableApi
import kotlinx.coroutines.flow.StateFlow

/** The recorded API calls, and the things a tester can do with them. What the screens talk to. */
internal interface ProfilerRepository {
    /** The last calls, newest first. Those saved before the app restarted arrive after [load]. */
    val calls: StateFlow<List<ApiCallTiming>>

    /** True when a client was attached, as only then its connections can be reached. */
    val canCloseConnections: Boolean

    /** True when the cURL text shows login headers, because the app asked for it. */
    val showsSensitiveHeaders: Boolean

    /** From this total time a call counts as slow. */
    val slowCallMillis: Long

    /** Reads the saved calls, once. */
    fun load()

    fun clear()

    /** The APIs called since the app started that are safe to send again, the last one first. */
    fun repeatableApis(): List<RepeatableApi>

    /**
     * Closes the open connections, so the next call does DNS, connect and TLS again. Waits for
     * running calls first, since a connection in use cannot be closed; false if one never ended.
     */
    suspend fun closeConnections(): Boolean

    /** True when [api] was called since the app started and sending it again changes nothing. */
    fun canRepeat(api: String): Boolean

    /** The last request to the API of [call] as a `curl` command. Null if the app has not sent one since it started. */
    fun curlOf(call: ApiCallTiming): String?

    /** [calls] as the text of a HAR file: times and sizes, login headers hidden. */
    fun harOf(calls: List<ApiCallTiming>): String

    /** Sends [api] again as the app last sent it. The answer is read and dropped; only its timing is kept. */
    suspend fun repeat(api: String)
}
