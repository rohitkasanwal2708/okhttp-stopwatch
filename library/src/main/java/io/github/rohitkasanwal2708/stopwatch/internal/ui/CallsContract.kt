package io.github.rohitkasanwal2708.stopwatch.internal.ui

import io.github.rohitkasanwal2708.stopwatch.internal.model.CallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.RepeatableApi
import io.github.rohitkasanwal2708.stopwatch.internal.model.RunningCall

internal data class CallsUiState(
    /** What the search box holds; the list shows the calls whose API, URL, status or error has it. */
    val query: String = "",
    /** Calls that have started and not ended yet. */
    val running: List<RunningCall> = emptyList(),
    /** Newest first; only those of [filter] when there is one. */
    val calls: List<CallTiming> = emptyList(),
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

internal sealed interface CallsUiEvent {
    data class CallTapped(val callId: Long) : CallsUiEvent

    data object ClearTapped : CallsUiEvent

    data class SearchChanged(val text: String) : CallsUiEvent

    data object FilterTapped : CallsUiEvent

    /** Null shows every API. */
    data class FilterPicked(val api: String?) : CallsUiEvent

    /** Switches between newest first and slowest first. */
    data object SortTapped : CallsUiEvent

    /** Shows only these calls; tapped again, all of them. */
    data class QuickFilterTapped(val filter: QuickFilter) : CallsUiEvent

    /** The share button of the header. */
    data object ShareTapped : CallsUiEvent

    data object ExportHarTapped : CallsUiEvent

    data object ExportCsvTapped : CallsUiEvent

    data object CloseConnectionTapped : CallsUiEvent

    data class RepeatTapped(val api: RepeatableApi) : CallsUiEvent

    data object OnlyCloseTapped : CallsUiEvent

    data object SheetDismissed : CallsUiEvent
}

internal sealed interface CallsUiEffect {
    data class OpenDetails(val callId: Long) : CallsUiEffect

    data object ShowConnectionClosed : CallsUiEffect

    data object ShowConnectionStillOpen : CallsUiEffect

    data class ShareFile(val file: SharedFile) : CallsUiEffect
}
