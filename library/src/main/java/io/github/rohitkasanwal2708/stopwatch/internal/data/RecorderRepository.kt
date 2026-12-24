package io.github.rohitkasanwal2708.stopwatch.internal.data

import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.internal.ProfilerRepository
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.RepeatableApi
import io.github.rohitkasanwal2708.stopwatch.internal.report.harOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okio.blackholeSink
import java.io.IOException

internal class RecorderRepository(
    private val recorder: Recorder,
    private val store: TimingStore,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val config: () -> HttpStopwatchConfig,
) : ProfilerRepository {
    override val calls: StateFlow<List<ApiCallTiming>>
        get() = store.calls

    override val canCloseConnections: Boolean
        get() = recorder.hasClients()

    override val showsSensitiveHeaders: Boolean
        get() = config().showSensitiveHeaders

    override val slowCallMillis: Long
        get() = config().slowCallMillis

    override fun load() = store.load()

    override fun clear() {
        store.clear()
        recorder.forgetRequests()
    }

    override fun repeatableApis(): List<RepeatableApi> {
        val called = recorder.calledApis()
        return called.filter(recorder::isSafeToRepeat).map { api -> RepeatableApi(api = api, isLast = api == called.firstOrNull()) }
    }

    // Closing a TLS socket writes to the network, which Android does not allow on the main thread.
    override suspend fun closeConnections(): Boolean = withContext(io) { recorder.closeConnections() }

    override fun canRepeat(api: String): Boolean = recorder.isSafeToRepeat(api)

    override fun curlOf(call: ApiCallTiming): String? = recorder.curlOf(call)

    override fun harOf(calls: List<ApiCallTiming>): String = harOf(calls, recorder::exportRequestOf)

    override suspend fun repeat(api: String) {
        withContext(io) {
            if (!recorder.isSafeToRepeat(api)) return@withContext
            val call = recorder.lastCallTo(api)?.clone() ?: return@withContext
            try {
                // Read to the end, so the download is timed, but never held in memory.
                call.execute().use { it.body?.source()?.readAll(blackholeSink()) }
            } catch (ignored: IOException) {
                // Already in the list as a failed call.
            }
        }
    }
}
