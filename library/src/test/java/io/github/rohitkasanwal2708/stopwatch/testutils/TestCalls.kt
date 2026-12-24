package io.github.rohitkasanwal2708.stopwatch.testutils

import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTimingSteps
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyNote
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyText
import io.github.rohitkasanwal2708.stopwatch.internal.model.Exchange

/** A normal call over a connection that was already open. */
internal fun apiCall(
    id: Long = 1,
    api: String = "GET /v1/wallet",
    httpStatus: Int? = 200,
    error: String? = null,
    hadTokenRefresh: Boolean = false,
    steps: ApiTimingSteps = apiSteps(),
) = ApiCallTiming(
    id = id,
    startedAtMillis = id,
    api = api,
    httpStatus = httpStatus,
    error = error,
    hadTokenRefresh = hadTokenRefresh,
    connection = "h2, TLSv1.3, server 10.0.0.1",
    url = "https://host/v1/wallet",
    steps = steps,
)

/** A GET with a login header and a small JSON answer. */
internal fun exchange(
    callId: Long = 1,
    method: String = "GET",
    url: String = "https://host/v1/wallet?page=2",
    requestBody: BodyText = BodyText(null, BodyNote.EMPTY),
    responseBody: BodyText = BodyText("{\"coins\":5}", BodyNote.COMPLETE, "application/json", 11),
) = Exchange(
    callId = callId,
    method = method,
    url = url,
    requestHeaders = listOf("Authorization" to "Bearer jwt-1", "X-App" to "demo"),
    requestBody = requestBody,
    responseHeaders = listOf("Content-Type" to "application/json", "Set-Cookie" to "sid=1"),
    responseBody = responseBody,
)

internal fun apiSteps(
    dns: Double? = null,
    connect: Double? = null,
    tls: Double? = null,
    wait: Double? = 400.0,
    total: Double = 420.0,
) = ApiTimingSteps(
    dns = dns,
    connect = connect,
    tls = tls,
    send = 1.0,
    wait = wait,
    download = 4.0,
    beforeRequest = 5.0,
    afterAnswer = 8.0,
    total = total,
)
