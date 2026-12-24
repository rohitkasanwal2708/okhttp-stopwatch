package io.github.rohitkasanwal2708.stopwatch.internal.data

import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.testutils.DirectLane
import com.google.common.truth.Truth.assertThat
import okhttp3.Address
import okhttp3.Authenticator
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Connection
import okhttp3.ConnectionSpec
import okhttp3.Dns
import okhttp3.EventListener
import okhttp3.Handshake
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Timeout
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.Socket
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory

/**
 * What the profiler costs the app that carries it, measured on the JVM: the time it adds to a
 * call, and the memory and disk it holds when it is as full as it gets. The numbers are printed,
 * so a run shows them; the bounds asserted are deliberately far above them and only catch a
 * mistake that makes the cost a different order of magnitude. A phone is slower than this
 * machine, so read the times as a floor, not as what a phone shows.
 */
class ListenerCostTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `the listener adds little to a call's own thread and the rest runs on the background lane`() {
        val lane = QueueLane()
        val config = HttpStopwatchConfig.Builder().build()
        val store = TimingStore(lane = lane, file = { null }, config = { config })
        val recorder = Recorder(config = { config }, store = store, lane = lane, networkName = { "Wi-Fi" }, log = { _, _ -> })
        val profiled = ProfilerEventListenerFactory(delegate = null, isEnabled = { true }, recorder = { recorder })
        val none = EventListener.Factory { EventListener.NONE }
        val calls = (0 until APIS).map { FakeCall(request(it)) }

