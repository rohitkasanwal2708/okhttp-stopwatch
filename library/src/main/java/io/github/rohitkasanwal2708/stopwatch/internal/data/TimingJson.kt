package io.github.rohitkasanwal2708.stopwatch.internal.data

import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTimingSteps
import io.github.rohitkasanwal2708.stopwatch.internal.model.CallOutcome
import io.github.rohitkasanwal2708.stopwatch.internal.model.FailedStep
import io.github.rohitkasanwal2708.stopwatch.internal.model.ServerSays
import io.github.rohitkasanwal2708.stopwatch.internal.model.ServerTimingPart
import org.json.JSONArray
import org.json.JSONObject

/** The saved file: one JSON array, one flat object per call. Android's own `org.json` reads and writes it. */
internal fun callsToJson(calls: List<ApiCallTiming>): String =
    JSONArray().apply { calls.forEach { put(it.toJson()) } }.toString()

/** A call that cannot be read is skipped; the others are still returned. */
internal fun callsFromJson(text: String): List<ApiCallTiming> {
    val array = JSONArray(text)
    return (0 until array.length()).mapNotNull { index -> runCatching { array.getJSONObject(index).toCall() }.getOrNull() }
}

private fun ApiCallTiming.toJson(): JSONObject =
    JSONObject()
        .put(ID, id)
        .put(STARTED_AT, startedAtMillis)
        .put(API, api)
        .putOpt(HTTP_STATUS, httpStatus)
        .putOpt(ERROR, error?.take(MAX_TEXT_LENGTH))
        .put(TOKEN_REFRESH, hadTokenRefresh)
        .put(CONNECTION, connection.take(MAX_TEXT_LENGTH))
        .put(URL, url)
        .putOpt(DNS, steps.dns)
        .putOpt(CONNECT, steps.connect)
        .putOpt(TLS, steps.tls)
        .putOpt(SEND, steps.send)
        .putOpt(WAIT, steps.wait)
        .putOpt(DOWNLOAD, steps.download)
        .put(BEFORE_REQUEST, steps.beforeRequest)
        .put(AFTER_ANSWER, steps.afterAnswer)
        .put(TOTAL, steps.total)
        .putOpt(NETWORK, network?.take(MAX_TEXT_LENGTH))
        .putOpt(RESPONSE_BYTES, responseBytes)
        .also { json -> outcome?.let { json.putOutcome(it) } }
        .putOpt(SERVER_SAYS, serverSays?.toJson())

private fun JSONObject.toCall(): ApiCallTiming =
    ApiCallTiming(
        id = getLong(ID),
        startedAtMillis = getLong(STARTED_AT),
        api = getString(API),
        httpStatus = if (isNull(HTTP_STATUS)) null else getInt(HTTP_STATUS),
        error = stringOrNull(ERROR),
        hadTokenRefresh = optBoolean(TOKEN_REFRESH),
        connection = optString(CONNECTION),
        url = optString(URL),
        steps =
        ApiTimingSteps(
            dns = doubleOrNull(DNS),
            connect = doubleOrNull(CONNECT),
            tls = doubleOrNull(TLS),
            send = doubleOrNull(SEND),
            wait = doubleOrNull(WAIT),
            download = doubleOrNull(DOWNLOAD),
            beforeRequest = getDouble(BEFORE_REQUEST),
            afterAnswer = getDouble(AFTER_ANSWER),
            total = getDouble(TOTAL),
        ),
        network = stringOrNull(NETWORK),
        responseBytes = if (isNull(RESPONSE_BYTES)) null else getLong(RESPONSE_BYTES),
        outcome = outcomeOrNull(),
        serverSays = optJSONObject(SERVER_SAYS)?.toServerSays(),
    )

/** Only what the server really said is written, so most calls save an empty object. */
private fun ServerSays.toJson(): JSONObject =
    JSONObject()
        .putOpt(SERVER, server)
        .putOpt(VIA, via)
        .putOpt(CACHE_STATUS, cacheStatus)
        .putOpt(AGE, ageSeconds)
        .putOpt(CONTENT_ENCODING, contentEncoding)
        .also { json ->
            if (timing.isNotEmpty()) {
                json.put(
                    TIMING,
                    JSONArray().apply {
                        timing.forEach { put(JSONObject().put(PART_NAME, it.name).putOpt(PART_MILLIS, it.millis).putOpt(PART_DESCRIPTION, it.description)) }
                    },
                )
            }
        }

