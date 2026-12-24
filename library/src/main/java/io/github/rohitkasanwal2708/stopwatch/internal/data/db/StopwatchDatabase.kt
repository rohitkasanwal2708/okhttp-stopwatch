package io.github.rohitkasanwal2708.stopwatch.internal.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** One call. Small on purpose: this is all the list of calls reads. */
@Entity(tableName = "calls", indices = [Index("api")])
internal class CallRow(
    /** Unique, and higher for a later start. */
    @PrimaryKey val id: Long,
    val startedAtMillis: Long,
    val api: String,
    val method: String,
    val url: String,
    val state: Int,
    /** The timing as JSON. Null until the call ends. */
    val timing: String?,
    /** What the headers and bodies of this call take, for the storage limit. */
    val storedBytes: Long,
) {
    companion object {
        const val RUNNING = 0
        const val FINISHED = 1

        /** Still running when the app's process ended. */
        const val ABANDONED = 2
    }
}

/** What a call sent and got back. Read only when that call is opened. */
@Entity(
    tableName = "exchanges",
    foreignKeys = [ForeignKey(entity = CallRow::class, parentColumns = ["id"], childColumns = ["callId"], onDelete = ForeignKey.CASCADE)],
)
internal class ExchangeRow(
    @PrimaryKey val callId: Long,
    val method: String,
    val url: String,
    val requestHeaders: String,
    val requestContentType: String?,
    val requestBody: String?,
    val requestBodyNote: String,
    val requestBodyBytes: Long?,
    val responseHeaders: String,
    val responseContentType: String?,
    val responseBody: String?,
    val responseBodyNote: String,
    val responseBodyBytes: Long?,
)

@Dao
internal interface CallDao {
    @Upsert
    fun upsert(call: CallRow)

    @Upsert
    fun upsert(exchange: ExchangeRow)

    @Query("SELECT * FROM calls WHERE state != 0 ORDER BY id DESC")
    fun ended(): Flow<List<CallRow>>

    @Query("SELECT * FROM calls WHERE state = 0 ORDER BY id DESC")
    fun running(): Flow<List<CallRow>>

    @Query("SELECT * FROM exchanges WHERE callId = :callId")
    fun exchange(callId: Long): ExchangeRow?

    @Query(
        "UPDATE exchanges SET responseBody = :body, responseBodyNote = :note, responseContentType = :contentType, " +
            "responseBodyBytes = :bytes WHERE callId = :callId",
    )
    fun setResponseBody(
        callId: Long,
        body: String?,
        note: String,
        contentType: String?,
        bytes: Long?,
    ): Int

    @Query("UPDATE calls SET storedBytes = storedBytes + :bytes WHERE id = :id")
    fun addStoredBytes(
        id: Long,
        bytes: Long,
    )

    @Query(
        "DELETE FROM calls WHERE api = :api AND state != 0 AND id NOT IN " +
            "(SELECT id FROM calls WHERE api = :api AND state != 0 ORDER BY id DESC LIMIT :keep)",
    )
    fun trimApi(
        api: String,
        keep: Int,
    )

    @Query("DELETE FROM calls WHERE state != 0 AND id NOT IN (SELECT id FROM calls WHERE state != 0 ORDER BY id DESC LIMIT :keep)")
    fun trim(keep: Int)

    @Query("DELETE FROM calls WHERE startedAtMillis < :before")
    fun deleteOlderThan(before: Long)

    @Query("SELECT COALESCE(SUM(storedBytes), 0) FROM calls")
    fun storedBytes(): Long

    @Query("SELECT id FROM calls WHERE storedBytes > 0 ORDER BY id ASC LIMIT :count")
    fun oldestWithBodies(count: Int): List<Long>

    @Query(
        "UPDATE exchanges SET requestBodyNote = CASE WHEN requestBody IS NULL THEN requestBodyNote ELSE 'REMOVED' END, " +
            "responseBodyNote = CASE WHEN responseBody IS NULL THEN responseBodyNote ELSE 'REMOVED' END, requestBody = NULL, responseBody = NULL " +
            "WHERE callId IN (:ids)",
    )
    fun dropBodies(ids: List<Long>)

    @Query("UPDATE calls SET storedBytes = 0 WHERE id IN (:ids)")
    fun clearStoredBytes(ids: List<Long>)

    @Query("DELETE FROM calls")
    fun clear()
}

@Database(entities = [CallRow::class, ExchangeRow::class], version = 1, exportSchema = false)
internal abstract class StopwatchDatabase : RoomDatabase() {
    abstract fun calls(): CallDao
}
