package io.github.rohitkasanwal2708.stopwatch.internal

import io.github.rohitkasanwal2708.stopwatch.internal.report.toLogLine
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.rohitkasanwal2708.stopwatch.HttpCall
import io.github.rohitkasanwal2708.stopwatch.HttpCallListener
import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.internal.data.BackgroundQueue
import io.github.rohitkasanwal2708.stopwatch.internal.data.BaselineStore
import io.github.rohitkasanwal2708.stopwatch.internal.data.BodyCaptureInterceptor
import io.github.rohitkasanwal2708.stopwatch.internal.data.CallStore
import io.github.rohitkasanwal2708.stopwatch.internal.data.Marks
import io.github.rohitkasanwal2708.stopwatch.internal.data.MemoryCallStore
import io.github.rohitkasanwal2708.stopwatch.internal.data.NetworkWatcher
import io.github.rohitkasanwal2708.stopwatch.internal.data.Recorder
import io.github.rohitkasanwal2708.stopwatch.internal.data.RoomCallStore
import io.github.rohitkasanwal2708.stopwatch.internal.data.StopwatchEventListenerFactory
import io.github.rohitkasanwal2708.stopwatch.internal.model.CallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.ui.HttpStopwatchActivity
import okhttp3.EventListener
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Everything the stopwatch keeps alive, made on first use: the first timed call or the first time
 * the screen opens. Nothing here does any work when the app starts.
 */
internal object StopwatchCore {
    @Volatile
    var config: HttpStopwatchConfig = HttpStopwatchConfig.Builder().build()

    /** Set by `HttpStopwatch.setEnabled`. Null leaves it to the config. */
    @Volatile
    var enabledOverride: Boolean? = null

    val isEnabled: Boolean
        get() = enabledOverride ?: config.enabled

    /** Set by [HttpStopwatchInitProvider] before the app's own code runs. Null in a second process. */
    @Volatile
    var appContext: Context? = null

    private val queue by lazy { BackgroundQueue() }

    /** The database where there is a context; without one the calls live in memory. */
    private val store: CallStore by lazy { appContext?.let { RoomCallStore(it) { config } } ?: MemoryCallStore { config } }

    private val callListeners = CopyOnWriteArrayList<HttpCallListener>()

    val recorder: Recorder by lazy {
        val watcher = NetworkWatcher { appContext }
        Recorder(
            config = { config },
            store = store,
            queue = queue,
            networkName = watcher::name,
            log = { tag, call -> Log.d(tag, call.toLogLine()) },
            onRecorded = ::onRecorded,
        )
    }

    val repository: StopwatchRepository by lazy { RecorderRepository(recorder, store, queue, marks, baseline) { config } }

    /** The medians saved with "Set baseline". The file is touched only from the Compare page. */
    private val baseline by lazy { BaselineStore { appContext?.let { File(it.noBackupFilesDir, BASELINE_FILE_NAME) } } }

    /** Names the app gave to moments, for the timeline. */
    private val marks by lazy { Marks() }

    fun mark(label: String) {
        if (isEnabled) marks.add(label)
    }

    fun eventListenerFactory(delegate: EventListener.Factory?): EventListener.Factory =
        StopwatchEventListenerFactory(delegate, isEnabled = { isEnabled }, recorder = { recorder })

    fun interceptor(): Interceptor = BodyCaptureInterceptor(isEnabled = { isEnabled }, recorder = { recorder })

    // Attached even while the stopwatch is off, so that turning it on later needs no new client.
    fun attach(client: OkHttpClient): OkHttpClient = recorder.attach(client, isEnabled = { isEnabled })

    /** For a builder: the app builds its own client from the result, so the one made here is kept to reach the connections. */
    fun addTo(builder: OkHttpClient.Builder): OkHttpClient.Builder = recorder.attach(builder.build(), isEnabled = { isEnabled }, keep = true).newBuilder()

    fun intent(context: Context): Intent = Intent(context, HttpStopwatchActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

    fun open(context: Context): Boolean {
        if (!isEnabled) return false
        return runCatching { context.startActivity(intent(context)) }.isSuccess
    }

    fun addListener(listener: HttpCallListener) {
        callListeners.addIfAbsent(listener)
    }

    fun removeListener(listener: HttpCallListener) {
        callListeners.remove(listener)
    }

    /** On the queue, after a call is stored. */
    private fun onRecorded(
        call: CallTiming,
        method: String,
    ) {
        if (callListeners.isNotEmpty()) {
            val summary = call.toHttpCall(method)
            // An app's listener that throws must not stop the others, or the stopwatch.
            callListeners.forEach { runCatching { it.onCall(summary) } }
        }
        val context = appContext ?: return
        EntryPoints.addShortcutOnce(context)
        if (config.showNotification) EntryPoints.notify(context, call)
    }

    private fun CallTiming.toHttpCall(method: String) =
        HttpCall(
            api = api,
            method = method,
            url = url,
            status = httpStatus,
            error = error,
            startedAtMillis = startedAtMillis,
            totalMillis = steps.total,
            dnsMillis = steps.dns,
            connectMillis = steps.connect,
            tlsMillis = steps.tls,
            sendMillis = steps.send,
            waitMillis = steps.wait,
            downloadMillis = steps.download,
            connectionReused = steps.isAnsweredByServer && !steps.isNewConnection,
            fromCache = outcome?.fromCache == true,
            responseBytes = responseBytes,
        )

    private const val BASELINE_FILE_NAME = "http_stopwatch_baseline.json"
}