private fun JSONObject.toServerSays(): ServerSays {
    val parts = optJSONArray(TIMING)
    return ServerSays(
        timing =
        if (parts == null) {
            emptyList()
        } else {
            (0 until parts.length()).mapNotNull { index ->
                parts.optJSONObject(index)?.let { part ->
                    ServerTimingPart(
                        name = part.optString(PART_NAME),
                        millis = part.doubleOrNull(PART_MILLIS),
                        description = part.stringOrNull(PART_DESCRIPTION),
                    )
                }
            }
        },
        server = stringOrNull(SERVER),
        via = stringOrNull(VIA),
        cacheStatus = stringOrNull(CACHE_STATUS),
        ageSeconds = if (isNull(AGE)) null else optLong(AGE),
        contentEncoding = stringOrNull(CONTENT_ENCODING),
    )
}

private fun JSONObject.putOutcome(outcome: CallOutcome) {
    put(REQUESTS_SENT, outcome.requestsSent)
    // The rest is written only when it says something, so a plain call stays one short object.
    if (outcome.fromCache) put(FROM_CACHE, true)
    if (outcome.revalidated) put(REVALIDATED, true)
    if (outcome.redirects > 0) put(REDIRECTS, outcome.redirects)
    if (outcome.failedConnects > 0) put(FAILED_CONNECTS, outcome.failedConnects)
    putOpt(FAILED_IN, outcome.failedIn?.name)
    putOpt(ERROR_MESSAGE, outcome.errorMessage?.take(MAX_TEXT_LENGTH))
}

/** Null for a call saved before the outcome was recorded. */
private fun JSONObject.outcomeOrNull(): CallOutcome? =
    if (isNull(REQUESTS_SENT)) {
        null
    } else {
        CallOutcome(
            fromCache = optBoolean(FROM_CACHE),
            revalidated = optBoolean(REVALIDATED),
            requestsSent = getInt(REQUESTS_SENT),
            redirects = optInt(REDIRECTS),
            failedConnects = optInt(FAILED_CONNECTS),
            failedIn = stringOrNull(FAILED_IN)?.let { name -> FailedStep.entries.firstOrNull { it.name == name } },
            errorMessage = stringOrNull(ERROR_MESSAGE),
        )
    }

private fun JSONObject.doubleOrNull(name: String): Double? = if (isNull(name)) null else getDouble(name)

private fun JSONObject.stringOrNull(name: String): String? = if (isNull(name)) null else getString(name)

private const val ID = "id"
private const val STARTED_AT = "started_at"
private const val API = "api"
private const val HTTP_STATUS = "http_status"
private const val ERROR = "error"
private const val TOKEN_REFRESH = "token_refresh"
private const val CONNECTION = "connection"
private const val URL = "url"
private const val DNS = "dns"
private const val CONNECT = "connect"
private const val TLS = "tls"
private const val SEND = "send"
private const val WAIT = "wait"
private const val DOWNLOAD = "download"
private const val BEFORE_REQUEST = "before_request"
private const val AFTER_ANSWER = "after_answer"
private const val TOTAL = "total"
private const val NETWORK = "network"
private const val RESPONSE_BYTES = "response_bytes"
private const val REQUESTS_SENT = "requests_sent"
private const val FROM_CACHE = "from_cache"
private const val REVALIDATED = "revalidated"
private const val REDIRECTS = "redirects"
private const val FAILED_CONNECTS = "failed_connects"
private const val FAILED_IN = "failed_in"
private const val ERROR_MESSAGE = "error_message"
private const val SERVER_SAYS = "server_says"
private const val SERVER = "server"
private const val VIA = "via"
private const val CACHE_STATUS = "cache_status"
private const val AGE = "age"
private const val CONTENT_ENCODING = "content_encoding"
private const val TIMING = "timing"
private const val PART_NAME = "name"
private const val PART_MILLIS = "dur"
private const val PART_DESCRIPTION = "desc"

/** Error, connection and network texts are short by nature; this only stops a freak value. */
private const val MAX_TEXT_LENGTH = 120

internal fun callToJson(call: ApiCallTiming): String = call.toJson().toString()

/** Null for a row this build cannot read. */
internal fun callFromJson(text: String): ApiCallTiming? = runCatching { JSONObject(text).toCall() }.getOrNull()
