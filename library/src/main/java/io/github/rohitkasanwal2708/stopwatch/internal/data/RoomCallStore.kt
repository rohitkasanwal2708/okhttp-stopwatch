package io.github.rohitkasanwal2708.stopwatch.internal.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.internal.data.db.CallRow
import io.github.rohitkasanwal2708.stopwatch.internal.data.db.ExchangeRow
import io.github.rohitkasanwal2708.stopwatch.internal.data.db.StopwatchDatabase
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTimingSteps
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyNote
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyText
import io.github.rohitkasanwal2708.stopwatch.internal.model.Exchange
import io.github.rohitkasanwal2708.stopwatch.internal.model.RunningCall
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

/**
 * The calls in a Room database that is never backed up. A call is written when it starts and again
 * when it ends, so what the app did survives a crash, and a call that was cut off by one is shown
 * as such. Nothing is held in memory: the list is read while the screen is open, a call's headers
 * and bodies when that call is opened.
 */
internal class RoomCallStore(
    private val config: () -> HttpStopwatchConfig,
    private val now: () -> Long = System::currentTimeMillis,
    open: () -> StopwatchDatabase,
) : CallStore {
    constructor(context: Context, config: () -> HttpStopwatchConfig) : this(
        config = config,
        open = {
            Room.databaseBuilder(context, StopwatchDatabase::class.java, File(context.noBackupFilesDir, FILE_NAME).path)
                // The data is a debugging aid: a new version of the library starts with an empty list.
                .fallbackToDestructiveMigration()
                .addCallback(MarkAbandoned)
                .build()
        },
    )

    /** Opened by the first call or by the screen, whichever comes first; never when the app starts. */
    private val database by lazy(open)
    private val dao get() = database.calls()

    private var writes = 0

    /** Parsed timings of the rows on screen, so a new call does not parse the old ones again. */
    private var parsed = HashMap<Long, ApiCallTiming>()

    override val calls: Flow<List<ApiCallTiming>>
        get() =
            dao.ended().map { rows ->
                val fresh = HashMap<Long, ApiCallTiming>(rows.size)
                rows.mapNotNull { row -> (parsed[row.id] ?: row.toTiming())?.also { fresh[row.id] = it } }.also { parsed = fresh }
            }

    override val running: Flow<List<RunningCall>>
        get() = dao.running().map { rows -> rows.map { RunningCall(it.id, it.startedAtMillis, it.api, it.url) } }

    override fun started(call: RunningCall) {
        dao.upsert(CallRow(call.id, call.startedAtMillis, call.api, method = "", url = call.url, state = CallRow.RUNNING, timing = null, storedBytes = 0))
    }

    override fun ended(
        call: ApiCallTiming,
        exchange: Exchange?,
    ) {
        val settings = config()
        database.runInTransaction {
            dao.upsert(
                CallRow(
                    id = call.id,
                    startedAtMillis = call.startedAtMillis,
                    api = call.api,
                    method = exchange?.method.orEmpty(),
                    url = call.url,
                    state = CallRow.FINISHED,
                    timing = callToJson(call),
                    storedBytes = exchange?.storedBytes ?: 0,
                ),
            )
            exchange?.let { dao.upsert(it.toRow()) }
            dao.trimApi(call.api, settings.maxCallsPerApi)
            dao.trim(settings.maxCalls)
            if (writes++ % SWEEP_EVERY == 0) dao.deleteOlderThan(now() - settings.keepForMillis)
            keepUnder(settings.maxStorageBytes)
        }
    }

    override fun responseBody(
        callId: Long,
        body: BodyText,
    ) {
        database.runInTransaction {
            if (dao.setResponseBody(callId, body.text, body.note.name, body.contentType, body.bytes) > 0) {
                dao.addStoredBytes(callId, (body.text?.length ?: 0).toLong())
                keepUnder(config().maxStorageBytes)
            }
        }
    }

    override fun exchangeOf(callId: Long): Exchange? = dao.exchange(callId)?.toExchange()

    override fun clear() = dao.clear()

    /** Drops the oldest bodies, call by call, until the rest fits. The timings and the headers stay. */
    private fun keepUnder(maxBytes: Long) {
        while (dao.storedBytes() > maxBytes) {
            val oldest = dao.oldestWithBodies(DROP_AT_ONCE)
            if (oldest.isEmpty()) return
            dao.dropBodies(oldest)
            dao.clearStoredBytes(oldest)
        }
    }

    private fun CallRow.toTiming(): ApiCallTiming? =
        when {
            timing != null -> callFromJson(timing)
            state == CallRow.ABANDONED ->
                ApiCallTiming(
                    id = id,
                    startedAtMillis = startedAtMillis,
                    api = api,
                    httpStatus = null,
                    error = ABANDONED_ERROR,
                    hadTokenRefresh = false,
                    connection = "",
                    url = url,
                    steps = ApiTimingSteps(beforeRequest = 0.0, afterAnswer = 0.0, total = 0.0),
                )
            else -> null
        }

    /** When the database opens, a call still marked as running belongs to a process that is gone. */
    internal object MarkAbandoned : RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
            db.execSQL("UPDATE calls SET state = ${CallRow.ABANDONED} WHERE state = ${CallRow.RUNNING}")
        }
    }

    companion object {
        const val FILE_NAME = "http_stopwatch.db"
        const val ABANDONED_ERROR = "App closed before the call ended"
        private const val SWEEP_EVERY = 20
        private const val DROP_AT_ONCE = 1
    }
}

private fun Exchange.toRow() =
    ExchangeRow(
        callId = callId,
        method = method,
        url = url,
        requestHeaders = requestHeaders.toLines(),
        requestContentType = requestBody.contentType,
        requestBody = requestBody.text,
        requestBodyNote = requestBody.note.name,
        requestBodyBytes = requestBody.bytes,
        responseHeaders = responseHeaders.toLines(),
        responseContentType = responseBody.contentType,
        responseBody = responseBody.text,
        responseBodyNote = responseBody.note.name,
        responseBodyBytes = responseBody.bytes,
    )

private fun ExchangeRow.toExchange() =
    Exchange(
        callId = callId,
        method = method,
        url = url,
        requestHeaders = requestHeaders.toHeaders(),
        requestBody = BodyText(requestBody, noteOf(requestBodyNote), requestContentType, requestBodyBytes),
        responseHeaders = responseHeaders.toHeaders(),
        responseBody = BodyText(responseBody, noteOf(responseBodyNote), responseContentType, responseBodyBytes),
    )

private fun noteOf(name: String): BodyNote = BodyNote.entries.firstOrNull { it.name == name } ?: BodyNote.REMOVED

// A header value cannot hold a line break, so one header per line is safe.
private fun List<Pair<String, String>>.toLines(): String = joinToString("\n") { (name, value) -> "$name: $value" }

private fun String.toHeaders(): List<Pair<String, String>> =
    if (isEmpty()) emptyList() else lines().map { line -> line.substringBefore(": ") to line.substringAfter(": ", "") }
