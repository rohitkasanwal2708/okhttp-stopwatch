package io.github.rohitkasanwal2708.stopwatch.internal.report

import io.github.rohitkasanwal2708.stopwatch.internal.model.TimingStep
import io.github.rohitkasanwal2708.stopwatch.testutils.apiCall
import io.github.rohitkasanwal2708.stopwatch.testutils.apiSteps
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TimingReportTest {
    private val newConnection = apiSteps(dns = 20.0, connect = 60.0, tls = 80.0, total = 600.0)

    @Test
    fun `the groups add up to the total`() {
        assertThat(newConnection.connection).isEqualTo(160.0)
        assertThat(newConnection.request).isEqualTo(405.0)
        assertThat(newConnection.appCode).isEqualTo(35.0)
        assertThat(newConnection.insideOkHttp).isEqualTo(22.0)
    }

    @Test
    fun `the text block names a new connection and indents its steps`() {
        val block = apiCall(steps = newConnection).toTextBlock().lines()

        assertThat(block.first()).isEqualTo("API: GET /v1/wallet")
        assertThat(block).contains("Total time              : 600.0 ms")
        assertThat(block).contains("  Connection time       : 160.0 ms  (new connection)")
        assertThat(block).contains("    DNS lookup          : 20.0 ms")
        assertThat(block).contains("HTTP status             : 200")
    }

    @Test
    fun `the logcat line is one line with the three groups`() {
        val reused = apiCall().copy(network = "Wi-Fi", responseBytes = 646)
        assertThat(reused.toLogLine())
            .isEqualTo("GET /v1/wallet  200  420.0 ms  (connection reused, request 405.0, app code 15.0)  646 B  Wi-Fi")
        assertThat(apiCall(steps = newConnection).toLogLine())
            .isEqualTo("GET /v1/wallet  200  600.0 ms  (connection 160.0, request 405.0, app code 35.0)")
        val failed = apiCall(httpStatus = null, error = "UnknownHostException", hadTokenRefresh = true, steps = apiSteps(wait = null))
        assertThat(failed.toLogLine()).startsWith("GET /v1/wallet  UnknownHostException  420.0 ms  (connection -, ")
        assertThat(failed.toLogLine()).endsWith("  token refresh")
    }

    @Test
    fun `a token refresh is named only on the calls it touched`() {
        assertThat(apiCall().toLines().map { it.label }).doesNotContain("Token refresh")
        assertThat(apiCall(hadTokenRefresh = true).toLines().map { it.label }).contains("Token refresh")
    }

    @Test
    fun `a reused connection shows zero and no steps`() {
        val lines = apiCall().toLines().associate { it.label to it.value }

        assertThat(lines["Connection time"]).isEqualTo("0.0 ms  (reused connection)")
        assertThat(lines["DNS lookup"]).isEqualTo("-")
        assertThat(lines).doesNotContainKey("Failed")
    }

    @Test
    fun `a call without an answer says why`() {
        val call = apiCall(httpStatus = null, error = "UnknownHostException", steps = apiSteps(wait = null))
        val lines = call.toLines().associate { it.label to it.value }

        assertThat(lines["HTTP status"]).isEqualTo("no answer")
        assertThat(lines["Failed"]).isEqualTo("UnknownHostException")
        assertThat(lines["Connection time"]).isEqualTo("-")
    }

    @Test
    fun `the summary covers one api and leaves out calls that say nothing about its speed`() {
        val calls =
            listOf(
                apiCall(id = 1, steps = apiSteps(total = 400.0)),
                apiCall(id = 2, steps = newConnection),
                apiCall(id = 3, api = "GET /v1/rewards", steps = apiSteps(total = 9_000.0)),
                apiCall(id = 4, httpStatus = 500, steps = apiSteps(total = 9_000.0)),
                apiCall(id = 5, error = "Cancelled", steps = apiSteps(total = 9_000.0)),
                apiCall(id = 6, hadTokenRefresh = true, steps = apiSteps(total = 9_000.0)),
                // Answered by the disk cache: no wait for the server.
                apiCall(id = 7, steps = apiSteps(wait = null, total = 2.0)),
            )

        val summary = calls.filter { it.api == "GET /v1/wallet" }.summary()
        val total = summary.steps.single { it.step == TimingStep.TOTAL }
        val dns = summary.steps.single { it.step == TimingStep.DNS }

        assertThat(summary.countedCalls).isEqualTo(2)
        assertThat(summary.newConnections).isEqualTo(1)
        assertThat(listOf(total.average, total.min, total.max)).containsExactly(500.0, 400.0, 600.0).inOrder()
        // Only the new connection looked the name up, so the reused one must not halve it.
        assertThat(dns.average).isEqualTo(20.0)
    }

    @Test
    fun `the summary of all apis mixes every counted call`() {
        val calls =
            listOf(
                apiCall(id = 1, steps = apiSteps(total = 400.0)),
                apiCall(id = 2, api = "GET /v1/rewards", steps = apiSteps(total = 800.0)),
                apiCall(id = 3, api = "POST /v1/home", httpStatus = 500, steps = apiSteps(total = 9_000.0)),
            )

        val summary = calls.summary()
        val total = summary.steps.single { it.step == TimingStep.TOTAL }

        assertThat(summary.countedCalls).isEqualTo(2)
        assertThat(listOf(total.average, total.min, total.max)).containsExactly(600.0, 400.0, 800.0).inOrder()
    }

    @Test
    fun `each api gets one line, the slowest first and one that only failed last`() {
        val calls =
            listOf(
                apiCall(id = 1, api = "GET /v1/streaks", httpStatus = 500, steps = apiSteps(total = 9_000.0)),
                apiCall(id = 2, steps = apiSteps(total = 300.0)),
                apiCall(id = 3, api = "POST /v1/home", steps = apiSteps(total = 700.0)),
                apiCall(id = 4, steps = apiSteps(total = 500.0)),
            )

        val totals = calls.totalsByApi()

        assertThat(totals.map { it.api }).containsExactly("POST /v1/home", "GET /v1/wallet", "GET /v1/streaks").inOrder()
        assertThat(totals.map { it.countedCalls }).containsExactly(1, 2, 0).inOrder()
        assertThat(totals.map { it.total.average }).containsExactly(700.0, 400.0, null).inOrder()
        assertThat(totals[1].total.min).isEqualTo(300.0)
        assertThat(totals[1].total.max).isEqualTo(500.0)
    }

    @Test
    fun `the median ignores one slow call and the ninety percent line needs ten calls`() {
        val totals = listOf(500.0, 300.0, 400.0, 9_000.0)
        val few = totals.mapIndexed { index, total -> apiCall(id = index.toLong(), steps = apiSteps(total = total)) }.summary()
        val ten = (1..10).map { apiCall(id = it.toLong(), steps = apiSteps(total = it * 100.0)) }.summary()

        assertThat(few.median).isEqualTo(450.0)
        assertThat(few.ninetyPercentUnder).isNull()
        assertThat(ten.median).isEqualTo(550.0)
        assertThat(ten.ninetyPercentUnder).isEqualTo(900.0)
    }

    @Test
    fun `calls that overlap are found in the order they started`() {
        val call = apiCall(id = 1_000, steps = apiSteps(total = 500.0))
        val early = apiCall(id = 700, api = "POST /v1/home", steps = apiSteps(total = 400.0))
        val late = apiCall(id = 1_400, api = "GET /v1/rewards", steps = apiSteps(total = 900.0))
        val before = apiCall(id = 400, steps = apiSteps(total = 600.0))
        val after = apiCall(id = 1_500)

        assertThat(listOf(after, late, call, early, before).runningWith(call)).containsExactly(early, call, late).inOrder()
        assertThat(listOf(after, call, before).runningWith(call)).isEmpty()
    }

    @Test
    fun `the shared text has the call and the numbers of its api`() {
        val call = apiCall(steps = apiSteps(total = 420.0)).copy(network = "Wi-Fi", responseBytes = 2_048)

        val text = shareTextOf(call, listOf(call).summary())

        assertThat(text).startsWith("API: GET /v1/wallet\n")
        assertThat(text).contains("\nResponse size           : 2.0 KB\nNetwork                 : Wi-Fi\n")
        assertThat(text).contains("\nAverage of 1 calls, 0 with a new connection\nMedian 420.0 ms\n")
        assertThat(text).contains("\nTotal time                   420.0     420.0     420.0\n")
    }

    @Test
    fun `an api with no counted call has empty numbers`() {
        val summary = listOf(apiCall(httpStatus = 401)).summary()

        assertThat(summary.countedCalls).isEqualTo(0)
        assertThat(summary.steps.map { it.average }.distinct()).containsExactly(null)
        assertThat(formatMillis(null)).isEqualTo("-")
    }
}
