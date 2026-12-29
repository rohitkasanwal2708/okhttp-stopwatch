package io.github.rohitkasanwal2708.stopwatch.internal.report

import io.github.rohitkasanwal2708.stopwatch.internal.model.CallOutcome
import io.github.rohitkasanwal2708.stopwatch.internal.model.FailedStep
import io.github.rohitkasanwal2708.stopwatch.internal.model.ServerInfo
import io.github.rohitkasanwal2708.stopwatch.internal.model.TimingStep
import io.github.rohitkasanwal2708.stopwatch.testutils.apiCall
import io.github.rohitkasanwal2708.stopwatch.testutils.apiSteps
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CsvTest {
    @Test
    fun `there is a header and one row per call, oldest first, every row as wide as the header`() {
        val rows = csvOf(listOf(apiCall(id = 2_000), apiCall(id = 1_000, api = "GET /v1/home"))).split("\r\n")
        assertThat(rows.last()).isEmpty()
        assertThat(rows).hasSize(4)
        val header = rows[0].split(",")
        assertThat(header.take(6)).containsExactly("Started at", "API", "URL", "HTTP status", "Error", "Total time (ms)").inOrder()
        assertThat(header.filter { it.endsWith("(ms)") }).hasSize(TimingStep.entries.size)
        assertThat(rows[1]).contains(",GET /v1/home,")
        assertThat(rows[2]).contains(",GET /v1/wallet,")
        assertThat(rows.take(3).map { it.split(",").size }.distinct()).hasSize(1)
    }

    @Test
    fun `a step that did not happen is an empty cell, and numbers have no thousands separator`() {
        val header = csvOf(emptyList()).trim().split(",")
        val reused = csvOf(listOf(apiCall(steps = apiSteps(total = 12_345.67)))).split("\r\n")[1].split(",")
        assertThat(reused[header.indexOf("Total time (ms)")]).isEqualTo("12345.7")
        assertThat(reused[header.indexOf("DNS lookup (ms)")]).isEmpty()
        assertThat(reused[header.indexOf("Wait for server (ms)")]).isEqualTo("400.0")
        assertThat(reused[header.indexOf("Connection was")]).isEqualTo("reused")
        assertThat(reused[header.indexOf("In the averages")]).isEqualTo("yes")
        val fresh = csvOf(listOf(apiCall(steps = apiSteps(dns = 20.0, connect = 60.0, tls = 80.0)))).split("\r\n")[1].split(",")
        assertThat(fresh[header.indexOf("DNS lookup (ms)")]).isEqualTo("20.0")
        assertThat(fresh[header.indexOf("Connection was")]).isEqualTo("new")
    }

    @Test
    fun `how the call went and what the server said have their own columns`() {
        val header = csvOf(emptyList()).trim().split(",")
        val call =
            apiCall(httpStatus = null, error = "SocketTimeoutException")
                .copy(
                    responseBytes = 614,
                    network = "Wi-Fi",
                    outcome = CallOutcome(requestsSent = 3, redirects = 1, failedIn = FailedStep.WAIT, errorMessage = "timeout"),
                    serverInfo = ServerInfo(server = "nginx", contentEncoding = "gzip"),
                )
        val row = csvOf(listOf(call)).split("\r\n")[1].split(",")
        fun cell(name: String) = row[header.indexOf(name)]
        assertThat(cell("HTTP status")).isEmpty()
        assertThat(cell("Error")).isEqualTo("SocketTimeoutException")
        assertThat(cell("Response size (bytes)")).isEqualTo("614")
        assertThat(cell("Content encoding")).isEqualTo("gzip")
        assertThat(cell("Network")).isEqualTo("Wi-Fi")
        assertThat(cell("Requests sent")).isEqualTo("3")
        assertThat(cell("Redirects")).isEqualTo("1")
        assertThat(cell("Retries")).isEqualTo("1")
        assertThat(cell("From cache")).isEqualTo("no")
        assertThat(cell("Failed while")).isEqualTo("waiting for the server")
        assertThat(cell("Error message")).isEqualTo("timeout")
        assertThat(cell("Response path")).isEqualTo("nginx")
        assertThat(cell("In the averages")).isEqualTo("no")
    }

    @Test
    fun `commas, quotes and line breaks are quoted, and a text that looks like a formula is defused`() {
        val call =
            apiCall(api = "orders, \"new\"", httpStatus = null, error = "=HYPERLINK(\"http://x\")")
                .copy(outcome = CallOutcome(failedIn = FailedStep.DNS, errorMessage = "first line\nsecond"))
        val csv = csvOf(listOf(call))
        assertThat(csv).contains(",\"orders, \"\"new\"\"\",")
        assertThat(csv).contains(",\"'=HYPERLINK(\"\"http://x\"\")\",")
        assertThat(csv).contains(",\"first line\nsecond\",")
        // Still two records: the line break is inside quotes.
        assertThat(csv.split("\r\n")).hasSize(3)
    }
}
