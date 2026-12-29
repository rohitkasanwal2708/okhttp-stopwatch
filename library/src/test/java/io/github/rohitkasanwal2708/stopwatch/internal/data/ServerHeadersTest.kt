package io.github.rohitkasanwal2708.stopwatch.internal.data

import io.github.rohitkasanwal2708.stopwatch.internal.model.ServerInfo
import io.github.rohitkasanwal2708.stopwatch.internal.model.ServerTimingPart
import io.github.rohitkasanwal2708.stopwatch.internal.report.responsePath
import io.github.rohitkasanwal2708.stopwatch.internal.report.serverTimingText
import io.github.rohitkasanwal2708.stopwatch.internal.report.sizeText
import io.github.rohitkasanwal2708.stopwatch.internal.report.toLines
import io.github.rohitkasanwal2708.stopwatch.testutils.apiCall
import com.google.common.truth.Truth.assertThat
import okhttp3.Headers
import org.junit.Test

class ServerHeadersTest {
    @Test
    fun `server timing is read with its times and descriptions`() {
        val parts = parseServerTiming(listOf("""db;dur=53.2;desc="Database", app;dur=47, cache;desc="Cache Read""""))
        assertThat(parts)
            .containsExactly(
                ServerTimingPart(name = "db", millis = 53.2, description = "Database"),
                ServerTimingPart(name = "app", millis = 47.0),
                ServerTimingPart(name = "cache", description = "Cache Read"),
            ).inOrder()
    }

    @Test
    fun `several header lines are one list, and a comma inside quotes does not split`() {
        val parts = parseServerTiming(listOf("""edge;desc="a, b";dur=5""", "origin; dur=120"))
        assertThat(parts).containsExactly(ServerTimingPart("edge", 5.0, "a, b"), ServerTimingPart("origin", 120.0)).inOrder()
    }

    @Test
    fun `entries without a time or a short description, and text that is not server timing, are skipped`() {
        val long = "x".repeat(80)
        assertThat(parseServerTiming(listOf("miss, cfL4;desc=\"$long\", ;dur=4, dur=5, neg;dur=-1, nan;dur=abc, ok;dur=1"))).containsExactly(ServerTimingPart("ok", 1.0))
        assertThat(parseServerTiming(emptyList())).isEmpty()
        assertThat(parseServerTiming(listOf((1..20).joinToString { "p$it;dur=$it" }))).hasSize(8)
    }

    @Test
    fun `the headers that explain an answer are picked, whatever their case`() {
        val headers =
            Headers.Builder()
                .add("server", "cloudflare")
                .add("VIA", "1.1 varnish")
                .add("cf-cache-status", "HIT")
                .add("X-Cache", "Hit from cloudfront")
                .add("Age", "34")
                .add("Content-Encoding", "br")
                .add("Server-Timing", "origin;dur=88")
                .add("Set-Cookie", "sid=secret")
                .build()
        assertThat(serverInfoOf(headers))
            .isEqualTo(
                ServerInfo(
                    timing = listOf(ServerTimingPart("origin", 88.0)),
                    server = "cloudflare",
                    via = "1.1 varnish",
                    cacheStatus = "HIT",
                    ageSeconds = 34,
                    contentEncoding = "br",
                ),
            )
    }

    @Test
    fun `x-cache is used when there is no cloudflare status, and nothing special gives empty values`() {
        val says = serverInfoOf(Headers.headersOf("X-Cache", "Miss from cloudfront", "Age", "soon", "Content-Encoding", "identity", "Server", "  "))
        assertThat(says).isEqualTo(ServerInfo(cacheStatus = "Miss from cloudfront"))
        assertThat(serverInfoOf(Headers.headersOf())).isEqualTo(ServerInfo())
        assertThat(serverInfoOf(Headers.headersOf("Server", "s".repeat(200))).server).hasLength(60)
    }

    @Test
    fun `the response path is one line and missing without any of its headers`() {
        val full = apiCall().copy(serverInfo = ServerInfo(server = "cloudflare", via = "1.1 varnish", cacheStatus = "HIT", ageSeconds = 34))
        assertThat(full.responsePath()).isEqualTo("cloudflare  ·  via 1.1 varnish  ·  cache HIT  ·  age 34 s")
        assertThat(apiCall().copy(serverInfo = ServerInfo(ageSeconds = 0)).responsePath()).isEqualTo("age 0 s")
        assertThat(apiCall().copy(serverInfo = ServerInfo()).responsePath()).isNull()
        assertThat(apiCall().responsePath()).isNull()
    }

    @Test
    fun `the size says how the body was packed`() {
        val sized = apiCall().copy(responseBytes = 614)
        assertThat(sized.copy(serverInfo = ServerInfo(contentEncoding = "gzip")).sizeText()).isEqualTo("614 B, gzip")
        assertThat(sized.copy(serverInfo = ServerInfo()).sizeText()).isEqualTo("614 B, not compressed")
        // Saved before the headers were read: nothing is known about the packing.
        assertThat(sized.sizeText()).isEqualTo("614 B")
        assertThat(apiCall().sizeText()).isNull()
    }

    @Test
    fun `the numbers show the server's own times under the wait, then the size and the path`() {
        val says =
            ServerInfo(
                timing = listOf(ServerTimingPart("db", 53.2, "Database"), ServerTimingPart("cache", description = "HIT")),
                server = "nginx",
                contentEncoding = "gzip",
            )
        val call = apiCall().copy(responseBytes = 2_048, serverInfo = says)
        assertThat(call.serverTimingText()).isEqualTo("Database 53.2 ms  ·  cache HIT")
        val lines = call.toLines()
        val wait = lines.indexOfFirst { it.label == "Wait for server" }
        assertThat(lines[wait + 1].label).isEqualTo("Server: Database")
        assertThat(lines[wait + 1].value).isEqualTo("53.2 ms")
        assertThat(lines[wait + 1].depth).isEqualTo(lines[wait].depth + 1)
        assertThat(lines[wait + 2].label).isEqualTo("Server: cache")
        assertThat(lines[wait + 2].value).isEqualTo("HIT")
        assertThat(lines.first { it.label == "Response size" }.value).isEqualTo("2.0 KB, gzip")
        assertThat(lines.first { it.label == "Response path" }.value).isEqualTo("nginx")
    }
}
