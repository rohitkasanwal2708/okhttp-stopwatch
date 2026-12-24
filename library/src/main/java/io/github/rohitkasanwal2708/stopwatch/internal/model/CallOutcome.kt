package io.github.rohitkasanwal2708.stopwatch.internal.model

/**
 * How a call went, beyond its times. Counted with a few integers while the call runs; the defaults
 * are a call that was sent once and answered by the server.
 */
internal data class CallOutcome(
    /** Answered from OkHttp's disk cache: no request went out. */
    val fromCache: Boolean = false,
    /** The server said "not changed" (304) and the body was read from the disk cache. */
    val revalidated: Boolean = false,
    /** How often the request went to the network: the first time, redirects and retries. */
    val requestsSent: Int = 1,
    val redirects: Int = 0,
    /** Addresses that refused or timed out before one connected. */
    val failedConnects: Int = 0,
    /** For a failed call, what it was doing when it failed. */
    val failedIn: FailedStep? = null,
    /** The exception's own message, such as "timeout" or "Connection reset". */
    val errorMessage: String? = null,
) {
    /** Sent again without a redirect: after a 401, a dropped connection, or by an interceptor of the app. */
    val retries: Int
        get() = (requestsSent - 1 - redirects).coerceAtLeast(0)
}

/** Where a call was when it failed, in the order a call goes through them. */
internal enum class FailedStep(val label: String) {
    BEFORE_REQUEST("app code, before the request was sent"),
    DNS("DNS lookup"),
    CONNECT("connecting to the server"),
    TLS("TLS handshake"),
    SEND("sending the request"),
    WAIT("waiting for the server"),
    DOWNLOAD("downloading the answer"),
    AFTER_ANSWER("app code, after the answer"),
}
