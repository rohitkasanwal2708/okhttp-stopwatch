package io.github.rohitkasanwal2708.stopwatch.internal

import io.github.rohitkasanwal2708.stopwatch.internal.model.Baseline
import io.github.rohitkasanwal2708.stopwatch.internal.model.Mark
import io.github.rohitkasanwal2708.stopwatch.internal.model.CallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.Exchange
import io.github.rohitkasanwal2708.stopwatch.internal.model.RepeatableApi
import io.github.rohitkasanwal2708.stopwatch.internal.model.RunningCall
import kotlinx.coroutines.flow.StateFlow

/** The recorded API calls, and the things a tester can do with them. What the screens talk to. */
internal interface StopwatchRepository {
    /** The calls that have ended, newest first. Read from the store while someone collects it. */
    val calls: StateFlow<List<CallTiming>>

    /** The calls that have started and not ended yet. */
    val running: StateFlow<List<RunningCall>>

    /** True when a client was attached, as only then its connections can be reached. */
    val canCloseConnections: Boolean

    /** From this total time a call counts as slow. */
    val slowCallMillis: Long

    fun clear()

    /** The moments the app named with `HttpStopwatch.mark`, oldest first. */
    fun marks(): List<Mark>

    /** The medians saved with "Set baseline". Null when none is saved. */
    suspend fun baseline(): Baseline?

    /** False when it could not be saved. */
    suspend fun saveBaseline(baseline: Baseline): Boolean

    suspend fun clearBaseline()

    /** The APIs called since the app started that are safe to send again, the last one first. */
    fun repeatableApis(): List<RepeatableApi>

    /**
     * Closes the open connections, so the next call does DNS, connect and TLS again. Waits for
     * running calls first, since a connection in use cannot be closed; false if one never ended.
     */
    suspend fun closeConnections(): Boolean

    /** True when [api] was called since the app started and sending it again changes nothing. */
    fun canRepeat(api: String): Boolean

    /** True when [exchange] holds all of a request that only reads, so it can be sent again from the store alone. */
    fun canRepeat(exchange: Exchange): Boolean

    /** Sends the kept request of [exchange] again, on the client that was attached last. */
    suspend fun repeat(exchange: Exchange)

    /** What the call sent and got back, read from the store. Null when nothing of it is kept. */
    suspend fun exchangeOf(callId: Long): Exchange?

    /** [calls] as the text of a HAR file, with the kept headers and bodies; login headers hidden. */
    suspend fun harOf(calls: List<CallTiming>): String

    /** Sends [api] again as the app last sent it. The answer is read and dropped; only its timing is kept. */
    suspend fun repeat(api: String)
}
