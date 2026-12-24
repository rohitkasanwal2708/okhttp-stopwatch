package io.github.rohitkasanwal2708.stopwatch

/**
 * One finished call, as handed to an [HttpCallListener]. Times are in milliseconds; a step that did
 * not happen is null, for example [dnsMillis] on a connection that was already open.
 */
class HttpCall(
    /** The name calls to one API share, such as `GET /v1/orders/{id}`. */
    val api: String,
    val method: String,
    /** Without the query. */
    val url: String,
    /** Null when no answer came. */
    val status: Int?,
    /** Null when the call ended normally. */
    val error: String?,
    val startedAtMillis: Long,
    val totalMillis: Double,
    val dnsMillis: Double?,
    val connectMillis: Double?,
    val tlsMillis: Double?,
    val sendMillis: Double?,
    val waitMillis: Double?,
    val downloadMillis: Double?,
    val connectionReused: Boolean,
    val fromCache: Boolean,
    /** Size of the answer's body as it came over the network. */
    val responseBytes: Long?,
) {
    override fun toString(): String = "$api ${status ?: error} ${totalMillis.toLong()} ms"
}

/** Told about every finished call, on a background thread. Keep it quick. */
fun interface HttpCallListener {
    fun onCall(call: HttpCall)
}
