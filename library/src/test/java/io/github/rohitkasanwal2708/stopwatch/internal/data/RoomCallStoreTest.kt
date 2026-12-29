package io.github.rohitkasanwal2708.stopwatch.internal.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.internal.data.db.StopwatchDatabase
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyNote
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyText
import io.github.rohitkasanwal2708.stopwatch.internal.model.CallOutcome
import io.github.rohitkasanwal2708.stopwatch.internal.model.FailedStep
import io.github.rohitkasanwal2708.stopwatch.internal.model.RunningCall
import io.github.rohitkasanwal2708.stopwatch.internal.model.ServerInfo
import io.github.rohitkasanwal2708.stopwatch.internal.model.ServerTimingPart
import io.github.rohitkasanwal2708.stopwatch.testutils.apiCall
import io.github.rohitkasanwal2708.stopwatch.testutils.exchange
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

/** The real database, in a file, as on a phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class RoomCallStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var config = HttpStopwatchConfig.Builder().build()
    private var clock = 1_000_000L
    private val opened = mutableListOf<StopwatchDatabase>()
    private var store = newStore()

    @After
    fun tearDown() {
        opened.forEach { it.close() }
    }

    @Test
    fun `a call is listed as running when it starts and as ended once it ends, with its request and answer`() {
        store.started(RunningCall(id = 7, startedAtMillis = 7, api = "GET /v1/wallet", url = "https://host/v1/wallet"))
        assertThat(running().map { it.id }).containsExactly(7L)
        assertThat(calls()).isEmpty()

        store.ended(apiCall(id = 7), exchange(callId = 7))
        assertThat(running()).isEmpty()
        assertThat(calls()).containsExactly(apiCall(id = 7))
        assertThat(store.exchangeOf(7)).isEqualTo(exchange(callId = 7))
        assertThat(store.exchangeOf(8)).isNull()
    }

    @Test
    fun `everything is still there after the app restarts, and a call that never ended is shown as cut off`() {
        val failed =
            apiCall(id = 2, httpStatus = null, error = "timeout").copy(
                outcome = CallOutcome(failedIn = FailedStep.WAIT, redirects = 1, requestsSent = 3, failedConnects = 2, revalidated = true, errorMessage = "timeout"),
                serverInfo = ServerInfo(timing = listOf(ServerTimingPart("db", 53.2, "Database")), server = "nginx", via = "1.1 varnish", ageSeconds = 5, contentEncoding = "br"),
                responseBytes = 1_234,
                network = "Wi-Fi",
            )
        store.ended(apiCall(id = 1), exchange(callId = 1))
        store.ended(failed, null)
        store.started(RunningCall(id = 3, startedAtMillis = 3, api = "POST /v1/order", url = "https://host/v1/order"))

        store = restarted()
        val calls = calls()
        assertThat(calls.map { it.id }).containsExactly(3L, 2L, 1L).inOrder()
        assertThat(calls[1]).isEqualTo(failed)
        assertThat(calls[0].api).isEqualTo("POST /v1/order")
        assertThat(calls[0].error).isEqualTo("App closed before the call ended")
        assertThat(calls[0].httpStatus).isNull()
        assertThat(running()).isEmpty()
        assertThat(store.exchangeOf(1)).isEqualTo(exchange(callId = 1))
        assertThat(store.exchangeOf(2)).isNull()
    }

    @Test
    fun `only so many calls are kept, in all and per api, and a dropped call takes its request along`() {
        config = HttpStopwatchConfig.Builder().maxCalls(4).maxCallsPerApi(2).build()
        (1L..3L).forEach { store.ended(apiCall(id = it), exchange(callId = it)) }
        assertThat(calls().map { it.id }).containsExactly(3L, 2L).inOrder()
        assertThat(store.exchangeOf(1)).isNull()
        (4L..8L).forEach { store.ended(apiCall(id = it, api = "GET /v1/api$it"), exchange(callId = it)) }
        assertThat(calls().map { it.id }).containsExactly(8L, 7L, 6L, 5L).inOrder()
        assertThat(store.exchangeOf(3)).isNull()
        assertThat(store.exchangeOf(8)).isNotNull()
    }

    @Test
    fun `calls older than the keep time go`() {
        config = HttpStopwatchConfig.Builder().keepFor(1, TimeUnit.HOURS).build()
        val hour = TimeUnit.HOURS.toMillis(1)
        clock = 10 * hour
        store.ended(apiCall(id = 1).copy(startedAtMillis = 8 * hour), exchange(callId = 1))
        store = restarted()
        store.ended(apiCall(id = 2, api = "GET /v1/rewards").copy(startedAtMillis = 10 * hour - 5), null)
        assertThat(calls().map { it.id }).containsExactly(2L)
        assertThat(store.exchangeOf(1)).isNull()
    }

    @Test
    fun `over the storage limit the oldest bodies go, the timings and the headers stay`() {
        config = HttpStopwatchConfig.Builder().maxStorageBytes(25_000).build()
        val big = BodyText("x".repeat(10_000), BodyNote.COMPLETE, "text/plain", 10_000)
        (1L..4L).forEach { store.ended(apiCall(id = it, api = "GET /v1/api$it"), exchange(callId = it, responseBody = big)) }
        assertThat(calls()).hasSize(4)
        val bodies = (1L..4L).map { store.exchangeOf(it)!!.responseBody }
        assertThat(bodies.map { it.note }).containsExactly(BodyNote.REMOVED, BodyNote.REMOVED, BodyNote.COMPLETE, BodyNote.COMPLETE).inOrder()
        assertThat(bodies.first().text).isNull()
        assertThat(store.exchangeOf(1)!!.requestHeaders).isNotEmpty()
    }

    @Test
    fun `a body that is read after the call was stored is added to it`() {
        store.ended(apiCall(id = 5), exchange(callId = 5, responseBody = BodyText(null, BodyNote.NOT_READ, "application/json", null)))
        store.responseBody(5, BodyText("{\"late\":1}", BodyNote.COMPLETE, "application/json", 10))
        assertThat(store.exchangeOf(5)!!.responseBody).isEqualTo(BodyText("{\"late\":1}", BodyNote.COMPLETE, "application/json", 10))
        // For a call that is gone by then, nothing happens.
        store.responseBody(99, BodyText("{}", BodyNote.COMPLETE, null, 2))
        assertThat(store.exchangeOf(99)).isNull()
    }

    @Test
    fun `clear empties the list and the kept requests`() {
        store.started(RunningCall(id = 1, startedAtMillis = 1, api = "GET /v1/wallet", url = "https://host/v1/wallet"))
        store.ended(apiCall(id = 2), exchange(callId = 2))
        store.clear()
        assertThat(calls()).isEmpty()
        assertThat(running()).isEmpty()
        assertThat(store.exchangeOf(2)).isNull()
    }

    @Test
    fun `the database is a file that is never backed up, and it is not opened before the first use`() {
        val file = File(context.noBackupFilesDir, "http_stopwatch.db")
        val real = RoomCallStore(context) { config }
        assertThat(file.exists()).isFalse()
        // Room refuses the main thread, which is right: on a phone the store is only used on the background queue.
        var failure: Throwable? = null
        Thread { failure = runCatching { real.ended(apiCall(id = 1).copy(startedAtMillis = System.currentTimeMillis()), exchange()) }.exceptionOrNull() }.apply { start() }.join()
        assertThat(failure).isNull()
        assertThat(file.exists()).isTrue()
        assertThat(runBlocking { real.calls.first() }).hasSize(1)
    }

    private fun calls() = runBlocking { store.calls.first() }

    private fun running() = runBlocking { store.running.first() }

    private fun newStore() = RoomCallStore(config = { config }, now = { clock }, open = ::open)

    /** As a new process: the old connection is closed and the file is opened again. */
    private fun restarted(): RoomCallStore {
        opened.forEach { it.close() }
        opened.clear()
        return newStore()
    }

    private fun open(): StopwatchDatabase =
        Room.databaseBuilder(context, StopwatchDatabase::class.java, "test.db")
            .allowMainThreadQueries()
            .addCallback(RoomCallStore.MarkAbandoned)
            .build()
            .also { opened += it }
}
