package io.github.rohitkasanwal2708.stopwatch.internal.data

import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.internal.model.CallOutcome
import io.github.rohitkasanwal2708.stopwatch.internal.model.FailedStep
import io.github.rohitkasanwal2708.stopwatch.internal.model.ServerSays
import io.github.rohitkasanwal2708.stopwatch.internal.model.ServerTimingPart
import io.github.rohitkasanwal2708.stopwatch.testutils.DirectLane
import io.github.rohitkasanwal2708.stopwatch.testutils.apiCall
import io.github.rohitkasanwal2708.stopwatch.testutils.apiSteps
import com.google.common.truth.Truth.assertThat
import org.json.JSONArray
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class TimingStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var config = HttpStopwatchConfig.Builder().build()
    private val lane = DirectLane()
    private val file by lazy { File(folder.root, "calls.json") }

    @Test
    fun `calls come back unchanged after a restart`() {
        val calls =
            listOf(
                apiCall(id = 2, steps = apiSteps(dns = 20.0, connect = 60.0, tls = 80.0)).copy(network = "Wi-Fi", responseBytes = 646),
                apiCall(id = 1, api = "POST /v1/home", httpStatus = null, error = "SocketTimeoutException", hadTokenRefresh = true),
            )
        newStore().apply { calls.forEach(::add) }
        lane.runDelayed()
        val restarted = newStore()
        restarted.load()
        assertThat(restarted.calls.value).containsExactlyElementsIn(calls).inOrder()
    }

    @Test
    fun `the newest start is first and only the last 50 stay`() {
        val store = newStore()
        // Finished out of order: a slow call ends after one that started later.
        (1L..51L).shuffled().forEach { store.add(apiCall(id = it, api = "GET /v1/api${it % 5}")) }
        assertThat(store.calls.value.map { it.id }).isEqualTo((51L downTo 2L).toList())
    }

    @Test
    fun `one api keeps only its newest 15 calls, so it cannot push the others out`() {
        val store = newStore()
        store.add(apiCall(id = 1, api = "POST /v1/home"))
        (2L..21L).forEach { store.add(apiCall(id = it)) }
        assertThat(store.calls.value.map { it.id }).isEqualTo((21L downTo 7L).toList() + 1L)
    }

    @Test
    fun `the limits come from the settings`() {
        config = HttpStopwatchConfig.Builder().maxCalls(3).maxCallsPerApi(2).build()
        val store = newStore()
        (1L..4L).forEach { store.add(apiCall(id = it)) }
        (5L..6L).forEach { store.add(apiCall(id = it, api = "POST /v1/home")) }
        assertThat(store.calls.value.map { it.id }).containsExactly(6L, 5L, 4L).inOrder()
    }

    @Test
    fun `a burst of calls is written once, after its last call`() {
        val store = newStore()
        (1L..3L).forEach { store.add(apiCall(id = it)) }
        // In memory at once, for the screen; not yet on disk.
        assertThat(store.calls.value).hasSize(3)
        assertThat(file.exists()).isFalse()
        assertThat(lane.waiting).isEqualTo(1)
        lane.runDelayed()
        assertThat(callsFromJson(file.readText()).map { it.id }).containsExactly(3L, 2L, 1L).inOrder()
        assertThat(lane.waiting).isEqualTo(0)
    }

    @Test
    fun `the file is not read until the screen opens or the first write is due`() {
        file.writeText(callsToJson(listOf(apiCall(id = 7))))
        val store = newStore()
        assertThat(store.calls.value).isEmpty()
        store.add(apiCall(id = 8))
        assertThat(store.calls.value.map { it.id }).containsExactly(8L)
        // The write first reads what an earlier run saved, so it is not lost.
        lane.runDelayed()
        assertThat(store.calls.value.map { it.id }).containsExactly(8L, 7L).inOrder()
        assertThat(callsFromJson(file.readText()).map { it.id }).containsExactly(8L, 7L).inOrder()

        val opened = newStore().apply { load() }
        assertThat(opened.calls.value.map { it.id }).containsExactly(8L, 7L).inOrder()
    }

    @Test
    fun `clear removes the file and the write that was waiting`() {
        newStore().apply {
            add(apiCall())
            lane.runDelayed()
            add(apiCall(id = 2))
            clear()
            assertThat(calls.value).isEmpty()
        }
        assertThat(lane.waiting).isEqualTo(0)
        assertThat(file.exists()).isFalse()
        assertThat(newStore().apply { load() }.calls.value).isEmpty()
    }

    @Test
    fun `calls saved without the optional values still load`() {
        file.writeText(
            """[{"id":7,"started_at":7,"api":"GET /v1/wallet","token_refresh":false,"connection":"h2","url":"https://host",
            "wait":400.0,"before_request":5.0,"after_answer":8.0,"total":420.0},{"id":"broken"}]""",
        )
        val call = newStore().apply { load() }.calls.value.single()
        assertThat(call.steps.total).isEqualTo(420.0)
        assertThat(call.steps.dns).isNull()
        assertThat(call.httpStatus).isNull()
        assertThat(call.network).isNull()
        assertThat(call.responseBytes).isNull()
        assertThat(call.outcome).isNull()
    }

    @Test
    fun `what the server said comes back unchanged, and saying nothing is kept apart from not known`() {
        val says =
            ServerSays(
                timing = listOf(ServerTimingPart("db", 53.2, "Database"), ServerTimingPart("cache", description = "HIT")),
                server = "cloudflare",
                via = "1.1 varnish",
                cacheStatus = "HIT",
                ageSeconds = 34,
                contentEncoding = "gzip",
            )
        val store = newStore()
        store.add(apiCall(id = 1))
        store.add(apiCall(id = 2).copy(serverSays = ServerSays()))
        store.add(apiCall(id = 3).copy(serverSays = says))
        lane.runDelayed()
        assertThat(newStore().apply { load() }.calls.value.map { it.serverSays }).containsExactly(says, ServerSays(), null).inOrder()
    }

    @Test
    fun `how a call went comes back unchanged, and a plain one adds a single value to the file`() {
        val special =
            CallOutcome(
                fromCache = true,
                revalidated = true,
                requestsSent = 3,
                redirects = 1,
                failedConnects = 2,
                failedIn = FailedStep.TLS,
                errorMessage = "Connection reset",
            )
        val store = newStore()
        store.add(apiCall(id = 1).copy(outcome = CallOutcome()))
        store.add(apiCall(id = 2).copy(outcome = special))
        lane.runDelayed()
        assertThat(newStore().apply { load() }.calls.value.map { it.outcome }).containsExactly(special, CallOutcome()).inOrder()
        val saved = JSONArray(file.readText())
        val plain = (0 until saved.length()).map(saved::getJSONObject).single { it.getLong("id") == 1L }
        assertThat(plain.getInt("requests_sent")).isEqualTo(1)
        assertThat(listOf("from_cache", "revalidated", "redirects", "failed_connects", "failed_in", "error_message").filter(plain::has)).isEmpty()
    }

    @Test
    fun `a broken file starts an empty list that still saves`() {
        file.writeText("{not json")
        val store = newStore()
        store.load()
        store.add(apiCall(id = 7))
        lane.runDelayed()
        assertThat(newStore().apply { load() }.calls.value.map { it.id }).containsExactly(7L)
    }

    @Test
    fun `with nowhere to write the calls stay in memory`() {
        val store = TimingStore(lane = lane, file = { null }, config = { config })
        store.load()
        store.add(apiCall(id = 1))
        lane.runDelayed()
        assertThat(store.calls.value.map { it.id }).containsExactly(1L)
    }

    @Test
    fun `the background lane drops work when too much is waiting`() {
        val realLane = BackgroundLane(capacity = 1)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val done = CountDownLatch(2)
        val ran = mutableListOf<Int>()
        fun task(number: Int): () -> Unit =
            {
                if (number == 1) {
                    started.countDown()
                    release.await()
                }
                synchronized(ran) { ran += number }
                done.countDown()
            }
        assertThat(realLane.post(task(1))).isTrue()
        started.await()
        assertThat(realLane.post(task(2))).isTrue()
        assertThat(realLane.post(task(3))).isFalse()
        release.countDown()
        assertThat(done.await(5, TimeUnit.SECONDS)).isTrue()
        assertThat(ran).containsExactly(1, 2).inOrder()
    }

    private fun newStore() = TimingStore(lane = lane, file = { file }, config = { config })
}
