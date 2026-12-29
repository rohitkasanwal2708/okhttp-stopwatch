package io.github.rohitkasanwal2708.stopwatch

/**
 * One finished call, as handed to an [HttpCallListener]. Times are in milliseconds; a step that did
 * not happen is null, for example [dnsMillis] on a connection that was already open.
 */
public class HttpCall(
    /** The name calls to one API share, such as `GET /v1/orders/{id}`. */
    public val api: String,
    public val method: String,
    /** Without the query. */
    public val url: String,
    /** Null when no answer came. */
    public val status: Int?,
    /** Null when the call ended normally. */
    public val error: String?,
    public val startedAtMillis: Long,
    public val totalMillis: Double,
    public val dnsMillis: Double?,
    public val connectMillis: Double?,
    public val tlsMillis: Double?,
    public val sendMillis: Double?,
    public val waitMillis: Double?,
    public val downloadMillis: Double?,
    public val connectionReused: Boolean,
    public val fromCache: Boolean,
    /** Size of the answer's body as it came over the network. */
    public val responseBytes: Long?,
) {
    override fun toString(): String = "$api ${status ?: error} ${totalMillis.toLong()} ms"
}

/** Told about every finished call, on a background thread. Keep it quick. */
public fun interface HttpCallListener {
    public fun onCall(call: HttpCall)
}
