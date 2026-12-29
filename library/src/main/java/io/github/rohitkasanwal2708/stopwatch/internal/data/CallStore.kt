package io.github.rohitkasanwal2708.stopwatch.internal.data

import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.internal.model.CallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyText
import io.github.rohitkasanwal2708.stopwatch.internal.model.Exchange
import io.github.rohitkasanwal2708.stopwatch.internal.model.RunningCall
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Where the calls are kept. [started], [ended] and [responseBody] are called on the background
 * queue only, one after the other; the flows and [exchangeOf] may be used from anywhere but the
 * main thread.
 */
internal interface CallStore {
    /** The calls that have ended, newest first. */
    val calls: Flow<List<CallTiming>>

    val running: Flow<List<RunningCall>>

    fun started(call: RunningCall)

    /** [exchange] is null when nothing of the request is to be kept. */
    fun ended(
        call: CallTiming,
        exchange: Exchange?,
    )

    /** The answer's body, when it was read to its end after the call was stored. */
    fun responseBody(
        callId: Long,
        body: BodyText,
    )

    /** Reads from disk. */
    fun exchangeOf(callId: Long): Exchange?

    fun clear()
}

/**
 * The calls in memory only. Used where there is no database: in a process that Android started
 * without the app's providers, and in tests.
 */
internal class MemoryCallStore(private val config: () -> HttpStopwatchConfig) : CallStore {
    override val calls = MutableStateFlow<List<CallTiming>>(emptyList())
    override val running = MutableStateFlow<List<RunningCall>>(emptyList())
    private val exchanges = HashMap<Long, Exchange>()

    override fun started(call: RunningCall) {
        running.value = listOf(call) + running.value
    }

    override fun ended(
        call: CallTiming,
        exchange: Exchange?,
    ) {
        running.value = running.value.filterNot { it.id == call.id }
        val kept = ring(calls.value + call)
        calls.value = kept
        synchronized(exchanges) {
            if (exchange != null) exchanges[call.id] = exchange
            exchanges.keys.retainAll(kept.mapTo(HashSet()) { it.id })
        }
    }

    override fun responseBody(
        callId: Long,
        body: BodyText,
    ) {
        synchronized(exchanges) { exchanges[callId]?.let { exchanges[callId] = it.copy(responseBody = body) } }
    }

    override fun exchangeOf(callId: Long): Exchange? = synchronized(exchanges) { exchanges[callId] }

    override fun clear() {
        calls.value = emptyList()
        synchronized(exchanges) { exchanges.clear() }
    }

    /** Newest first, no call twice, at most so many per API and so many in all. */
    private fun ring(all: List<CallTiming>): List<CallTiming> {
        val settings = config()
        val perApi = HashMap<String, Int>()
        val kept = ArrayList<CallTiming>()
        for (call in all.distinctBy { it.id }.sortedByDescending { it.id }) {
            val count = perApi[call.api] ?: 0
            if (count >= settings.maxCallsPerApi) continue
            perApi[call.api] = count + 1
            kept += call
            if (kept.size == settings.maxCalls) break
        }
        return kept
    }
}
