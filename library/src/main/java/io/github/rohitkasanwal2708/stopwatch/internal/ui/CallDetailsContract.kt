package io.github.rohitkasanwal2708.stopwatch.internal.ui

import io.github.rohitkasanwal2708.stopwatch.internal.model.CallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiSummary
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTotalStats
import io.github.rohitkasanwal2708.stopwatch.internal.model.Exchange
import io.github.rohitkasanwal2708.stopwatch.internal.report.TimingLine

/** What of a call the details screen shows. */
internal enum class DetailsTab {
    TIMING,
    REQUEST,
    RESPONSE,
}

/** The two ways the timing is shown. */
internal enum class TimingView {
    GRAPH,
    NUMBERS,
}

internal data class CallDetailsUiState(
    val tab: DetailsTab = DetailsTab.TIMING,
    val view: TimingView = TimingView.GRAPH,
    val call: CallTiming? = null,
    val lines: List<TimingLine> = emptyList(),
    /** Over the saved calls of this API. */
    val summary: ApiSummary? = null,
    /** Over every saved call. */
    val allApisSummary: ApiSummary? = null,
    val totalsByApi: List<ApiTotalStats> = emptyList(),
    /** This call and those that ran while it did, by start; empty when it ran alone. */
    val runningTogether: List<CallTiming> = emptyList(),
    /** The API is safe to send again and the app has called it since it started. */
    val canRepeat: Boolean = false,
    val isCallingAgain: Boolean = false,
    /** Which of the extra calls is running; null when none is. */
    val extraCall: Int? = null,
    /** What the shown call sent and got back. Null until it is read, and when nothing of it is kept. */
    val exchange: Exchange? = null,
    /** Null while the share sheet is closed. */
    val shareOptions: ShareOptions? = null,
) {
    /** One repeated call at a time, so they do not slow each other down. */
    val isBusy: Boolean
        get() = isCallingAgain || extraCall != null
}

internal data class ShareOptions(
    /** False when nothing of the request is kept. */
    val hasRequest: Boolean,
    /** Running the command would do more than read. */
    val changesData: Boolean,
)

internal sealed interface CallDetailsUiEvent {
    data class ScreenOpened(val callId: Long) : CallDetailsUiEvent

    /** Back to the list: repeated calls that are still running stop. */
    data object ScreenClosed : CallDetailsUiEvent

    data class TabSelected(val tab: DetailsTab) : CallDetailsUiEvent

    data class ViewSelected(val view: TimingView) : CallDetailsUiEvent

    data object CallAgainTapped : CallDetailsUiEvent

    data object CallMoreTapped : CallDetailsUiEvent

    data object ShareTapped : CallDetailsUiEvent

    data object CopyCurlTapped : CallDetailsUiEvent

    data object ShareTextTapped : CallDetailsUiEvent

    data object ShareHarTapped : CallDetailsUiEvent

    data object SheetDismissed : CallDetailsUiEvent
}

internal sealed interface CallDetailsUiEffect {
    /** May hold a login token, so it goes to the clipboard as sensitive. */
    data class CopyCurl(val command: String) : CallDetailsUiEffect

    data class ShareText(val text: String) : CallDetailsUiEffect

    data class ShareFile(val file: SharedFile) : CallDetailsUiEffect
}
