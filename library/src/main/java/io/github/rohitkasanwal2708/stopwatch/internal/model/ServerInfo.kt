package io.github.rohitkasanwal2708.stopwatch.internal.model

/**
 * What the answer's own headers say about how it was made. Read from the headers on the background
 * thread, after the call ended; every value is optional because most servers send only some.
 */
internal data class ServerInfo(
    /** The parts of the `Server-Timing` header: the server's own split of its time. */
    val timing: List<ServerTimingPart> = emptyList(),
    /** `Server`, such as "cloudflare" or "nginx". */
    val server: String? = null,
    /** `Via`: the proxies the answer came through. */
    val via: String? = null,
    /** `CF-Cache-Status`, or `X-Cache` when that is missing: whether a CDN answered from its cache. */
    val cacheStatus: String? = null,
    /** `Age`: how many seconds the answer sat in a cache. */
    val ageSeconds: Long? = null,
    /** `Content-Encoding`, such as "gzip" or "br". Null when the body came as it is. */
    val contentEncoding: String? = null,
)

/** One entry of `Server-Timing`, such as `db;dur=53.2;desc="Database"`. */
internal data class ServerTimingPart(
    val name: String,
    val millis: Double? = null,
    val description: String? = null,
)
