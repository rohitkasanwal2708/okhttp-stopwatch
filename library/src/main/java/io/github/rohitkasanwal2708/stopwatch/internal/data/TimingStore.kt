package io.github.rohitkasanwal2708.stopwatch.internal.data

import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * The last calls, in memory and in one small JSON file that is never backed up.
 *
 * The list in memory changes as soon as a call ends. The file is cheaper: it is not read when the
 * app starts, only when the screen opens or just before the first write, and it is written once,
 * [HttpStopwatchConfig.saveDelayMillis] after the last call of a burst. All of it runs on the lane.
 */
internal class TimingStore(
    private val lane: Lane,
    /** Null when there is nowhere to write, and then the calls live in memory only. */
    private val file: () -> File?,
    private val config: () -> HttpStopwatchConfig,
) {
    private val _calls = MutableStateFlow<List<ApiCallTiming>>(emptyList())
    val calls: StateFlow<List<ApiCallTiming>> = _calls.asStateFlow()

    private var isLoaded = false
    private var cancelSave: (() -> Unit)? = null
    private var unsavedSince: Long? = null

    /** Brings back the calls saved before the app restarted. Asked for by the screen. */
    fun load() {
        lane.post { loadOnce() }
    }

    /** Lane only: the recorder is already on it when a call ends. */
    fun add(call: ApiCallTiming) {
        _calls.value = ring(_calls.value + call)
        val now = System.nanoTime()
        val waitingSince = unsavedSince ?: now.also { unsavedSince = it }
        // Calls that never pause must not put the write off for ever.
        if (cancelSave != null && now - waitingSince >= MAX_SAVE_WAIT_NANOS) return
        cancelSave?.invoke()
        cancelSave =
            lane.postDelayed(config().saveDelayMillis) {
                cancelSave = null
                unsavedSince = null
                loadOnce()
                save()
            }
    }

    fun clear() {
        lane.post {
            cancelSave?.invoke()
            cancelSave = null
            unsavedSince = null
            isLoaded = true
            _calls.value = emptyList()
            runCatching { file()?.delete() }
        }
    }

    private fun loadOnce() {
        if (isLoaded) return
        isLoaded = true
        // A missing or broken file only means there is no history.
        val saved = runCatching { file()?.takeIf { it.exists() }?.readText()?.let(::callsFromJson) }.getOrNull().orEmpty()
        if (saved.isNotEmpty()) _calls.value = ring(_calls.value + saved)
    }

    private fun save() {
        runCatching { file()?.writeText(callsToJson(_calls.value)) }
    }

    /** Newest first, no call twice, at most so many per API and so many in all. */
    private fun ring(calls: List<ApiCallTiming>): List<ApiCallTiming> {
        val settings = config()
        val perApi = HashMap<String, Int>()
        val kept = ArrayList<ApiCallTiming>(settings.maxCalls)
        for (call in calls.distinctBy { it.id }.sortedByDescending { it.id }) {
            val count = perApi[call.api] ?: 0
            if (count >= settings.maxCallsPerApi) continue
            perApi[call.api] = count + 1
            kept += call
            if (kept.size == settings.maxCalls) break
        }
        return kept
    }

    private companion object {
        const val MAX_SAVE_WAIT_NANOS = 30_000_000_000L
    }
}
