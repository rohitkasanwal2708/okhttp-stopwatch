package io.github.rohitkasanwal2708.stopwatch.internal.report

import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTimingSteps
import io.github.rohitkasanwal2708.stopwatch.testutils.apiCall
import io.github.rohitkasanwal2708.stopwatch.testutils.apiSteps
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class InsightsTest {
    private val newConnection = apiSteps(dns = 20.0, connect = 60.0, tls = 80.0, total = 600.0)

    @Test
    fun `the four shares add up to all the time spent in calls`() {
        val insights = listOf(apiCall(id = 1), apiCall(id = 2, steps = newConnection)).insights()
        assertThat(insights.totalMillis).isEqualTo(1_020.0)
        assertThat(insights.shares.map { it.part }).isEqualTo(TimePart.entries)
        // Reused: 1 + 400 waiting, 4 download, 15 app code. New: 160 connection, 405 request, 35 app code.
        assertThat(insights.shares.map { it.millis }).containsExactly(160.0, 802.0, 8.0, 50.0).inOrder()
        assertThat(insights.shares.sumOf { it.millis }).isEqualTo(insights.totalMillis)
        assertThat(insights.calls).isEqualTo(2)
        assertThat(insights.apis).isEqualTo(1)
    }

    @Test
    fun `a call that failed while connecting still adds up`() {
        val failed = ApiTimingSteps(dns = 30.0, beforeRequest = 5.0, afterAnswer = 0.0, total = 10_000.0)
        val insights = listOf(apiCall(httpStatus = null, error = "SocketTimeoutException", steps = failed)).insights()
        assertThat(insights.shares.sumOf { it.millis }).isEqualTo(10_000.0)
        assertThat(insights.shares.first().millis).isEqualTo(30.0)
    }

    @Test
    fun `the slowest apis come first, at most five, and one that only failed is left out`() {
        val calls =
            (1L..6L).map { apiCall(id = it, api = "GET /v1/api$it", steps = apiSteps(total = 100.0 * it)) } +
                apiCall(id = 7, api = "GET /v1/broken", httpStatus = 500)
        val slowest = calls.insights().slowest
        assertThat(slowest.map { it.api })
            .containsExactly("GET /v1/api6", "GET /v1/api5", "GET /v1/api4", "GET /v1/api3", "GET /v1/api2").inOrder()
    }

    @Test
    fun `failures are grouped by api and reason, the most frequent first`() {
        val calls =
            listOf(
                apiCall(id = 1),
                apiCall(id = 2, api = "GET /v1/rewards", httpStatus = 500),
                apiCall(id = 3, api = "GET /v1/rewards", httpStatus = 500),
                apiCall(id = 4, api = "GET /v1/rewards", httpStatus = null, error = "UnknownHostException"),
                apiCall(id = 5, api = "GET /v1/home", httpStatus = null),
            )
        val insights = calls.insights()
        assertThat(insights.failedCalls).isEqualTo(4)
        assertThat(insights.failures)
            .containsExactly(
                FailureGroup(api = "GET /v1/rewards", reason = "500", count = 2),
                FailureGroup(api = "GET /v1/home", reason = "no answer", count = 1),
                FailureGroup(api = "GET /v1/rewards", reason = "UnknownHostException", count = 1),
            ).inOrder()
        assertThat(listOf(apiCall()).insights().failures).isEmpty()
    }

    @Test
    fun `it says how often a connection was reused and what a new one cost`() {
        val calls =
            listOf(
                apiCall(id = 1, steps = newConnection),
                apiCall(id = 2, steps = newConnection.copy(dns = 40.0)),
                apiCall(id = 3),
                apiCall(id = 4),
                apiCall(id = 5, httpStatus = null, error = "IOException", steps = apiSteps(wait = null)),
            )
        val insights = calls.insights()
        assertThat(insights.answeredCalls).isEqualTo(4)
        assertThat(insights.reusedConnections).isEqualTo(2)
        assertThat(insights.newConnections).isEqualTo(2)
        assertThat(insights.newConnectionMillis).isEqualTo(170.0)
        assertThat(listOf(apiCall()).insights().newConnectionMillis).isNull()
    }

    @Test
    fun `it adds up what was downloaded and finds the largest answer`() {
        val calls =
            listOf(
                apiCall(id = 1).copy(responseBytes = 600),
                apiCall(id = 2, api = "GET /v1/catalog").copy(responseBytes = 84_000),
                apiCall(id = 3),
            )
        val insights = calls.insights()
        assertThat(insights.bytes).isEqualTo(84_600)
        assertThat(insights.callsWithSize).isEqualTo(2)
        assertThat(insights.largest?.api).isEqualTo("GET /v1/catalog")
    }

    @Test
    fun `no calls give empty numbers`() {
        val insights = emptyList<io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming>().insights()
        assertThat(insights.calls).isEqualTo(0)
        assertThat(insights.totalMillis).isEqualTo(0.0)
        assertThat(insights.largest).isNull()
        assertThat(insights.slowest).isEmpty()
    }
}
