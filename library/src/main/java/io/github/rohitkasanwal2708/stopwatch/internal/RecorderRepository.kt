package io.github.rohitkasanwal2708.stopwatch.internal

import io.github.rohitkasanwal2708.stopwatch.internal.data.Bodies
import io.github.rohitkasanwal2708.stopwatch.internal.model.Baseline
import io.github.rohitkasanwal2708.stopwatch.internal.model.Mark
import io.github.rohitkasanwal2708.stopwatch.internal.data.WorkQueue
import io.github.rohitkasanwal2708.stopwatch.internal.data.Recorder
import io.github.rohitkasanwal2708.stopwatch.internal.data.Marks
import io.github.rohitkasanwal2708.stopwatch.internal.data.CallStore
import io.github.rohitkasanwal2708.stopwatch.internal.data.BaselineStore
import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.internal.model.CallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyNote
import io.github.rohitkasanwal2708.stopwatch.internal.model.Exchange
import io.github.rohitkasanwal2708.stopwatch.internal.model.RepeatableApi
import io.github.rohitkasanwal2708.stopwatch.internal.model.RunningCall
import io.github.rohitkasanwal2708.stopwatch.internal.report.harOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.blackholeSink
import java.io.IOException
import java.util.Locale

internal class RecorderRepository(
    private val recorder: Recorder,
    private val store: CallStore,
    private val queue: WorkQueue,
    private val marks: Marks = Marks(),
    private val baselines: BaselineStore = BaselineStore { null },
    private val io: CoroutineDispatcher = Dispatchers.IO,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val config: () -> HttpStopwatchConfig,
) : StopwatchRepository {
    // Read from the store only while a screen is looking; a little after the last one leaves, the list is let go.
    override val calls: StateFlow<List<CallTiming>> =
        store.calls.conflate().catch { emit(emptyList()) }.flowOn(io).stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MILLIS), emptyList())

    override val running: StateFlow<List<RunningCall>> =
        store.running.conflate().catch { emit(emptyList()) }.flowOn(io).stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MILLIS), emptyList())

    override val canCloseConnections: Boolean
        get() = recorder.hasClients()

    override val slowCallMillis: Long
        get() = config().slowCallMillis

    override fun clear() {
        queue.post { store.clear() }
        recorder.forgetRequests()
    }

    override fun marks(): List<Mark> = marks.all()

    override suspend fun baseline(): Baseline? = withContext(io) { baselines.read() }

    override suspend fun saveBaseline(baseline: Baseline): Boolean = withContext(io) { baselines.save(baseline) }

    override suspend fun clearBaseline() = withContext(io) { baselines.clear() }

    override fun repeatableApis(): List<RepeatableApi> {
        val called = recorder.calledApis()
        return called.filter(recorder::isSafeToRepeat).map { api -> RepeatableApi(api = api, isLast = api == called.firstOrNull()) }
    }

    // Closing a TLS socket writes to the network, which Android does not allow on the main thread.
    override suspend fun closeConnections(): Boolean = withContext(io) { recorder.closeConnections() }

    override fun canRepeat(api: String): Boolean = recorder.isSafeToRepeat(api)

    override fun canRepeat(exchange: Exchange): Boolean =
        recorder.hasClients() && exchange.toRequest()?.let(recorder::isSafeToRepeat) == true

    override suspend fun repeat(exchange: Exchange) {
        if (!canRepeat(exchange)) return
        val call = exchange.toRequest()?.let(recorder::newCall) ?: return
        withContext(io) { send(call) }
    }

    override suspend fun exchangeOf(callId: Long): Exchange? = withContext(io) { runCatching { store.exchangeOf(callId) }.getOrNull() }

    override suspend fun harOf(calls: List<CallTiming>): String =
        withContext(io) { harOf(calls) { call -> runCatching { store.exchangeOf(call.id) }.getOrNull() } }

    override suspend fun repeat(api: String) {
        withContext(io) {
            if (!recorder.isSafeToRepeat(api)) return@withContext
            send(recorder.lastCallTo(api)?.clone() ?: return@withContext)
        }
    }

    private fun send(call: Call) {
        try {
            // Read to the end, so the download is timed, but never held in memory.
            call.execute().use { it.body?.source()?.readAll(blackholeSink()) }
        } catch (ignored: IOException) {
            // Already in the list as a failed call.
        }
    }

    /** The kept request as one that can be sent. Null when a part of it is missing or hidden. */
    private fun Exchange.toRequest(): Request? {
        if (requestHeaders.any { it.second == Bodies.HIDDEN }) return null
        val body =
            when (requestBody.note) {
                BodyNote.COMPLETE -> requestBody.text.orEmpty().toRequestBody(requestBody.contentType?.toMediaTypeOrNull())
                BodyNote.EMPTY -> null
                else -> return null
            }
        val builder = Request.Builder()
        return runCatching {
            builder.url(url)
            requestHeaders.filterNot { it.first.lowercase(Locale.US) in SET_BY_OKHTTP }.forEach { (name, value) -> builder.addHeader(name, value) }
            // A method that must have a body gets an empty one.
            runCatching { builder.method(method, body).build() }.getOrElse { builder.method(method, ByteArray(0).toRequestBody()).build() }
        }.getOrNull()
    }

    private companion object {
        const val KEEP_MILLIS = 5_000L
        val SET_BY_OKHTTP = setOf("host", "connection", "content-length", "accept-encoding", "content-type", "transfer-encoding")
    }
}
