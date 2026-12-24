package io.github.rohitkasanwal2708.stopwatch.internal.data

import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.report.HarRequest
import io.github.rohitkasanwal2708.stopwatch.internal.report.toLogLine
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Dns
import okhttp3.EventListener
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import java.lang.ref.WeakReference

/**
 * Times the calls of every client that carries the profiler's listener, keeps the last request of
 * each API so it can be sent again, and closes the connections of the attached clients on demand.
 */
internal class Recorder(
    private val config: () -> HttpStopwatchConfig,
    private val store: TimingStore,
    private val lane: Lane,
    private val networkName: () -> String?,
    private val log: (tag: String, line: String) -> Unit,
) {
    private val tokenRefreshes = TokenRefreshes()

    /** Clients from `HttpStopwatch.attach`. Weak, so a client the app let go of is not kept alive. */
    private val clients = mutableListOf<WeakReference<OkHttpClient>>()

    /** Last call per API; the newest is last. Memory only: a request can carry personal data. */
    private val lastCalls = LinkedHashMap<String, LastCall>()

    /** What last went out for each API, for the cURL text. Memory only. */
    private val sentRequests = LinkedHashMap<String, SentRequest>()

    /** Called by OkHttp when a call is created, often on the main thread, so it does next to nothing. */
    fun listenerFor(
        call: Call,
        delegate: EventListener,
    ): EventListener {
        val refresh = config().tokenRefresh
        val isTokenRefresh = refresh != null && runCatching { refresh.matches(call.request()) }.getOrDefault(false)
        return TimingListener(call, delegate, tokenRefreshes, isTokenRefresh, ::onFinished)
    }

    /** [client] with the timing added. Only such a client can have its connections closed from the screen. */
    fun attach(
        client: OkHttpClient,
        dns: FreshDns = FreshDns(),
    ): OkHttpClient {
        val current = client.eventListenerFactory
        // Attached before: adding the listener again would count every call twice.
        if (current is ProfilerEventListenerFactory) return client.also(::rememberClient)
        val factory = ProfilerEventListenerFactory(current, isEnabled = { config().enabled }, recorder = { this })
        val builder = client.newBuilder().eventListenerFactory(factory)
        // An app with a DNS of its own (DNS over HTTPS, say) keeps it untouched.
        if (client.dns === Dns.SYSTEM) builder.dns(dns)
        // newBuilder() keeps the connection pool and the dispatcher, so this is still the one client.
        return builder.build().also(::rememberClient)
    }

    private fun rememberClient(client: OkHttpClient) =
        synchronized(clients) {
            clients.removeAll { it.get() == null || it.get() === client }
            clients += WeakReference(client)
            while (clients.size > MAX_CLIENTS) clients.removeAt(0)
        }

    /** False when no client was attached, and then the connections cannot be reached. */
    fun hasClients(): Boolean = attachedClients().isNotEmpty()

    /** Names of the APIs in [lastCalls], the newest first. */
    fun calledApis(): List<String> = synchronized(lastCalls) { lastCalls.keys.reversed() }

    fun lastCallTo(api: String): Call? = synchronized(lastCalls) { lastCalls[api]?.call }

    fun isSafeToRepeat(api: String): Boolean = synchronized(lastCalls) { lastCalls[api]?.isSafeToRepeat == true }

    /** The last request to the API of [call] as a `curl` command. Null when there is none in memory. */
    fun curlOf(call: ApiCallTiming): String? = synchronized(sentRequests) { sentRequests[call.api] }?.toCurl()

    /**
     * What an export may say about the request of [call]. The headers are given only for the very
     * call they were sent with, the newest of its API; the method is the API's.
     */
    fun exportRequestOf(call: ApiCallTiming): HarRequest? {
        val sent = synchronized(sentRequests) { sentRequests[call.api] } ?: return null
        val request = sent.forExport(hidden = config().sensitiveHeaders)
        return if (sent.callId == call.id) request else HarRequest(method = request.method)
    }

    fun forgetRequests() {
        synchronized(sentRequests) { sentRequests.clear() }
        synchronized(lastCalls) { lastCalls.clear() }
    }

    suspend fun closeConnections(): Boolean {
        val attached = attachedClients()
        // OkHttp closes only connections with no call on them.
        withTimeoutOrNull(RUNNING_CALLS_TIMEOUT_MS) {
            while (attached.any { it.dispatcher.runningCallsCount() > 0 }) delay(RUNNING_CALLS_POLL_MS)
        }
        attached.forEach {
            (it.dns as? FreshDns)?.skipCacheOnce()
            it.connectionPool.evictAll()
        }
        return attached.all { it.connectionPool.connectionCount() == 0 }
    }

    private fun attachedClients(): List<OkHttpClient> = synchronized(clients) { clients.mapNotNull { it.get() } }

    /** On the call's own thread: only hands over. A full lane drops the timing instead of waiting. */
    private fun onFinished(listener: TimingListener) {
        lane.post { record(listener) }
    }

    private fun record(listener: TimingListener) {
        val settings = config()
        val request = listener.call.request()
        val api = (runCatching { settings.apiName?.nameOf(request) }.getOrNull() ?: defaultApiNameOf(request)).take(MAX_API_LENGTH)
        // Without the query, which can hold a token. The port only when it is not the usual one.
        val url =
            request.url.run { "$scheme://$host" + (if (port == HttpUrl.defaultPort(scheme)) "" else ":$port") + encodedPath }.take(MAX_URL_LENGTH)
        val timing = listener.toTiming(api, url, networkName())
        val isSafe =
            runCatching { settings.safeToRepeat?.matches(request) }.getOrNull() ?: (request.method in READ_ONLY_METHODS)
        synchronized(lastCalls) {
            lastCalls.remove(api)
            lastCalls[api] = LastCall(listener.call, isSafe && request.body?.isOneShot() != true)
            lastCalls.trimTo(MAX_APIS)
        }
        listener.sentRequest?.let { sent ->
            synchronized(sentRequests) {
                sentRequests.remove(api)
                sentRequests[api] = SentRequest.of(sent, settings, callId = timing.id)
                sentRequests.trimTo(MAX_APIS)
            }
        }
        listener.forgetSentRequest()
        settings.logTag?.let { log(it, timing.toLogLine()) }
        store.add(timing)
    }

    private fun <V> LinkedHashMap<String, V>.trimTo(size: Int) {
        val eldest = keys.iterator()
        while (this.size > size && eldest.hasNext()) {
            eldest.next()
            eldest.remove()
        }
    }

    private class LastCall(
        val call: Call,
        val isSafeToRepeat: Boolean,
    )

    private companion object {
        const val MAX_APIS = 20
        const val MAX_CLIENTS = 8
        const val MAX_API_LENGTH = 160
        const val MAX_URL_LENGTH = 300
        const val RUNNING_CALLS_TIMEOUT_MS = 10_000L
        const val RUNNING_CALLS_POLL_MS = 50L
        val READ_ONLY_METHODS = setOf("GET", "HEAD")
    }
}
