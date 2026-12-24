package io.github.rohitkasanwal2708.stopwatch.internal.model

/** One finished API call. It never holds a header, a body, a token or the URL's query. */
internal data class ApiCallTiming(
    /** Unique, and higher for a later start. */
    val id: Long,
    val startedAtMillis: Long,
    /** Method and path, with ids left out so calls to one API compare: `GET v1/orderDetails/{id}`. */
    val api: String,
    /** Null when no answer came. */
    val httpStatus: Int?,
    val error: String?,
    /** A login-token refresh ran during the call, so its time is not this API's own. */
    val hadTokenRefresh: Boolean,
    /** Protocol, TLS version and server address. */
    val connection: String,
    val url: String,
    val steps: ApiTimingSteps,
    /** `Wi-Fi + VPN`; null when it is not known, as for calls saved by an older build. */
    val network: String? = null,
    /** Size of the answer's body as it came over the network, so compressed. */
    val responseBytes: Long? = null,
    /** Null for a call saved before this was recorded. */
    val outcome: CallOutcome? = null,
    /** Null when no answer came from the network, and for a call saved before this was recorded. */
    val serverSays: ServerSays? = null,
) {
    /** Only a normal answer from the server says how fast an API is. */
    val isCounted: Boolean
        get() = error == null && httpStatus in SUCCESS_CODES && steps.isAnsweredByServer && !hadTokenRefresh

    val endedAtMillis: Long
        get() = startedAtMillis + steps.total.toLong()

    /** Long enough for someone to notice the wait. The app sets [slowMillis] in its config. */
    fun isSlow(slowMillis: Long): Boolean = steps.total >= slowMillis

    private companion object {
        val SUCCESS_CODES = 200..299
    }
}

/** How long each step took, in milliseconds. Null means the step did not happen. */
internal data class ApiTimingSteps(
    val dns: Double? = null,
    val connect: Double? = null,
    val tls: Double? = null,
    val send: Double? = null,
    val wait: Double? = null,
    val download: Double? = null,
    val beforeRequest: Double,
    val afterAnswer: Double,
    val total: Double,
) {
    /** False when the call went over a connection that was already open. */
    val isNewConnection: Boolean
        get() = connect != null

    /** False when the call failed before an answer, or the phone's disk cache answered it. */
    val isAnsweredByServer: Boolean
        get() = wait != null

    val connection: Double?
        get() = if (isNewConnection) sum(dns, connect, tls) else null

    val request: Double
        get() = sum(send, wait, download)

    val appCode: Double
        get() = (total - sum(dns, connect, tls) - request).coerceAtLeast(0.0)

    val insideOkHttp: Double
        get() = (appCode - beforeRequest - afterAnswer).coerceAtLeast(0.0)

    private fun sum(vararg steps: Double?): Double = steps.sumOf { it ?: 0.0 }
}
