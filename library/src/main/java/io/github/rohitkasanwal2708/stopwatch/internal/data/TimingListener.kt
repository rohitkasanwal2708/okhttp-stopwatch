package io.github.rohitkasanwal2708.stopwatch.internal.data

import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTimingSteps
import io.github.rohitkasanwal2708.stopwatch.internal.model.CallOutcome
import io.github.rohitkasanwal2708.stopwatch.internal.model.FailedStep
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyText
import okhttp3.Call
import okhttp3.Connection
import okhttp3.EventListener
import okhttp3.Handshake
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Times every step of one OkHttp call. On the call's own thread it only reads the clock and passes
 * each event on to [delegate], the app's own listener; when the call ends it hands itself to
 * [onFinished], which builds the record on the background lane. When the call goes to the network
 * twice (a 401 and its replay, a retry) the steps are the last trip's and the first one counts as
 * app code.
 */
internal class TimingListener(
    val call: Call,
    private val delegate: EventListener,
    private val tokenRefreshes: TokenRefreshes,
    private val isTokenRefresh: Boolean,
    private val onFinished: (TimingListener) -> Unit,
) : EventListener() {
    val startedAtMillis = System.currentTimeMillis()
    val id = startedAtMillis * IDS_PER_MILLI + sequence.incrementAndGet() % IDS_PER_MILLI

    /** True once the call has ended. Set on the call's thread, read on the lane. */
    @Volatile
    var isFinished = false
        private set

    /** What the body interceptor knows before the body is read: no body, not text, or not read yet. */
    @Volatile
    var bodyPlaceholder: BodyText? = null

    // The four below are used on the background lane only.
    var api: String? = null
    var isIgnored = false
    var isRecorded = false

    /** The answer's body, when the app finished reading it before the call was recorded. */
    var earlyBody: BodyText? = null
    private val startedAt = System.nanoTime()
    private val refreshesAtStart = tokenRefreshes.started.get()
    private val wasRefreshingAtStart = tokenRefreshes.running.get() > 0

    private var networkAt: Long? = null
    private var dnsAt = 0L
    private var connectAt = 0L
    private var tlsAt = 0L
    private var sendAt = 0L
    private var sentAt = 0L
    private var answeredAt = 0L
    private var downloadedAt: Long? = null
    private var endedAt = 0L

    private var dns: Double? = null
    private var connect: Double? = null
    private var tls: Double? = null
    private var send: Double? = null
    private var wait: Double? = null
    private var download: Double? = null
    private var httpStatus: Int? = null
    private var responseBytes: Long? = null
    private var error: String? = null
    private var hadTokenRefresh = false
    private var isFromCache = false
    private var protocol: Protocol? = null
    private var handshake: Handshake? = null
    private var server: InetAddress? = null

    // How the call went: a few counters, each one write per event.
    private var step = FailedStep.BEFORE_REQUEST
    private var requestsSent = 0
    private var redirects = 0
    private var wasRedirect = false
    private var failedConnects = 0
    private var isRevalidated = false
    private var errorMessage: String? = null

    /** The answer's headers, kept by reference only; they are read on the background lane. */
    var answerHeaders: Headers? = null
        private set

    /** The last request that went out, with the headers the interceptors added. Dropped after [onFinished]. */
    var sentRequest: Request? = null
        private set

    override fun callStart(call: Call) {
        if (isTokenRefresh) tokenRefreshes.onStarted()
        delegate.callStart(call)
    }

    override fun dnsStart(
        call: Call,
        domainName: String,
    ) {
        dnsAt = now()
        step = FailedStep.DNS
        onNetworkReached()
        delegate.dnsStart(call, domainName)
    }

    override fun dnsEnd(
        call: Call,
        domainName: String,
        inetAddressList: List<InetAddress>,
    ) {
        dns = millisSince(dnsAt)
        delegate.dnsEnd(call, domainName, inetAddressList)
    }

    override fun connectStart(
        call: Call,
        inetSocketAddress: InetSocketAddress,
        proxy: Proxy,
    ) {
        connectAt = now()
        step = FailedStep.CONNECT
        onNetworkReached()
        delegate.connectStart(call, inetSocketAddress, proxy)
    }

    override fun secureConnectStart(call: Call) {
        tlsAt = now()
        step = FailedStep.TLS
        connect = millis(connectAt, tlsAt)
        delegate.secureConnectStart(call)
    }

    override fun secureConnectEnd(
        call: Call,
        handshake: Handshake?,
    ) {
        tls = millisSince(tlsAt)
        delegate.secureConnectEnd(call, handshake)
    }

    override fun connectEnd(
        call: Call,
        inetSocketAddress: InetSocketAddress,
        proxy: Proxy,
        protocol: Protocol?,
    ) {
        // Plain HTTP has no TLS step to end the TCP one.
        if (connect == null) connect = millisSince(connectAt)
        delegate.connectEnd(call, inetSocketAddress, proxy, protocol)
    }

    override fun connectionAcquired(
        call: Call,
        connection: Connection,
    ) {
        onNetworkReached()
        protocol = connection.protocol()
        handshake = connection.handshake()
        server = connection.route().socketAddress.address
        delegate.connectionAcquired(call, connection)
    }

    override fun requestHeadersStart(call: Call) {
        sendAt = now()
        step = FailedStep.SEND
        requestsSent++
        // A redirect counts as followed only when the next request really goes out.
        if (wasRedirect) {
            redirects++
            wasRedirect = false
        }
        delegate.requestHeadersStart(call)
    }

    override fun requestHeadersEnd(
        call: Call,
        request: Request,
    ) {
        onSent()
        sentRequest = request
        delegate.requestHeadersEnd(call, request)
    }

    override fun requestBodyEnd(
        call: Call,
        byteCount: Long,
    ) {
        onSent()
        delegate.requestBodyEnd(call, byteCount)
    }

    override fun responseHeadersEnd(
        call: Call,
        response: Response,
    ) {
        answeredAt = now()
        wait = millis(sentAt, answeredAt)
        httpStatus = response.code
        step = FailedStep.DOWNLOAD
        wasRedirect = response.isRedirect
        answerHeaders = response.headers
        delegate.responseHeadersEnd(call, response)
    }

    override fun responseBodyEnd(
        call: Call,
        byteCount: Long,
    ) {
        val bodyEndedAt = now()
        downloadedAt = bodyEndedAt
        download = millis(answeredAt, bodyEndedAt)
        responseBytes = byteCount
        step = FailedStep.AFTER_ANSWER
        delegate.responseBodyEnd(call, byteCount)
    }

    override fun cacheHit(
        call: Call,
        response: Response,
    ) {
        httpStatus = response.code
        isFromCache = true
        delegate.cacheHit(call, response)
    }

    override fun callEnd(call: Call) {
        finish(failure = null)
        delegate.callEnd(call)
    }

    override fun callFailed(
        call: Call,
        ioe: IOException,
    ) {
        errorMessage = ioe.message
        finish(failure = if (call.isCanceled()) "Cancelled" else ioe.javaClass.simpleName)
        delegate.callFailed(call, ioe)
    }

    // The events below are not timed, only passed on, so the app's own listener misses nothing.

    override fun proxySelectStart(
        call: Call,
        url: HttpUrl,
    ) = delegate.proxySelectStart(call, url)

    override fun proxySelectEnd(
        call: Call,
        url: HttpUrl,
        proxies: List<Proxy>,
    ) = delegate.proxySelectEnd(call, url, proxies)

    override fun connectFailed(
        call: Call,
        inetSocketAddress: InetSocketAddress,
        proxy: Proxy,
        protocol: Protocol?,
        ioe: IOException,
    ) {
        failedConnects++
        delegate.connectFailed(call, inetSocketAddress, proxy, protocol, ioe)
    }

    override fun connectionReleased(
        call: Call,
        connection: Connection,
    ) = delegate.connectionReleased(call, connection)

    override fun requestBodyStart(call: Call) {
        // The headers are out, the body is not: still sending.
        step = FailedStep.SEND
        delegate.requestBodyStart(call)
    }

    override fun requestFailed(
        call: Call,
        ioe: IOException,
    ) = delegate.requestFailed(call, ioe)

    override fun responseHeadersStart(call: Call) = delegate.responseHeadersStart(call)

    override fun responseBodyStart(call: Call) = delegate.responseBodyStart(call)

    override fun responseFailed(
        call: Call,
        ioe: IOException,
    ) = delegate.responseFailed(call, ioe)

    override fun canceled(call: Call) = delegate.canceled(call)

    override fun satisfactionFailure(
        call: Call,
        response: Response,
    ) = delegate.satisfactionFailure(call, response)

    override fun cacheMiss(call: Call) = delegate.cacheMiss(call)

    override fun cacheConditionalHit(
        call: Call,
        cachedResponse: Response,
    ) {
        isRevalidated = true
        delegate.cacheConditionalHit(call, cachedResponse)
    }

    /** The finished call as a record. Runs on the background lane, after [onFinished]. */
    fun toTiming(
        api: String,
        url: String,
        network: String?,
    ): ApiCallTiming =
        ApiCallTiming(
            id = id,
            startedAtMillis = startedAtMillis,
            api = api,
            httpStatus = httpStatus,
            error = error,
            hadTokenRefresh = hadTokenRefresh,
            connection = connectionInfo(),
            url = url,
            steps =
            ApiTimingSteps(
                dns = dns,
                connect = connect,
                tls = tls,
                send = send,
                wait = wait,
                download = download,
                beforeRequest = millis(startedAt, networkAt ?: endedAt),
                afterAnswer = downloadedAt?.let { millis(it, endedAt) } ?: 0.0,
                total = millis(startedAt, endedAt),
            ),
            network = network,
            responseBytes = responseBytes,
            outcome =
            CallOutcome(
                // OkHttp reports a cache hit after a 304 too; only without one was nothing sent.
                fromCache = isFromCache && !isRevalidated,
                revalidated = isRevalidated,
                requestsSent = requestsSent,
                redirects = redirects,
                failedConnects = failedConnects,
                failedIn = step.takeIf { error != null },
                errorMessage = errorMessage?.takeIf { error != null }?.take(MAX_MESSAGE_LENGTH),
            ),
            serverSays = answerHeaders?.let(::serverSaysOf),
        )

    /** Lets go of the request and its headers once the record is made. */
    fun forgetSentRequest() {
        sentRequest = null
        answerHeaders = null
    }

    private fun connectionInfo(): String =
        if (isFromCache && !isRevalidated) {
            "none, answered from the phone's disk cache"
        } else {
            listOfNotNull(
                protocol?.toString(),
                handshake?.tlsVersion?.javaName,
                server?.hostAddress?.let { "server $it" },
            ).joinToString()
        }

    private fun onNetworkReached() {
        if (networkAt == null) networkAt = now()
    }

    private fun onSent() {
        sentAt = now()
        step = FailedStep.WAIT
        send = millis(sendAt, sentAt)
    }

    private fun finish(failure: String?) {
        endedAt = now()
        error = failure
        isFinished = true
        hadTokenRefresh = isTokenRefresh || wasRefreshingAtStart || tokenRefreshes.started.get() != refreshesAtStart
        if (isTokenRefresh) tokenRefreshes.onEnded()
        onFinished(this)
    }

    private fun now(): Long = System.nanoTime()

    private fun millisSince(from: Long): Double = millis(from, now())

    private fun millis(
        from: Long,
        to: Long,
    ): Double = (to - from) / NANOS_PER_MILLI

    private companion object {
        const val NANOS_PER_MILLI = 1e6
        const val IDS_PER_MILLI = 1000L
        const val MAX_MESSAGE_LENGTH = 120
        val sequence = AtomicLong()
    }
}

/** Token refreshes across every client, so a call can tell that one ran while it did. */
internal class TokenRefreshes {
    val started = AtomicInteger()
    val running = AtomicInteger()

    fun onStarted() {
        started.incrementAndGet()
        running.incrementAndGet()
    }

    fun onEnded() {
        running.decrementAndGet()
    }
}
