package io.github.rohitkasanwal2708.stopwatch.internal.ui

import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.RepeatableApi
import io.github.rohitkasanwal2708.stopwatch.internal.model.RunningCall

internal data class ApiTimingsUiState(
    /** What the search box holds; the list shows the calls whose API, URL, status or error has it. */
    val query: String = "",
    /** Calls that have started and not ended yet. */
    val running: List<RunningCall> = emptyList(),
    /** Newest first; only those of [filter] when there is one. */
    val calls: List<ApiCallTiming> = emptyList(),
    /** Every API in the saved calls, by name. */
    val apis: List<String> = emptyList(),
    val filter: String? = null,
    val isFilterOpen: Boolean = false,
    /** The sheet that shares every kept call as a file. */
    val isExportOpen: Boolean = false,
    /** False when no client was attached, and then "Close connection" is not offered. */
    val canCloseConnections: Boolean = false,
    /** What "Close connection" can call afterwards; null while its sheet is closed. */
    val repeatableApis: List<RepeatableApi>? = null,
    /** Closing the connection, or waiting for the repeated call. */
    val isWorking: Boolean = false,
    val sort: CallSort = CallSort.NEWEST,
    /** Null shows every call of [filter]. */
    val quick: QuickFilter? = null,
    val slowMillis: Long = 1_000,
    /** How many calls of [filter] there are before [quick] is applied, and how many of them each chip would leave. */
    val allCalls: Int = 0,
    val slowCalls: Int = 0,
    val failedCalls: Int = 0,
)

internal enum class CallSort { NEWEST, SLOWEST }

internal enum class QuickFilter { SLOW, FAILED }

internal sealed interface ApiTimingsUiEvent {
    data class CallTapped(val callId: Long) : ApiTimingsUiEvent

    data object ClearTapped : ApiTimingsUiEvent

    data class SearchChanged(val text: String) : ApiTimingsUiEvent

    data object FilterTapped : ApiTimingsUiEvent

    /** Null shows every API. */
    data class FilterPicked(val api: String?) : ApiTimingsUiEvent

    /** Switches between newest first and slowest first. */
    data object SortTapped : ApiTimingsUiEvent

    /** Shows only these calls; tapped again, all of them. */
    data class QuickFilterTapped(val filter: QuickFilter) : ApiTimingsUiEvent

    /** The share button of the header. */
    data object ShareTapped : ApiTimingsUiEvent

    data object ExportHarTapped : ApiTimingsUiEvent

    data object ExportCsvTapped : ApiTimingsUiEvent

    data object CloseConnectionTapped : ApiTimingsUiEvent

    data class RepeatTapped(val api: RepeatableApi) : ApiTimingsUiEvent

    data object OnlyCloseTapped : ApiTimingsUiEvent

    data object SheetDismissed : ApiTimingsUiEvent
}

internal sealed interface ApiTimingsUiEffect {
    data class OpenDetails(val callId: Long) : ApiTimingsUiEffect

    data object ShowConnectionClosed : ApiTimingsUiEffect

    data object ShowConnectionStillOpen : ApiTimingsUiEffect

    data class ShareFile(val file: SharedFile) : ApiTimingsUiEffect
}
