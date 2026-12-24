package io.github.rohitkasanwal2708.stopwatch.internal.data

import io.github.rohitkasanwal2708.stopwatch.internal.report.ApiMedian
import io.github.rohitkasanwal2708.stopwatch.internal.report.Baseline
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * The baseline as one small JSON file: a time and one line per API. It is read and written only
 * when the tester is on the Compare page, never while calls are timed. Call it off the main thread.
 */
internal class BaselineStore(
    private val file: () -> File?,
) {
    fun read(): Baseline? {
        val target = file()?.takeIf { it.exists() } ?: return null
        return try {
            val json = JSONObject(target.readText())
            val apis = json.getJSONArray(KEY_APIS)
            Baseline(
                savedAtMillis = json.getLong(KEY_SAVED_AT),
                apis =
                (0 until apis.length()).map { index ->
                    val api = apis.getJSONObject(index)
                    ApiMedian(api = api.getString(KEY_API), median = api.getDouble(KEY_MEDIAN), calls = api.getInt(KEY_CALLS))
                },
            )
        } catch (ignored: IOException) {
            null
        } catch (ignored: JSONException) {
            // A file that cannot be read is no baseline; the next save replaces it.
            null
        }
    }

    /** False when it could not be written. */
    fun save(baseline: Baseline): Boolean {
        val target = file() ?: return false
        val apis = JSONArray()
        baseline.apis.take(MAX_APIS).forEach { api ->
            apis.put(JSONObject().put(KEY_API, api.api).put(KEY_MEDIAN, api.median).put(KEY_CALLS, api.calls))
        }
        return try {
            target.writeText(JSONObject().put(KEY_SAVED_AT, baseline.savedAtMillis).put(KEY_APIS, apis).toString())
            true
        } catch (ignored: IOException) {
            false
        }
    }

    fun clear() {
        file()?.delete()
    }

    private companion object {
        const val KEY_SAVED_AT = "saved_at"
        const val KEY_APIS = "apis"
        const val KEY_API = "api"
        const val KEY_MEDIAN = "median"
        const val KEY_CALLS = "calls"

        /** More than the list of calls can ever hold. */
        const val MAX_APIS = 500
    }
}
