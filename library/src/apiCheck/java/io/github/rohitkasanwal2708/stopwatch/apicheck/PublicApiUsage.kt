package io.github.rohitkasanwal2708.stopwatch.apicheck

import android.content.Context
import android.content.Intent
import io.github.rohitkasanwal2708.stopwatch.HttpCall
import io.github.rohitkasanwal2708.stopwatch.HttpCallListener
import io.github.rohitkasanwal2708.stopwatch.HttpStopwatch
import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.addHttpStopwatch
import okhttp3.EventListener
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Uses every public call of the HTTP Stopwatch the way an app would. The tests of the real library
 * and of the no-op library both compile this one file, so the two can never drift apart: a call
 * that exists in only one of them breaks the other's build. Add each new public call here.
 */
object PublicApiUsage {
    fun configure() {
        HttpStopwatch.configure(
            HttpStopwatchConfig.Builder()
                .enabled(true)
                .maxCalls(HttpStopwatchConfig.DEFAULT_MAX_CALLS)
                .maxCallsPerApi(HttpStopwatchConfig.DEFAULT_MAX_CALLS_PER_API)
                .keepFor(7, TimeUnit.DAYS)
                .maxStorageBytes(HttpStopwatchConfig.DEFAULT_MAX_STORAGE_BYTES)
                .captureBodies(true)
                .maxBodyBytes(HttpStopwatchConfig.DEFAULT_MAX_BODY_BYTES)
                .ignore { request -> request.url.encodedPath.endsWith("/ping") }
                .redactHeaders("X-Api-Key")
                .redactHeaders(*HttpStopwatchConfig.LOGIN_HEADERS.toTypedArray())
                .redactJsonFields("password", "otp")
                .slowCallMillis(HttpStopwatchConfig.DEFAULT_SLOW_CALL_MILLIS)
                .logTag(HttpStopwatchConfig.DEFAULT_LOG_TAG)
                .apiNamer { request -> "${request.method} ${request.url.encodedPath}" }
                .graphQlOperationNames(true)
                .safeToRepeat { request -> request.method == "GET" }
                .tokenRefreshRequests { request -> request.url.encodedPath.endsWith("/token") }
                .showNotification(false)
                .build(),
        )
    }

    fun timingsOnly(): HttpStopwatchConfig = HttpStopwatchConfig.Builder().timingsOnly().build()

    fun plainListener(): EventListener.Factory = HttpStopwatch.eventListenerFactory()

    fun listenerOver(own: EventListener.Factory): EventListener.Factory = HttpStopwatch.eventListenerFactory(own)

    fun interceptor(): Interceptor = HttpStopwatch.interceptor()

    fun attach(client: OkHttpClient): OkHttpClient = HttpStopwatch.attach(client)

    fun addTo(builder: OkHttpClient.Builder): OkHttpClient.Builder = HttpStopwatch.addTo(builder)

    fun oneLine(): OkHttpClient = OkHttpClient.Builder().addHttpStopwatch().build()

    fun mark() = HttpStopwatch.mark("Home opened")

    fun open(context: Context): Boolean = HttpStopwatch.open(context)

    fun intent(context: Context): Intent? = HttpStopwatch.intent(context)

    fun isAvailable(): Boolean = HttpStopwatch.isAvailable

    fun isEnabled(): Boolean = HttpStopwatch.isEnabled

    fun setEnabled(enabled: Boolean) = HttpStopwatch.setEnabled(enabled)

    /** Reads every field of a call, so a field that goes missing breaks the build. */
    fun listen(heard: MutableList<String>): HttpCallListener {
        val listener =
            HttpCallListener { call: HttpCall ->
                heard +=
                    listOf(
                        call.api, call.method, call.url, call.status, call.error, call.startedAtMillis, call.totalMillis, call.dnsMillis,
                        call.connectMillis, call.tlsMillis, call.sendMillis, call.waitMillis, call.downloadMillis, call.connectionReused,
                        call.fromCache, call.responseBytes,
                    ).joinToString()
            }
        HttpStopwatch.addListener(listener)
        return listener
    }

    fun stopListening(listener: HttpCallListener) = HttpStopwatch.removeListener(listener)
}