        // Long enough for the JIT to compile both paths before anything is timed.
        repeat(WARM_UP_ROUNDS) {
            drive(profiled, calls, SIMULATED_CALLS)
            lane.drain()
            drive(none, calls, SIMULATED_CALLS)
        }
        val withProfiler = ArrayList<Double>()
        val withoutProfiler = ArrayList<Double>()
        val onLane = ArrayList<Double>()
        repeat(ROUNDS) {
            withoutProfiler += nanosPerCall { drive(none, calls, SIMULATED_CALLS) }
            withProfiler += nanosPerCall { drive(profiled, calls, SIMULATED_CALLS) }
            onLane += nanosPerCall { lane.drain() }
        }
        val extra = withProfiler.median() - withoutProfiler.median()
        println(
            String.format(
                Locale.US,
                "HTTP Stopwatch listener cost (JVM, %d simulated calls x %d rounds, median): " +
                    "%.2f us extra per call on the call's own thread (%.2f us with the profiler, %.2f us with EventListener.NONE); " +
                    "%.2f us per call on the background lane",
                SIMULATED_CALLS,
                ROUNDS,
                extra / NANOS_PER_MICRO,
                withProfiler.median() / NANOS_PER_MICRO,
                withoutProfiler.median() / NANOS_PER_MICRO,
                onLane.median() / NANOS_PER_MICRO,
            ),
        )
        assertThat(store.calls.value).hasSize(HttpStopwatchConfig.DEFAULT_MAX_CALLS)
        assertThat(extra / NANOS_PER_MICRO).isLessThan(MAX_EXTRA_MICROS_ON_CALL_THREAD)
        assertThat(onLane.median() / NANOS_PER_MICRO).isLessThan(MAX_MICROS_ON_LANE)
    }

    @Test
    fun `a full buffer of real calls holds little memory and a small file`() {
        val server = MockWebServer().apply { start() }
        val plain = OkHttpClient.Builder().readTimeout(5, TimeUnit.SECONDS).build()
        try {
            // The server, the client and its connection exist with or without the profiler, so they
            // are made and used before the first measurement.
            traffic(plain, server, calls = APIS)
            val retained = ArrayList<Long>()
            var fileBytes = 0L
            var kept = Triple(0, 0, 0)
            repeat(MEMORY_ROUNDS + 1) { round ->
                val before = usedHeap()
                val lane = DirectLane()
                val config = HttpStopwatchConfig.Builder().build()
                val file = File(folder.root, "calls-$round.json")
                val store = TimingStore(lane = lane, file = { file }, config = { config })
                val recorder = Recorder(config = { config }, store = store, lane = lane, networkName = { "Wi-Fi" }, log = { _, _ -> })
                val client = recorder.attach(plain)
                traffic(client, server, calls = APIS * CALLS_PER_API)
                lane.runDelayed()
                val after = usedHeap()
                // The first round also loads the profiler's classes; it is left out.
                if (round > 0) retained += after - before
                fileBytes = file.length()
                kept = Triple(store.calls.value.size, store.calls.value.distinctBy { it.api }.size, recorder.calledApis().size)
                // Read after the measurement, so everything above is still referenced during it.
                assertThat(client.eventListenerFactory).isInstanceOf(ProfilerEventListenerFactory::class.java)
            }
            println(
                String.format(
                    Locale.US,
                    "HTTP Stopwatch memory (JVM, heap used after forced GC, %d rounds): about %.0f KB retained on average " +
                        "(rounds: %s KB) with %d calls of %d APIs kept and the last request of %d APIs in memory; saved file %.1f KB",
                    MEMORY_ROUNDS,
                    retained.average() / BYTES_PER_KB,
                    retained.joinToString { String.format(Locale.US, "%.0f", it / BYTES_PER_KB) },
                    kept.first,
                    kept.second,
                    kept.third,
                    fileBytes / BYTES_PER_KB,
                ),
            )
            assertThat(kept.first).isEqualTo(HttpStopwatchConfig.DEFAULT_MAX_CALLS)
            assertThat(kept.third).isEqualTo(KEPT_REQUESTS)
            assertThat(retained.average() / BYTES_PER_KB).isLessThan(MAX_RETAINED_KB)
            assertThat(fileBytes / BYTES_PER_KB).isLessThan(MAX_FILE_KB)
        } finally {
            plain.connectionPool.evictAll()
            server.shutdown()
        }
    }

    /** Every call the way an app makes it: a long token, a cookie, the usual headers, a body on every third. */
    private fun traffic(
        client: OkHttpClient,
        server: MockWebServer,
        calls: Int,
    ) {
        repeat(calls) { index ->
            server.enqueue(
                MockResponse()
                    .setBody(ANSWER)
                    .setHeader("Content-Type", "application/json; charset=utf-8")
                    .setHeader("Server", "cloudflare")
                    .setHeader("CF-Cache-Status", "DYNAMIC")
                    .setHeader("Server-Timing", "cfOrigin;dur=41.5, cfEdge;dur=3"),
            )
            val api = index % APIS
            val url = server.url("/api/v2/accounts/4f0c2a9e-11d3-4c1b-9f6e-2b7a5d1c8e03/section-$api/items?page=2&locale=en-IN&client=android")
            val request = request(api).newBuilder().url(url).build()
            client.newCall(request).execute().use { it.body?.string() }
            // The test server keeps every request it got; taking it out leaves nothing of it in the heap.
            server.takeRequest(1, TimeUnit.SECONDS)
        }
    }

    private fun request(api: Int): Request {
        val builder =
            Request.Builder()
                .url("https://api.example.com/api/v2/accounts/4f0c2a9e-11d3-4c1b-9f6e-2b7a5d1c8e03/section-$api/items?page=2&locale=en-IN")
                .header("Authorization", "Bearer " + "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9".repeat(TOKEN_REPEATS))
                .header("Cookie", "sid=" + "c0ffee".repeat(COOKIE_REPEATS) + "; theme=light; region=in")
                .header("User-Agent", "DemoApp/4.12.0 (Android 15; Pixel 8; build 4120031)")
                .header("Accept", "application/json")
                .header("Accept-Language", "en-IN,en;q=0.9")
                .header("X-Device-Id", "3f2b8c1e-7a44-4d0f-9b1a-6e5d4c3b2a19")
                .header("X-App-Version", "4.12.0")
                .header("X-Request-Id", "req-$api-0001")
        return if (api % BODY_EVERY == 0) builder.post(REQUEST_BODY.toRequestBody()).build() else builder.build()
    }

    /** The events of one call over a connection that is already open, as OkHttp sends them. */
    private fun drive(
        factory: EventListener.Factory,
        calls: List<FakeCall>,
        count: Int,
    ) {
        repeat(count) { index ->
            val call = calls[index % calls.size]
            val listener = factory.create(call)
            listener.callStart(call)
            listener.connectionAcquired(call, CONNECTION)
            listener.requestHeadersStart(call)
            listener.requestHeadersEnd(call, call.request())
            listener.responseHeadersStart(call)
            listener.responseHeadersEnd(call, RESPONSE)
            listener.responseBodyStart(call)
            listener.responseBodyEnd(call, ANSWER.length.toLong())
            listener.connectionReleased(call, CONNECTION)
            listener.callEnd(call)
        }
    }

    private fun nanosPerCall(block: () -> Unit): Double {
        val start = System.nanoTime()
        block()
        return (System.nanoTime() - start) / SIMULATED_CALLS.toDouble()
    }

    private fun List<Double>.median(): Double = sorted()[size / 2]

    /** Collects until nothing more is freed, then reads the heap before any thread allocates again. */
    private fun usedHeap(): Long {
        val runtime = Runtime.getRuntime()
        repeat(GC_PASSES) {
            System.gc()
            Thread.sleep(GC_PAUSE_MILLIS)
        }
        System.gc()
        return runtime.totalMemory() - runtime.freeMemory()
    }

    /** Keeps posted work until the test runs it, as the real lane does on its own thread. Delayed work, the file write, is not part of a call. */
    private class QueueLane : Lane {
        private val waiting = ArrayDeque<() -> Unit>()

        override fun post(task: () -> Unit): Boolean {
            waiting.addLast(task)
            return true
        }

        override fun postDelayed(
            delayMillis: Long,
            task: () -> Unit,
        ): () -> Unit = {}

        fun drain() {
            while (waiting.isNotEmpty()) waiting.removeFirst().invoke()
        }
    }

    private class FakeCall(private val request: Request) : Call {
        override fun request(): Request = request

        override fun execute(): Response = error("not used")

        override fun enqueue(responseCallback: Callback) = Unit

        override fun cancel() = Unit

        override fun isExecuted(): Boolean = true

        override fun isCanceled(): Boolean = false

        override fun timeout(): Timeout = Timeout.NONE

        override fun clone(): Call = this
    }

    private class FakeConnection(private val route: Route) : Connection {
        override fun route(): Route = route

        override fun socket(): Socket = error("not used")

        override fun handshake(): Handshake? = null

        override fun protocol(): Protocol = Protocol.HTTP_2
    }

    private companion object {
        const val APIS = 25
        const val CALLS_PER_API = 3
        const val KEPT_REQUESTS = 20
        const val SIMULATED_CALLS = 5_000
        const val WARM_UP_ROUNDS = 6
        const val ROUNDS = 7
        const val MEMORY_ROUNDS = 5
        const val GC_PASSES = 3
        const val GC_PAUSE_MILLIS = 40L
        const val TOKEN_REPEATS = 24
        const val COOKIE_REPEATS = 30
        const val BODY_EVERY = 3
        const val NANOS_PER_MICRO = 1_000.0
        const val BYTES_PER_KB = 1_024.0

        // Far above what is measured: these catch a change of magnitude, not a regression of a few percent.
        const val MAX_EXTRA_MICROS_ON_CALL_THREAD = 100.0
        const val MAX_MICROS_ON_LANE = 2_000.0
        const val MAX_RETAINED_KB = 2_048.0
        const val MAX_FILE_KB = 200.0

        const val REQUEST_BODY = """{"items":[{"id":"sku-1042","quantity":2},{"id":"sku-2210","quantity":1}],"coupon":"WELCOME10","note":"leave at the door"}"""
        val ANSWER = """{"status":"ok","items":[""" + (1..20).joinToString(",") { """{"id":$it,"title":"Item $it","price":199}""" } + "]}"

        val CONNECTION: Connection =
            FakeConnection(
                Route(
                    Address(
                        "api.example.com",
                        443,
                        Dns.SYSTEM,
                        SocketFactory.getDefault(),
                        null,
                        null,
                        null,
                        Authenticator.NONE,
                        null,
                        listOf(Protocol.HTTP_1_1),
                        listOf(ConnectionSpec.CLEARTEXT),
                        ProxySelector.getDefault(),
                    ),
                    Proxy.NO_PROXY,
                    InetSocketAddress(InetAddress.getByAddress(byteArrayOf(10, 0, 0, 1)), 443),
                ),
            )

        val RESPONSE: Response =
            Response.Builder()
                .request(Request.Builder().url("https://api.example.com/").build())
                .protocol(Protocol.HTTP_2)
                .code(200)
                .message("OK")
                .header("Content-Type", "application/json; charset=utf-8")
                .header("Content-Encoding", "gzip")
                .header("Server", "cloudflare")
                .header("CF-Cache-Status", "DYNAMIC")
                .header("Server-Timing", "cfOrigin;dur=41.5, cfEdge;dur=3")
                .build()
    }
}
