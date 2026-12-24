package io.github.rohitkasanwal2708.stopwatch.internal.report

import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.FailedStep
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What is known of the request of a call: its method, and its headers when they are still in memory. */
internal class HarRequest(
    val method: String?,
    /** Already without the values of the sensitive headers. Empty when the request is not kept. */
    val headers: List<Pair<String, String>> = emptyList(),
)

/**
 * The calls as a HAR 1.2 file: the format Chrome DevTools, Firefox and Charles import (Network,
 * then "Import HAR file"). It holds times and sizes only: no bodies and no query strings. Made
 * only when the tester shares it.
 */
internal fun harOf(
    calls: List<ApiCallTiming>,
    requestOf: (ApiCallTiming) -> HarRequest? = { null },
): String {
    val entries = JSONArray()
    calls.sortedWith(compareBy({ it.startedAtMillis }, { it.id })).forEach { entries.put(it.toHarEntry(requestOf(it))) }
    val log =
        JSONObject()
            .put("version", "1.2")
            .put("creator", JSONObject().put("name", "HTTP Stopwatch").put("version", "1"))
            .put("pages", JSONArray())
            .put("entries", entries)
    return JSONObject().put("log", log).toString()
}

private fun ApiCallTiming.toHarEntry(request: HarRequest?): JSONObject {
    val timings = harTimings()
    val protocol = connection.substringBefore(',').trim().takeIf { it.isNotEmpty() && !it.startsWith("none") }.orEmpty()
    val entry =
        JSONObject()
            .put("startedDateTime", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US).format(Date(startedAtMillis)))
            // By the format's own rule: the sum of the timings that happened.
            .put("time", TIMING_NAMES.sumOf { name -> timings.optDouble(name).takeIf { it > 0 } ?: 0.0 })
            .put(
                "request",
                JSONObject()
                    .put("method", request?.method ?: methodFromName())
                    .put("url", url)
                    .put("httpVersion", protocol)
                    .put("cookies", JSONArray())
                    .put("headers", headersJson(request?.headers.orEmpty()))
                    .put("queryString", JSONArray())
                    .put("headersSize", -1)
                    .put("bodySize", -1),
            )
            .put(
                "response",
                JSONObject()
                    .put("status", httpStatus ?: 0)
                    .put("statusText", error.orEmpty())
                    .put("httpVersion", protocol)
                    .put("cookies", JSONArray())
                    .put("headers", headersJson(answerHeaders()))
                    // The size of the unpacked body is not known: the body is never read by the profiler.
                    .put("content", JSONObject().put("size", 0).put("mimeType", "x-unknown"))
                    .put("redirectURL", "")
                    .put("headersSize", -1)
                    .put("bodySize", responseBytes ?: -1)
                    .putOpt("_transferSize", responseBytes)
                    .putOpt("_error", error),
            )
            .put("cache", JSONObject())
            .put("timings", timings)
            .put("comment", harComment())
            .put("_api", api)
            .put("_total", steps.total)
            .putOpt("_network", network)
    SERVER_ADDRESS.find(connection)?.let { entry.put("serverIPAddress", it.groupValues[1]) }
    return entry
}

/**
 * The profiler's steps in the format's seven slots. "blocked" is the app's code before the request
 * left; the app's code after the answer has no slot and goes in `_appCodeAfterAnswer`. A failed
 * call has no time for the step it failed in, so what is left of its total goes there.
 */
private fun ApiCallTiming.harTimings(): JSONObject {
    var blocked = steps.beforeRequest
    var dns = steps.dns
    var connect = steps.connect?.let { it + (steps.tls ?: 0.0) }
    var send = steps.send ?: 0.0
    var wait = steps.wait ?: 0.0
    var receive = steps.download ?: 0.0
    if (error != null) {
        val left = (steps.total - blocked - (dns ?: 0.0) - (connect ?: 0.0) - send - wait - receive - steps.afterAnswer).coerceAtLeast(0.0)
        when (outcome?.failedIn) {
            FailedStep.DNS -> dns = (dns ?: 0.0) + left
            FailedStep.CONNECT, FailedStep.TLS -> connect = (connect ?: 0.0) + left
            FailedStep.SEND -> send += left
            FailedStep.WAIT -> wait += left
            FailedStep.DOWNLOAD -> receive += left
            else -> blocked += left
        }
    }
    return JSONObject()
        .put("blocked", blocked)
        .put("dns", dns ?: NOT_APPLICABLE)
        .put("connect", connect ?: NOT_APPLICABLE)
        .put("ssl", steps.tls ?: NOT_APPLICABLE)
        .put("send", send)
        .put("wait", wait)
        .put("receive", receive)
        .put("_appCodeAfterAnswer", steps.afterAnswer)
}

/** The few headers the profiler read from the answer, so an importer can show the encoding and the server's own timing. */
private fun ApiCallTiming.answerHeaders(): List<Pair<String, String>> {
    val says = serverSays ?: return emptyList()
    return listOfNotNull(
        says.contentEncoding?.let { "Content-Encoding" to it },
        says.server?.let { "Server" to it },
        says.via?.let { "Via" to it },
        says.ageSeconds?.let { "Age" to it.toString() },
        says.timing.takeIf { it.isNotEmpty() }?.let { parts ->
            "Server-Timing" to
                parts.joinToString(", ") { part ->
                    part.name + (part.millis?.let { ";dur=$it" } ?: "") + (part.description?.let { ";desc=\"$it\"" } ?: "")
                }
        },
    )
}

private fun ApiCallTiming.harComment(): String =
    listOfNotNull(
        api,
        "total " + formatMillis(steps.total),
        if (hadTokenRefresh) "waited for a token refresh" else null,
        outcomeNote(),
        responsePath(),
    ).joinToString("  ·  ")

/** "GET /v1/wallet" starts with its method. An app that names its APIs differently gets GET. */
private fun ApiCallTiming.methodFromName(): String = api.substringBefore(' ').takeIf { it in METHODS } ?: "GET"

private fun headersJson(headers: List<Pair<String, String>>): JSONArray =
    JSONArray().apply { headers.forEach { (name, value) -> put(JSONObject().put("name", name).put("value", value)) } }

private const val NOT_APPLICABLE = -1
private val TIMING_NAMES = listOf("blocked", "dns", "connect", "send", "wait", "receive")
private val METHODS = setOf("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS")
private val SERVER_ADDRESS = Regex("server ([0-9A-Fa-f.:]+)")
