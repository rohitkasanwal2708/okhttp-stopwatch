package io.github.rohitkasanwal2708.stopwatch.testutils

import io.github.rohitkasanwal2708.stopwatch.internal.ProfilerRepository
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.RepeatableApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeProfilerRepository : ProfilerRepository {
    override val calls = MutableStateFlow<List<ApiCallTiming>>(emptyList())
    override var canCloseConnections = true
    override var showsSensitiveHeaders = false
    override var slowCallMillis = 1_000L

    var apis = emptyList<RepeatableApi>()
    var closes = true
    var loads = 0

    /** When set, closing waits for it, as it does for a running call. */
    var closeGate: CompletableDeferred<Unit>? = null

    /** `close` and the repeated APIs, in the order they were asked for. */
    val actions = mutableListOf<String>()

    override fun load() {
        loads++
    }

    override fun clear() {
        calls.value = emptyList()
    }

    override fun repeatableApis(): List<RepeatableApi> = apis

    override fun canRepeat(api: String): Boolean = apis.any { it.api == api }

    var curl: String? = null

    override fun curlOf(call: ApiCallTiming): String? = curl

    override fun harOf(calls: List<ApiCallTiming>): String = "har of " + calls.map { it.id }

    override suspend fun closeConnections(): Boolean {
        actions += "close"
        closeGate?.await()
        return closes
    }

    /** When set, a repeated call puts it on top of the list. */
    var answer: ApiCallTiming? = null

    /** When set, a repeated call waits for it. */
    var repeatGate: CompletableDeferred<Unit>? = null

    override suspend fun repeat(api: String) {
        actions += api
        repeatGate?.await()
        answer?.let { calls.value = listOf(it) + calls.value }
    }
}
