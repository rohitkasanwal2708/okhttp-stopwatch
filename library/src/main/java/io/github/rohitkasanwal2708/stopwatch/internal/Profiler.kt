package io.github.rohitkasanwal2708.stopwatch.internal

import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.internal.data.BackgroundLane
import io.github.rohitkasanwal2708.stopwatch.internal.data.BaselineStore
import io.github.rohitkasanwal2708.stopwatch.internal.data.Marks
import io.github.rohitkasanwal2708.stopwatch.internal.data.NetworkWatcher
import io.github.rohitkasanwal2708.stopwatch.internal.data.Recorder
import io.github.rohitkasanwal2708.stopwatch.internal.data.RecorderRepository
import io.github.rohitkasanwal2708.stopwatch.internal.data.TimingStore
import io.github.rohitkasanwal2708.stopwatch.internal.ui.HttpStopwatchActivity
import okhttp3.OkHttpClient
import java.io.File

/**
 * Everything the profiler keeps alive, made on first use: the first timed call or the first time
 * the screen opens. With the profiler turned off nothing here is ever created.
 */
internal object Profiler {
    @Volatile
    var config: HttpStopwatchConfig = HttpStopwatchConfig.Builder().build()

    /** Set by [HttpStopwatchInitProvider] before the app's own code runs. Null in a second process. */
    @Volatile
    var appContext: Context? = null

    private val lane by lazy { BackgroundLane() }

    private val store by lazy {
        TimingStore(lane = lane, file = { appContext?.let { File(it.noBackupFilesDir, FILE_NAME) } }, config = { config })
    }

    val recorder: Recorder by lazy {
        val watcher = NetworkWatcher { appContext }
        Recorder(
            config = { config },
            store = store,
            lane = lane,
            networkName = watcher::name,
            // This repo's lint sends app code to its own logger. The library stands alone, so it
            // uses Android's Log; the line below is the one place it logs.
            log = { tag, line -> Log.d(tag, line) }, // ktlint-disable ktlint-rules:no-log-usage
        )
    }

    val repository: ProfilerRepository by lazy { RecorderRepository(recorder, store) { config } }

    /** The medians saved with "Set baseline". The file is touched only from the Compare page. */
    val baseline by lazy { BaselineStore { appContext?.let { File(it.noBackupFilesDir, BASELINE_FILE_NAME) } } }

    /** Names the app gave to moments, for the timeline. */
    val marks by lazy { Marks() }

    fun mark(label: String) {
        if (config.enabled) marks.add(label)
    }

    fun attach(client: OkHttpClient): OkHttpClient = if (config.enabled) recorder.attach(client) else client

    fun open(context: Context): Boolean {
        if (!config.enabled) return false
        return runCatching {
            context.startActivity(Intent(context, HttpStopwatchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
    }

    private const val FILE_NAME = "http_stopwatch_calls.json"
    private const val BASELINE_FILE_NAME = "http_stopwatch_baseline.json"
}
