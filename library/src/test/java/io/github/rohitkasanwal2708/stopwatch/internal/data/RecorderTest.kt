package io.github.rohitkasanwal2708.stopwatch.internal.data

import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.CallOutcome
import io.github.rohitkasanwal2708.stopwatch.internal.model.FailedStep
import io.github.rohitkasanwal2708.stopwatch.internal.model.ServerSays
import io.github.rohitkasanwal2708.stopwatch.internal.report.outcomeNote
import io.github.rohitkasanwal2708.stopwatch.internal.report.responsePath
import io.github.rohitkasanwal2708.stopwatch.internal.report.sizeText
import io.github.rohitkasanwal2708.stopwatch.internal.report.toLines
import io.github.rohitkasanwal2708.stopwatch.testutils.DirectLane
import io.github.rohitkasanwal2708.stopwatch.testutils.apiCall
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.Cache
import okhttp3.Call
import okhttp3.Dns
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import okio.GzipSink
import okio.buffer
import org.json.JSONObject
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/** The recorder, the listener and the repository together against a real local server. */
class RecorderTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val server = MockWebServer()

    private var config = HttpStopwatchConfig.Builder().build()
    private val lane = DirectLane()
    private val file by lazy { File(folder.root, "calls.json") }
    private val store = TimingStore(lane = lane, file = { file }, config = { config })
    private val logs = mutableListOf<String>()
    private var network: String? = null
    private val recorder =
        Recorder(config = { config }, store = store, lane = lane, networkName = { network }, log = { tag, line -> logs += "$tag: $line" })
    private val repository = RecorderRepository(recorder, store, io = Dispatchers.Unconfined) { config }
    private var freshLookups = 0
    private val dns =
        FreshDns(
            uncached =
            object : Dns {
                override fun lookup(hostname: String) = Dns.SYSTEM.lookup(hostname).also { freshLookups++ }
            },
        )
    private val client = recorder.attach(OkHttpClient(), dns)

    @After
    fun tearDown() {
        client.connectionPool.evictAll()
    }

    @Test
    fun `the first call opens a connection and the next one reuses it`() {
        get("v1/wallet?page=secret")
        get("v1/wallet")
        val (second, first) = calls()
        assertThat(first.api).isEqualTo("GET /api/v1/wallet")
        assertThat(first.httpStatus).isEqualTo(200)
        assertThat(first.url).doesNotContain("secret")
        assertThat(first.steps.dns).isNotNull()
        assertThat(first.steps.isNewConnection).isTrue()
        assertThat(second.steps.isNewConnection).isFalse()
        assertThat(second.steps.dns).isNull()
        assertThat(second.steps.isAnsweredByServer).isTrue()
        assertThat(second.isCounted).isTrue()
        assertThat(second.hadTokenRefresh).isFalse()
    }

    @Test
    fun `closing makes the next call look the name up again without the saved answer`() {
        get("v1/wallet")
        assertThat(repository.canCloseConnections).isTrue()
        assertThat(runBlocking { repository.closeConnections() }).isTrue()
        get("v1/wallet")
        get("v1/wallet")
        assertThat(calls().map { it.steps.isNewConnection }).containsExactly(false, true, true).inOrder()
        assertThat(freshLookups).isEqualTo(1)
    }

    @Test
    fun `closing waits for a running call`() {
        server.enqueue(MockResponse().setBody("{}").setHeadersDelay(300, TimeUnit.MILLISECONDS))
        val call = client.newCall(request("v1/home"))
        val running = Thread { call.execute().use { it.body?.string() } }.apply { start() }
        while (client.dispatcher.runningCallsCount() == 0) Thread.sleep(5)
        assertThat(runBlocking { repository.closeConnections() }).isTrue()
        running.join()
        assertThat(calls().single().httpStatus).isEqualTo(200)
        assertThat(client.connectionPool.connectionCount()).isEqualTo(0)
    }

    @Test
    fun `only the listener, without attach, times calls but cannot reach the connections`() {
        val other = Recorder(config = { config }, store = store, lane = lane, networkName = { null }, log = { _, _ -> })
        val factory = ProfilerEventListenerFactory(delegate = null, isEnabled = { true }, recorder = { other })
        val plain = OkHttpClient.Builder().eventListenerFactory(factory).build()
        server.enqueue(MockResponse().setBody("{}"))
        plain.newCall(request("v1/wallet")).execute().use { it.body?.string() }
        assertThat(calls().single().api).isEqualTo("GET /api/v1/wallet")
        assertThat(other.hasClients()).isFalse()
    }

    @Test
    fun `a repeat sends the same request again`() {
        server.enqueue(MockResponse().setBody("{}"))
        client.newCall(request("v1/order").newBuilder().header("X-Trace", "k1").build()).execute().close()
        server.enqueue(MockResponse().setBody("{}"))
        assertThat(repository.canRepeat("GET /api/v1/order")).isTrue()
        runBlocking { repository.repeat("GET /api/v1/order") }
        val sent = List(2) { server.takeRequest() }
        assertThat(sent.map { it.method }).containsExactly("GET", "GET")
        assertThat(sent.map { it.getHeader("X-Trace") }).containsExactly("k1", "k1")
        assertThat(calls().map { it.api }).containsExactly("GET /api/v1/order", "GET /api/v1/order")
    }

    @Test
    fun `a request that is not a read is sent again only when the app says it is safe`() {
        post("v1/order", """{"id":7}""")
        assertThat(repository.canRepeat("POST /api/v1/order")).isFalse()
        runBlocking { repository.repeat("POST /api/v1/order") }
        assertThat(server.requestCount).isEqualTo(1)

        config = HttpStopwatchConfig.Builder().safeToRepeat { it.url.encodedPath.endsWith("/home") }.build()
        post("v1/home", """{"day":1}""")
        server.enqueue(MockResponse().setBody("{}"))
        assertThat(repository.canRepeat("POST /api/v1/home")).isTrue()
        runBlocking { repository.repeat("POST /api/v1/home") }
        val sent = List(3) { server.takeRequest() }.drop(1)
        assertThat(sent.map { it.method }).containsExactly("POST", "POST")
        assertThat(sent.map { it.body.readUtf8() }).containsExactly("""{"day":1}""", """{"day":1}""")
    }

    @Test
    fun `the curl command hides the login headers when the app asks, and nothing of the request is saved`() {
        config = HttpStopwatchConfig.Builder().showSensitiveHeaders(false).build()
        val signedIn = signedInClient()
        server.enqueue(MockResponse().setBody("{}"))
        signedIn.newCall(request("v1/order?page=2").newBuilder().post("""{"name":"it's"}""".toRequestBody()).build()).execute().close()
        val curl = repository.curlOf(calls().single()).orEmpty()
        assertThat(curl).startsWith("curl -X POST '${server.url("/api/v1/order?page=2")}' \\\n")
        assertThat(curl).contains("-H 'Authorization: <hidden>'")
        assertThat(curl).contains("-H 'Cookie: <hidden>'")
        assertThat(curl).contains("-H 'X-App: demo'")
        assertThat(curl).doesNotContain("jwt-1")
        assertThat(curl).doesNotContain("session-1")
        assertThat(curl).contains("""--data-raw '{"name":"it'\''s"}'""")
        assertThat(curl).endsWith("--compressed")
        listOf("Host:", "Content-Length:", "Accept-Encoding:").forEach { assertThat(curl).doesNotContain(it) }
        lane.runDelayed()
        val saved = file.readText()
        listOf("jwt-1", "session-1", "page=2", "it's", "X-App").forEach { assertThat(saved).doesNotContain(it) }
    }

    @Test
    fun `the curl command holds the login headers by default, and an app can name more headers to hide`() {
        val signedIn = signedInClient()
        server.enqueue(MockResponse().setBody("{}"))
        signedIn.newCall(request("v1/wallet")).execute().close()
        assertThat(repository.curlOf(calls().first())).contains("-H 'Authorization: Bearer jwt-1'")
        assertThat(repository.showsSensitiveHeaders).isTrue()
        lane.runDelayed()
        assertThat(file.readText()).doesNotContain("jwt-1")

        config = HttpStopwatchConfig.Builder().showSensitiveHeaders(false).addSensitiveHeader("X-App").build()
        server.enqueue(MockResponse().setBody("{}"))
        signedIn.newCall(request("v1/wallet")).execute().close()
        val curl = repository.curlOf(calls().first())
        assertThat(curl).contains("-H 'X-App: <hidden>'")
        assertThat(curl).contains("-H 'Authorization: <hidden>'")
    }

    @Test
    fun `a har file hides the login headers even when the app shows them, and has no query or body`() {
        config = HttpStopwatchConfig.Builder().showSensitiveHeaders(true).build()
        val signedIn = signedInClient()
        repeat(2) {
            server.enqueue(MockResponse().setBody("{}"))
            signedIn.newCall(request("v1/order?page=secret").newBuilder().post("""{"pin":"1234"}""".toRequestBody()).build()).execute().close()
        }
        val har = repository.harOf(calls())
        listOf("jwt-1", "session-1", "page=secret", "1234").forEach { assertThat(har).doesNotContain(it) }
        val entries = JSONObject(har).getJSONObject("log").getJSONArray("entries")
        val (older, newest) = (0 until entries.length()).map { entries.getJSONObject(it).getJSONObject("request") }
        assertThat(newest.getString("method")).isEqualTo("POST")
        assertThat(newest.getString("url")).isEqualTo(server.url("/api/v1/order").toString())
        val headers = newest.getJSONArray("headers")
        val byName = (0 until headers.length()).associate { headers.getJSONObject(it).getString("name") to headers.getJSONObject(it).getString("value") }
        assertThat(byName["Authorization"]).isEqualTo("<hidden>")
        assertThat(byName["Cookie"]).isEqualTo("<hidden>")
        assertThat(byName["X-App"]).isEqualTo("demo")
        // Only the newest request of an API is in memory: the older call keeps the method, not the headers.
        assertThat(older.getString("method")).isEqualTo("POST")
        assertThat(older.getJSONArray("headers").length()).isEqualTo(0)
        repository.clear()
        assertThat(JSONObject(repository.harOf(emptyList())).getJSONObject("log").getJSONArray("entries").length()).isEqualTo(0)
    }

    @Test
    fun `a large body is left out of the curl command`() {
        post("v1/upload", "x".repeat(SentRequest.MAX_BODY_BYTES.toInt() + 1))
        val curl = repository.curlOf(calls().single())
        assertThat(curl).doesNotContain("--data-raw")
        assertThat(curl).doesNotContain("xxxx")
    }

    @Test
    fun `a call from before the app started uses the last request to its api, and clearing forgets it`() {
        val saved = apiCall(id = 1, api = "GET /api/v1/wallet")
        assertThat(repository.curlOf(saved)).isNull()
        get("v1/wallet")
        assertThat(repository.curlOf(saved)).contains("/v1/wallet'")
        assertThat(repository.curlOf(apiCall(id = 2, api = "GET /api/v1/rewards"))).isNull()
        repository.clear()
        assertThat(repository.curlOf(saved)).isNull()
        assertThat(repository.canRepeat("GET /api/v1/wallet")).isFalse()
    }

    @Test
    fun `the network and the size of the answer are recorded`() {
        network = "Wi-Fi + VPN"
        get("v1/wallet")
        assertThat(calls().single().network).isEqualTo("Wi-Fi + VPN")
        assertThat(calls().single().responseBytes).isEqualTo(2)
    }

    @Test
    fun `every call writes one logcat line, and none without a tag`() {
        get("v1/wallet")
        assertThat(logs.single()).startsWith("HttpStopwatch: GET /api/v1/wallet  200  ")
        assertThat(logs.single()).doesNotContain("\n")
        config = HttpStopwatchConfig.Builder().logTag(null).build()
        get("v1/wallet")
        assertThat(logs).hasSize(1)
    }

    @Test
    fun `a repeat that fails is recorded and does not throw`() {
        get("v1/wallet")
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        runBlocking {
            repository.closeConnections()
            repository.repeat("GET /api/v1/wallet")
        }
        val failed = calls().first()
        assertThat(failed.httpStatus).isNull()
        assertThat(failed.error).isNotEmpty()
        assertThat(failed.isCounted).isFalse()
    }

    @Test
    fun `a plain call was sent once and nothing else is noted`() {
        get("v1/wallet")
        assertThat(calls().single().outcome).isEqualTo(CallOutcome())
        assertThat(calls().single().outcomeNote()).isNull()
    }

    @Test
    fun `a redirect that is followed counts as a second request`() {
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/api/v1/moved"))
        get("v1/wallet")
        val outcome = calls().single().outcome
        assertThat(outcome?.requestsSent).isEqualTo(2)
        assertThat(outcome?.redirects).isEqualTo(1)
        assertThat(outcome?.retries).isEqualTo(0)
        assertThat(calls().single().httpStatus).isEqualTo(200)
        assertThat(calls().single().outcomeNote()).isEqualTo("Request sent 2 times (1 redirect)")
    }

    @Test
    fun `a redirect that is not followed is not counted`() {
        val noRedirects = client.newBuilder().followRedirects(false).build()
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/api/v1/moved"))
        noRedirects.newCall(request("v1/wallet")).execute().use { it.body?.string() }
        assertThat(calls().single().outcome).isEqualTo(CallOutcome())
    }

    @Test
    fun `a request the app sends again inside one call is a retry`() {
        val retrying =
            client.newBuilder().addInterceptor { chain ->
                val first = chain.proceed(chain.request())
                if (first.code == 503) first.close().let { chain.proceed(chain.request()) } else first
            }.build()
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setBody("{}"))
        retrying.newCall(request("v1/wallet")).execute().use { it.body?.string() }
        val outcome = calls().single().outcome
        assertThat(outcome?.requestsSent).isEqualTo(2)
        assertThat(outcome?.retries).isEqualTo(1)
        assertThat(calls().single().outcomeNote()).isEqualTo("Request sent 2 times (1 retry)")
    }

    @Test
    fun `a call the server never answers failed while waiting for the server`() {
        val impatient = client.newBuilder().readTimeout(150, TimeUnit.MILLISECONDS).build()
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        runCatching { impatient.newCall(request("v1/wallet")).execute() }
        val failed = calls().single()
        assertThat(failed.error).isEqualTo("SocketTimeoutException")
        assertThat(failed.outcome?.failedIn).isEqualTo(FailedStep.WAIT)
        assertThat(failed.outcome?.errorMessage).isNotEmpty()
        assertThat(failed.outcomeNote()).startsWith("Failed while waiting for the server: ")
        assertThat(failed.toLines().map { it.label }).containsAtLeast("Failed", "Failed while", "Error message").inOrder()
    }

    @Test
    fun `a call that cannot connect failed while connecting, and the address is counted`() {
        val port = server.port
        server.shutdown()
        val failing = Request.Builder().url("http://127.0.0.1:$port/api/v1/wallet").build()
        runCatching { client.newBuilder().retryOnConnectionFailure(false).build().newCall(failing).execute() }
        val outcome = calls().single().outcome
        assertThat(outcome?.failedIn).isEqualTo(FailedStep.CONNECT)
        assertThat(outcome?.failedConnects).isEqualTo(1)
        assertThat(outcome?.requestsSent).isEqualTo(0)
    }

    @Test
    fun `an answer from the disk cache says so and sends no request`() {
        val caching = client.newBuilder().cache(Cache(folder.newFolder("http"), 1_000_000)).build()
        server.enqueue(MockResponse().setBody("{}").setHeader("Cache-Control", "max-age=60"))
        repeat(2) { caching.newCall(request("v1/config")).execute().use { it.body?.string() } }
        val (cached, first) = calls()
        assertThat(first.outcome?.fromCache).isFalse()
        assertThat(cached.outcome?.fromCache).isTrue()
        assertThat(cached.outcome?.requestsSent).isEqualTo(0)
        assertThat(cached.outcomeNote()).isEqualTo("Served from the phone's disk cache, no request was sent")
        assertThat(server.requestCount).isEqualTo(1)
    }

    @Test
    fun `an answer the server says has not changed is read from the disk cache`() {
        val caching = client.newBuilder().cache(Cache(folder.newFolder("http"), 1_000_000)).build()
        server.enqueue(MockResponse().setBody("{}").setHeader("ETag", "v1").setHeader("Cache-Control", "no-cache"))
        server.enqueue(MockResponse().setResponseCode(304))
        repeat(2) { caching.newCall(request("v1/config")).execute().use { it.body?.string() } }
        val revalidated = calls().first()
        assertThat(revalidated.outcome?.revalidated).isTrue()
        assertThat(revalidated.outcome?.fromCache).isFalse()
        assertThat(revalidated.connection).doesNotContain("disk cache")
        assertThat(revalidated.outcome?.requestsSent).isEqualTo(1)
        assertThat(revalidated.outcomeNote()).contains("has not changed (304)")
    }

    @Test
    fun `what the server says about its answer is kept, and the size is the compressed one`() {
        val json = "{\"coins\":[" + (1..200).joinToString(",") { "{\"id\":$it,\"name\":\"daily reward\"}" } + "]}"
        val packed = Buffer().also { buffer -> GzipSink(buffer).buffer().use { it.writeUtf8(json) } }
        val packedSize = packed.size
        server.enqueue(
            MockResponse()
                .setBody(packed)
                .setHeader("Content-Encoding", "gzip")
                .setHeader("Server", "cloudflare")
                .setHeader("CF-Cache-Status", "DYNAMIC")
                .setHeader("Server-Timing", "cfOrigin;dur=41.5, cfEdge;dur=3"),
        )
        val body = client.newCall(request("v1/wallet")).execute().use { it.body?.string() }
        assertThat(body).isEqualTo(json)
        val call = calls().single()
        assertThat(call.responseBytes).isEqualTo(packedSize)
        assertThat(packedSize).isLessThan(json.length.toLong() / 4)
        assertThat(call.serverSays?.contentEncoding).isEqualTo("gzip")
        assertThat(call.sizeText()).endsWith(", gzip")
        assertThat(call.serverSays?.timing?.map { it.name to it.millis }).containsExactly("cfOrigin" to 41.5, "cfEdge" to 3.0).inOrder()
        assertThat(call.responsePath()).isEqualTo("cloudflare  ·  cache DYNAMIC")
        assertThat(logs.single()).contains(" B, gzip")
    }

    @Test
    fun `an answer with none of those headers is not compressed and has no path`() {
        get("v1/wallet")
        assertThat(calls().single().serverSays).isEqualTo(ServerSays())
        assertThat(calls().single().sizeText()).isEqualTo("2 B, not compressed")
    }

    @Test
    fun `an api that was never called is skipped`() {
        runBlocking { repository.repeat("GET /api/v1/rewards") }
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test
    fun `the list puts the last call first and leaves out what is not safe to repeat`() {
        get("v1/wallet")
        post("v1/convert", "{}")
        get("v1/rewards")
        val apis = repository.repeatableApis()
        assertThat(apis.map { it.api }).containsExactly("GET /api/v1/rewards", "GET /api/v1/wallet").inOrder()
        assertThat(apis.filter { it.isLast }.map { it.api }).containsExactly("GET /api/v1/rewards")
    }

    @Test
    fun `a call during the app's token refresh is not counted`() {
        config = HttpStopwatchConfig.Builder().tokenRefresh { it.url.encodedPath.endsWith("/auth/refresh") }.build()
        val authClient = recorder.attach(OkHttpClient())
        server.enqueue(MockResponse().setBody("{}"))
        server.enqueue(MockResponse().setBody("{}"))
        val refreshing =
            recorder.attach(
                OkHttpClient.Builder().addInterceptor { chain ->
                    authClient.newCall(request("auth/refresh")).execute().close()
                    chain.proceed(chain.request())
                }.build(),
            )
        refreshing.newCall(request("v1/wallet")).execute().use { it.body?.string() }
        assertThat(calls().map { it.hadTokenRefresh }).containsExactly(true, true)
        assertThat(calls().none { it.isCounted }).isTrue()
    }

    @Test
    fun `ids in the path are left out of the name`() {
        val names =
            listOf(
                "v1/orders/42",
                "v1/users/3f2b8c1e-9d4a-4b6f-8a21-0c5d7e9f1a2b/orders",
                "v1/files/5f8d0a7c9b3e4d1f2a6b7c8d",
                "v1/wallet/transactions?cursor=9",
                "v1/streaks",
                "",
            ).map { defaultApiNameOf(Request.Builder().url("https://host/$it").build()) }
        assertThat(names)
            .containsExactly(
                "GET /v1/orders/{id}",
                "GET /v1/users/{id}/orders",
                "GET /v1/files/{id}",
                "GET /v1/wallet/transactions",
                "GET /v1/streaks",
                "GET /",
            ).inOrder()
    }

    @Test
    fun `an app can name its apis, and a naming that fails falls back to the default`() {
        config = HttpStopwatchConfig.Builder().apiName { "${it.method} ${it.url.encodedPath.removePrefix("/api/")}" }.build()
        get("v1/wallet")
        assertThat(calls().first().api).isEqualTo("GET v1/wallet")
        config = HttpStopwatchConfig.Builder().apiName { error("boom") }.safeToRepeat { error("boom") }.build()
        get("v1/wallet")
        assertThat(calls().first().api).isEqualTo("GET /api/v1/wallet")
        assertThat(calls().first().httpStatus).isEqualTo(200)
    }

    @Test
    fun `the app's own listener still gets every event`() {
        val events = mutableListOf<String>()
        val own =
            EventListener.Factory {
                object : EventListener() {
                    override fun callStart(call: Call) {
                        events += "callStart"
                    }

                    override fun connectStart(
                        call: Call,
                        inetSocketAddress: java.net.InetSocketAddress,
                        proxy: java.net.Proxy,
                    ) {
                        events += "connectStart"
                    }

                    override fun responseHeadersEnd(
                        call: Call,
                        response: okhttp3.Response,
                    ) {
                        events += "responseHeadersEnd"
                    }

                    override fun callEnd(call: Call) {
                        events += "callEnd"
                    }
                }
            }
        val withOwn = recorder.attach(OkHttpClient.Builder().eventListenerFactory(own).build())
        server.enqueue(MockResponse().setBody("{}"))
        withOwn.newCall(request("v1/wallet")).execute().use { it.body?.string() }
        assertThat(events).containsExactly("callStart", "connectStart", "responseHeadersEnd", "callEnd").inOrder()
        assertThat(calls().single().httpStatus).isEqualTo(200)
        withOwn.connectionPool.evictAll()
    }

    @Test
    fun `turned off, the listener is the app's own and no recorder is made`() {
        val theirs = object : EventListener() {}
        val factory =
            ProfilerEventListenerFactory(delegate = { theirs }, isEnabled = { false }, recorder = { error("must not be created") })
        val call = OkHttpClient().newCall(request("v1/wallet"))
        assertThat(factory.create(call)).isSameInstanceAs(theirs)
        val none = ProfilerEventListenerFactory(delegate = null, isEnabled = { false }, recorder = { error("must not be created") })
        assertThat(none.create(call)).isSameInstanceAs(EventListener.NONE)
    }

    @Test
    fun `attaching a client twice does not time its calls twice`() {
        assertThat(recorder.attach(client)).isSameInstanceAs(client)
        get("v1/wallet")
        assertThat(calls()).hasSize(1)
    }

    @Test
    fun `an app's own DNS is left alone`() {
        val own =
            object : Dns {
                override fun lookup(hostname: String): List<InetAddress> = Dns.SYSTEM.lookup(hostname)
            }
        assertThat(recorder.attach(OkHttpClient.Builder().dns(own).build()).dns).isSameInstanceAs(own)
        assertThat(client.dns).isSameInstanceAs(dns)
    }

    @Test
    fun `only the newest request of twenty apis is kept`() {
        repeat(25) { get("v1/api$it") }
        get("v1/api24")
        val kept = recorder.calledApis()
        assertThat(kept).hasSize(20)
        assertThat(kept.first()).isEqualTo("GET /api/v1/api24")
        assertThat(kept).doesNotContain("GET /api/v1/api0")
        assertThat(repository.curlOf(apiCall(api = "GET /api/v1/api0"))).isNull()
        assertThat(repository.curlOf(apiCall(api = "GET /api/v1/api24"))).isNotNull()
    }

    private fun signedInClient(): OkHttpClient =
        recorder.attach(
            OkHttpClient.Builder()
                .addInterceptor {
                    it.proceed(
                        it.request().newBuilder()
                            .header("Authorization", "Bearer jwt-1")
                            .header("Cookie", "sid=session-1")
                            .header("X-App", "demo")
                            .build(),
                    )
                }.build(),
        )

    private fun get(path: String) {
        server.enqueue(MockResponse().setBody("{}"))
        client.newCall(request(path)).execute().use { it.body?.string() }
    }

    private fun post(
        path: String,
        body: String,
    ) {
        server.enqueue(MockResponse().setBody("{}"))
        client.newCall(request(path).newBuilder().post(body.toRequestBody()).build()).execute().close()
    }

    private fun request(path: String): Request = Request.Builder().url(server.url("/api/$path")).build()

    private fun calls(): List<ApiCallTiming> = store.calls.value
}
