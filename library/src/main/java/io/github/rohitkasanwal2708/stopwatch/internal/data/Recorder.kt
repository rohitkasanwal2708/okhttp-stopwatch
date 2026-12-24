package io.github.rohitkasanwal2708.stopwatch.internal.data

import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyNote
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyText
import io.github.rohitkasanwal2708.stopwatch.internal.model.Exchange
import io.github.rohitkasanwal2708.stopwatch.internal.model.RunningCall
import io.github.rohitkasanwal2708.stopwatch.internal.report.toLogLine
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Dns
import okhttp3.EventListener
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/**
 * Times the calls of every client that carries the stopwatch's listener, copies what they send and
 * get back, hands both to the store, and closes the connections of the attached clients on demand.
 * The thread of a call only hands over; the work is done on the background lane.
 */
internal class Recorder(
    private val config: () -> HttpStopwatchConfig,
    private val store: CallStore,
    private val lane: Lane,
    private val networkName: () -> String?,
    private val log: (tag: String, line: String) -> Unit,
    /** Told about each stored call, on the lane, with the method it was sent with. */
    private val onRecorded: (call: ApiCallTiming, method: String) -> Unit = { _, _ -> },
) {
    private val tokenRefreshes = TokenRefreshes()

    /** Clients from `HttpStopwatch.attach`. Weak, so a client the app let go of is not kept alive. */
    private val clients = mutableListOf<WeakReference<OkHttpClient>>()

    /**
     * Clients made for `install(builder)`. The app never holds these: it builds its own client from
     * the builder, with the same pool and dispatcher. So they are held here, the last few of them.
     */
    private val installed = ArrayDeque<OkHttpClient>()

    /** Last call per API; the newest is last. Memory only, for "Call again". */
    private val lastCalls = LinkedHashMap<String, LastCall>()

    /** The listener of each running call, so the body interceptor finds the call it belongs to. */
    private val listeners = WeakHashMap<Call, TimingListener>()

    /** Called by OkHttp when a call is created, often on the main thread, so it does next to nothing. */
    fun listenerFor(
        call: Call,
        delegate: EventListener,
    ): EventListener {
        val refresh = config().tokenRefresh
        val isTokenRefresh = refresh != null && runCatching { refresh.matches(call.request()) }.getOrDefault(false)
        val listener = TimingListener(call, delegate, tokenRefreshes, isTokenRefresh, ::onFinished)
        synchronized(listeners) { listeners[call] = listener }
        lane.post { onStarted(listener) }
        return listener
    }

    /** [client] with the timing and the body copy added. Only such a client can have its connections closed from the screen. */
    fun attach(
        client: OkHttpClient,
        dns: FreshDns = FreshDns(),
        isEnabled: () -> Boolean = { true },
        keep: Boolean = false,
    ): OkHttpClient {
        val current = client.eventListenerFactory
        val hasListener = current is StopwatchEventListenerFactory
        val hasInterceptor = client.interceptors.any { it is BodyCaptureInterceptor }
        // Attached before: adding the listener again would count every call twice.
        if (hasListener && hasInterceptor) return client.also { rememberClient(it, keep) }
        val builder = client.newBuilder()
        if (!hasListener) builder.eventListenerFactory(StopwatchEventListenerFactory(current, isEnabled, recorder = { this }))
        // Last of the app's interceptors, so it sees the answer before any of them changes it.
        if (!hasInterceptor) builder.addInterceptor(BodyCaptureInterceptor(isEnabled, recorder = { this }))
        // An app with a DNS of its own (DNS over HTTPS, say) keeps it untouched.
        if (client.dns === Dns.SYSTEM) builder.dns(dns)
        // newBuilder() keeps the connection pool and the dispatcher, so this is still the one client.
        return builder.build().also { rememberClient(it, keep) }
    }

    private fun rememberClient(
        client: OkHttpClient,
        keep: Boolean,
    ) = synchronized(clients) {
        clients.removeAll { it.get() == null || it.get() === client }
        clients += WeakReference(client)
        while (clients.size > MAX_CLIENTS) clients.removeAt(0)
        if (keep) {
            installed.addLast(client)
            while (installed.size > MAX_CLIENTS) installed.removeFirst()
        }
    }

    /** False when no client was attached, and then the connections cannot be reached. */
    fun hasClients(): Boolean = attachedClients().isNotEmpty()

    /** Names of the APIs in [lastCalls], the newest first. */
    fun calledApis(): List<String> = synchronized(lastCalls) { lastCalls.keys.reversed() }

    fun lastCallTo(api: String): Call? = synchronized(lastCalls) { lastCalls[api]?.call }

    fun isSafeToRepeat(api: String): Boolean = synchronized(lastCalls) { lastCalls[api]?.isSafeToRepeat == true }

    /** A call for a request rebuilt from a kept one, on the client that was attached last. */
    fun newCall(request: Request): Call? = attachedClients().lastOrNull()?.newCall(request)

    /** A read, or what the app declared safe to send again. */
    fun isSafeToRepeat(request: Request): Boolean =
        runCatching { config().safeToRepeat?.matches(request) }.getOrNull() ?: (request.method in READ_ONLY_METHODS)

    fun forgetRequests() {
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

    /**
     * On the thread that runs the call, with the answer's headers in hand: decides whether the body
     * is worth copying and, if so, puts the copier around it. The body itself is not touched here.
     */
    fun capture(
        call: Call,
        response: Response,
    ): Response {
        val listener = synchronized(listeners) { listeners[call] } ?: return response
        val settings = config()
        if (!settings.captureBodies || isIgnored(call.request(), settings)) return response
        val body = response.body
        val type = body?.contentType()
        val length = body?.contentLength()?.takeIf { it >= 0 }
        if (body == null || response.request.method == "HEAD" || response.code in NO_BODY_CODES) {
            listener.bodyPlaceholder = BodyText(null, BodyNote.EMPTY)
            return response
        }
        if (Bodies.isText(type) == false) {
            listener.bodyPlaceholder = BodyText(null, BodyNote.NOT_TEXT, type?.toString(), length)
            return response
        }
        listener.bodyPlaceholder = BodyText(null, BodyNote.NOT_READ, type?.toString(), length)
        val capture =
            ResponseCapture(type, response.header("Content-Encoding"), settings.maxBodyBytes) { done ->
                lane.post { onBodyRead(listener, done) }
            }
        return response.newBuilder().body(TeeResponseBody(body, capture)).build()
    }

    private fun attachedClients(): List<OkHttpClient> = synchronized(clients) { clients.mapNotNull { it.get() } }

    /** On the call's own thread: only hands over. A full lane drops the timing instead of waiting. */
    private fun onFinished(listener: TimingListener) {
        lane.post { record(listener) }
    }

    /** Names the call and decides whether it is kept. Once per call, whichever lane task comes first. */
    private fun prepare(listener: TimingListener): Boolean {
        if (listener.api == null) {
            val settings = config()
            val request = listener.call.request()
            listener.isIgnored = isIgnored(request, settings)
            listener.api = apiNameOf(request, settings)
        }
        return !listener.isIgnored
    }

    private fun onStarted(listener: TimingListener) {
        // A call that is over already is written once, by record().
        if (listener.isFinished || !prepare(listener)) return
        store.started(RunningCall(listener.id, listener.startedAtMillis, listener.api.orEmpty(), urlOf(listener.call.request())))
    }

    private fun record(listener: TimingListener) {
        synchronized(listeners) { listeners.remove(listener.call) }
        if (!prepare(listener)) return
        val settings = config()
        val request = listener.call.request()
        val api = listener.api.orEmpty()
        val timing = listener.toTiming(api, urlOf(request), networkName())
        val isSafe = isSafeToRepeat(request)
        synchronized(lastCalls) {
            lastCalls.remove(api)
            lastCalls[api] = LastCall(listener.call, isSafe && request.body?.isOneShot() != true)
            lastCalls.trimTo(MAX_APIS)
        }
        val exchange = runCatching { exchangeOf(listener, settings) }.getOrNull()
        listener.forgetSentRequest()
        listener.isRecorded = true
        settings.logTag?.let { log(it, timing.toLogLine()) }
        store.ended(timing, exchange)
        onRecorded(timing, exchange?.method ?: request.method)
    }

    /** What went out, with the headers the interceptors added, and what is known of the answer so far. */
    private fun exchangeOf(
        listener: TimingListener,
        settings: HttpStopwatchConfig,
    ): Exchange {
        val sent = listener.sentRequest ?: listener.call.request()
        val answerHeaders = listener.answerHeaders
        val responseBody =
            listener.earlyBody ?: when {
                answerHeaders == null -> BodyText(null, BodyNote.EMPTY)
                !settings.captureBodies -> BodyText(null, BodyNote.OFF)
                else -> listener.bodyPlaceholder ?: BodyText(null, BodyNote.NOT_CAPTURED)
            }
        return Exchange(
            callId = listener.id,
            method = sent.method,
            url = sent.url.toString(),
            requestHeaders = Bodies.headers(sent.headers, settings),
            requestBody = Bodies.requestBody(sent, settings),
            responseHeaders = answerHeaders?.let { Bodies.headers(it, settings) }.orEmpty(),
            responseBody = responseBody,
        )
    }

    /** The app has read the answer to its end, or stopped. Before or after [record], whichever the app did first. */
    private fun onBodyRead(
        listener: TimingListener,
        capture: ResponseCapture,
    ) {
        if (listener.isIgnored) return
        val body = Bodies.responseBody(capture.bytes, capture.total, capture.isCut, capture.contentType, capture.encoding, config())
        if (listener.isRecorded) store.responseBody(listener.id, body) else listener.earlyBody = body
    }

    private fun isIgnored(
        request: Request,
        settings: HttpStopwatchConfig,
    ): Boolean = settings.ignore?.let { runCatching { it.matches(request) }.getOrDefault(false) } ?: false

    private fun apiNameOf(
        request: Request,
        settings: HttpStopwatchConfig,
    ): String {
        val named = runCatching { settings.apiName?.nameOf(request) }.getOrNull()
        val graphQl = if (named == null && settings.graphQlOperationNames) runCatching { Bodies.graphQlName(request) }.getOrNull() else null
        return (named ?: graphQl ?: defaultApiNameOf(request)).take(MAX_API_LENGTH)
    }

    /** Without the query, which can hold a token. The port only when it is not the usual one. */
    private fun urlOf(request: Request): String =
        request.url.run { "$scheme://$host" + (if (port == HttpUrl.defaultPort(scheme)) "" else ":$port") + encodedPath }.take(MAX_URL_LENGTH)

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
        val NO_BODY_CODES = setOf(204, 205, 304) + (100..199)
    }
}
