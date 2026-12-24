package io.github.rohitkasanwal2708.stopwatch.internal.report

import io.github.rohitkasanwal2708.stopwatch.internal.HttpStopwatchFileProvider
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTimingSteps
import io.github.rohitkasanwal2708.stopwatch.internal.model.CallOutcome
import io.github.rohitkasanwal2708.stopwatch.internal.model.FailedStep
import io.github.rohitkasanwal2708.stopwatch.internal.model.ServerSays
import io.github.rohitkasanwal2708.stopwatch.internal.model.ServerTimingPart
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyNote
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyText
import io.github.rohitkasanwal2708.stopwatch.testutils.apiCall
import io.github.rohitkasanwal2708.stopwatch.testutils.exchange
import io.github.rohitkasanwal2708.stopwatch.testutils.apiSteps
import com.google.common.truth.Truth.assertThat
import org.json.JSONObject
import org.junit.Test

class HarTest {
    @Test
    fun `the file has the shape importers expect and the calls in the order they started`() {
        val log = JSONObject(harOf(listOf(apiCall(id = 2_000), apiCall(id = 1_000)))).getJSONObject("log")
        assertThat(log.getString("version")).isEqualTo("1.2")
        assertThat(log.getJSONObject("creator").getString("name")).isEqualTo("HTTP Stopwatch")
        assertThat(log.getJSONArray("pages").length()).isEqualTo(0)
        val entries = log.getJSONArray("entries")
        assertThat(entries.length()).isEqualTo(2)
        val first = entries.getJSONObject(0)
        assertThat(first.getString("startedDateTime")).matches("""1970-01-01T\d\d:\d\d:01\.000[+-]\d\d:\d\d""")
        listOf("request", "response", "cache", "timings").forEach { assertThat(first.has(it)).isTrue() }
        listOf("method", "url", "httpVersion", "cookies", "headers", "queryString", "headersSize", "bodySize")
            .forEach { assertThat(first.getJSONObject("request").has(it)).isTrue() }
        listOf("status", "statusText", "httpVersion", "cookies", "headers", "content", "redirectURL", "headersSize", "bodySize")
            .forEach { assertThat(first.getJSONObject("response").has(it)).isTrue() }
        assertThat(JSONObject(harOf(emptyList())).getJSONObject("log").getJSONArray("entries").length()).isEqualTo(0)
    }

    @Test
    fun `a call on a new connection fills every timing, and the time is their sum`() {
        val call = apiCall(steps = apiSteps(dns = 20.0, connect = 60.0, tls = 80.0, total = 600.0)).copy(responseBytes = 614)
        val entry = entryOf(harOf(listOf(call)))
        val timings = entry.getJSONObject("timings")
        assertThat(timings.getDouble("blocked")).isEqualTo(5.0)
        assertThat(timings.getDouble("dns")).isEqualTo(20.0)
        // The format counts the TLS handshake as part of connecting.
        assertThat(timings.getDouble("connect")).isEqualTo(140.0)
        assertThat(timings.getDouble("ssl")).isEqualTo(80.0)
        assertThat(timings.getDouble("send")).isEqualTo(1.0)
        assertThat(timings.getDouble("wait")).isEqualTo(400.0)
        assertThat(timings.getDouble("receive")).isEqualTo(4.0)
        assertThat(timings.getDouble("_appCodeAfterAnswer")).isEqualTo(8.0)
        assertThat(entry.getDouble("time")).isEqualTo(570.0)
        assertThat(entry.getDouble("_total")).isEqualTo(600.0)
        assertThat(entry.getString("serverIPAddress")).isEqualTo("10.0.0.1")
        assertThat(entry.getJSONObject("request").getString("httpVersion")).isEqualTo("h2")
        assertThat(entry.getJSONObject("request").getString("method")).isEqualTo("GET")
        assertThat(entry.getJSONObject("request").getString("url")).isEqualTo("https://host/v1/wallet")
        assertThat(entry.getJSONObject("response").getInt("status")).isEqualTo(200)
        assertThat(entry.getJSONObject("response").getLong("bodySize")).isEqualTo(614)
        assertThat(entry.getString("comment")).startsWith("GET /v1/wallet  ·  total 600.0 ms")
    }

    @Test
    fun `a reused connection has no dns, connect or ssl`() {
        val timings = entryOf(harOf(listOf(apiCall()))).getJSONObject("timings")
        assertThat(listOf("dns", "connect", "ssl").map { timings.getInt(it) }).containsExactly(-1, -1, -1)
    }

