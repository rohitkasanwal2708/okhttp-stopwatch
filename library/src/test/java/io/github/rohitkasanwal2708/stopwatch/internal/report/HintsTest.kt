package io.github.rohitkasanwal2708.stopwatch.internal.report

import com.google.common.truth.Truth.assertThat
import io.github.rohitkasanwal2708.stopwatch.internal.model.ServerSays
import io.github.rohitkasanwal2708.stopwatch.testutils.apiCall
import io.github.rohitkasanwal2708.stopwatch.testutils.apiSteps
import org.junit.Test

class HintsTest {
    @Test
    fun `ordinary calls give no hint`() {
        val calls = (1L..5L).map { apiCall(id = it * 10_000, api = "GET /v1/api$it") }
        assertThat(calls.hints()).isEmpty()
        assertThat(emptyList<io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming>().hints()).isEmpty()
    }

    @Test
    fun `the same api started again within a second is named, a later one is not`() {
        val calls = listOf(apiCall(id = 10_000), apiCall(id = 10_300), apiCall(id = 20_000))
        val hint = calls.hints().single()
        assertThat(hint.title).isEqualTo("Sent twice: GET /v1/wallet")
        assertThat(hint.detail).startsWith("Once it started again")
        assertThat(hint.detail).contains("420.0 ms")
    }

    @Test
    fun `a call that starts right when another ends is a chain`() {
        val home = apiCall(id = 50_000, api = "GET /v1/home", steps = apiSteps(total = 300.0))
        val wallet = apiCall(id = 50_310, api = "GET /v1/wallet", steps = apiSteps(total = 200.0))
        val later = apiCall(id = 90_000, api = "GET /v1/rewards")
        val hint = listOf(later, wallet, home).hints().single()
        assertThat(hint.title).isEqualTo("One after the other: GET /v1/home, then GET /v1/wallet")
        assertThat(hint.detail).contains("saves about 200.0 ms")
    }

    @Test
    fun `a host that opens a new connection for most calls, slow dns and a large plain answer are named`() {
        val fresh = apiSteps(dns = 150.0, connect = 40.0, tls = 60.0, total = 700.0)
        val calls =
            (1L..4L).map { apiCall(id = it * 10_000, api = "GET /v1/api$it", steps = fresh).copy(responseBytes = 50_000) } +
                apiCall(id = 90_000, api = "GET /v1/packed").copy(responseBytes = 50_000, serverSays = ServerSays(contentEncoding = "gzip"))
        val titles = calls.hints().map { it.title }
        assertThat(titles).containsAtLeast("New connection most of the time: host", "Slow DNS", "Not compressed: GET /v1/api1")
        assertThat(titles).doesNotContain("Not compressed: GET /v1/packed")
        // The most costly first: the connections cost more time than the lookups alone.
        assertThat(titles.indexOf("New connection most of the time: host")).isLessThan(titles.indexOf("Slow DNS"))
    }
}