    @Test
    fun `a failed call puts the time it lost into the step it failed in`() {
        val steps = ApiTimingSteps(send = 1.0, beforeRequest = 4.0, afterAnswer = 0.0, total = 10_005.0)
        val failed =
            apiCall(httpStatus = null, error = "SocketTimeoutException", steps = steps)
                .copy(outcome = CallOutcome(failedIn = FailedStep.WAIT, errorMessage = "timeout"))
        val entry = entryOf(harOf(listOf(failed)))
        assertThat(entry.getJSONObject("timings").getDouble("wait")).isEqualTo(10_000.0)
        assertThat(entry.getDouble("time")).isEqualTo(10_005.0)
        assertThat(entry.getJSONObject("response").getInt("status")).isEqualTo(0)
        assertThat(entry.getJSONObject("response").getString("_error")).isEqualTo("SocketTimeoutException")
        assertThat(entry.getString("comment")).contains("Failed while waiting for the server: timeout")
        // Without the step, the lost time is not guessed into the network.
        val unknown = entryOf(harOf(listOf(failed.copy(outcome = null)))).getJSONObject("timings")
        assertThat(unknown.getDouble("blocked")).isEqualTo(10_004.0)
        assertThat(unknown.getDouble("wait")).isEqualTo(0.0)
    }

    @Test
    fun `the request carries the headers it was given, and what the server said becomes answer headers`() {
        val says = ServerSays(timing = listOf(ServerTimingPart("db", 53.2, "Database"), ServerTimingPart("edge", 3.0)), server = "nginx", contentEncoding = "gzip")
        val call = apiCall(api = "orders.create").copy(serverSays = says)
        val kept = exchange(method = "POST", requestBody = BodyText("{\"id\":7}", BodyNote.COMPLETE, "application/json", 8)).copy(responseHeaders = emptyList())
        val entry = entryOf(harOf(listOf(call)) { kept })
        assertThat(entry.getJSONObject("request").getString("method")).isEqualTo("POST")
        val sent = entry.getJSONObject("request").getJSONArray("headers")
        assertThat((0 until sent.length()).map { sent.getJSONObject(it).getString("name") + "=" + sent.getJSONObject(it).getString("value") })
            .containsExactly("Authorization=<hidden>", "X-App=demo").inOrder()
        assertThat(entry.getJSONObject("request").getString("url")).isEqualTo("https://host/v1/wallet?page=2")
        assertThat(entry.getJSONObject("request").getJSONObject("postData").getString("text")).isEqualTo("{\"id\":7}")
        assertThat(entry.getJSONObject("response").getJSONObject("content").getString("text")).isEqualTo("{\"coins\":5}")
        val answered = entry.getJSONObject("response").getJSONArray("headers")
        val byName = (0 until answered.length()).associate { answered.getJSONObject(it).getString("name") to answered.getJSONObject(it).getString("value") }
        assertThat(byName).containsExactly("Content-Encoding", "gzip", "Server", "nginx", "Server-Timing", "db;dur=53.2;desc=\"Database\", edge;dur=3.0")
        // A name that does not start with a method, and nothing kept of the request: GET, no headers.
        val plain = entryOf(harOf(listOf(call))).getJSONObject("request")
        assertThat(plain.getString("method")).isEqualTo("GET")
        assertThat(plain.getJSONArray("headers").length()).isEqualTo(0)
    }

    @Test
    fun `only plain file names can be shared`() {
        listOf("api-profiler-20261224-140211.har", "calls.csv", "a").forEach { assertThat(HttpStopwatchFileProvider.isExportName(it)).isTrue() }
        listOf("", "../calls.json", "a/b.har", ".hidden", "name with space.har", "x".repeat(100)).forEach {
            assertThat(HttpStopwatchFileProvider.isExportName(it)).isFalse()
        }
        assertThat(HttpStopwatchFileProvider.mimeTypeOf("a.har")).isEqualTo("application/json")
        assertThat(HttpStopwatchFileProvider.mimeTypeOf("a.csv")).isEqualTo("text/csv")
        assertThat(HttpStopwatchFileProvider.mimeTypeOf("a")).isEqualTo("application/octet-stream")
    }

    private fun entryOf(har: String): JSONObject = JSONObject(har).getJSONObject("log").getJSONArray("entries").getJSONObject(0)
}
