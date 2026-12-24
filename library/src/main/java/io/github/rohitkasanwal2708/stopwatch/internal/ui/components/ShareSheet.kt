package io.github.rohitkasanwal2708.stopwatch.internal.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.ui.ApiTimingDetailsUiEvent
import io.github.rohitkasanwal2708.stopwatch.internal.ui.ShareOptions

/** The ways to hand a call to someone else. The cURL option says what it holds before it is copied. */
@Composable
internal fun ShareSheet(
    options: ShareOptions,
    onEvent: (ApiTimingDetailsUiEvent) -> Unit,
) {
    TimingSheet(onDismiss = { onEvent(ApiTimingDetailsUiEvent.SheetDismissed) }) {
        TimingSheetColumn(title = stringResource(R.string.httpstopwatch_share_title)) {
            TimingSheetOption(
                label = stringResource(R.string.httpstopwatch_share_curl),
                note =
                stringResource(
                    when {
                        !options.hasRequest -> R.string.httpstopwatch_share_curl_missing
                        !options.showsSensitiveHeaders && options.changesData -> R.string.httpstopwatch_share_curl_hidden_changes_data
                        !options.showsSensitiveHeaders -> R.string.httpstopwatch_share_curl_hidden_note
                        options.changesData -> R.string.httpstopwatch_share_curl_changes_data
                        else -> R.string.httpstopwatch_share_curl_note
                    },
                ),
                isWarning = options.hasRequest && options.changesData,
                isEnabled = options.hasRequest,
                onClick = { onEvent(ApiTimingDetailsUiEvent.CopyCurlTapped) },
            )
            TimingSheetOption(
                label = stringResource(R.string.httpstopwatch_share_text),
                note = stringResource(R.string.httpstopwatch_share_text_note),
                onClick = { onEvent(ApiTimingDetailsUiEvent.ShareTextTapped) },
            )
            TimingSheetOption(
                label = stringResource(R.string.httpstopwatch_share_har),
                note = stringResource(R.string.httpstopwatch_share_har_note),
                onClick = { onEvent(ApiTimingDetailsUiEvent.ShareHarTapped) },
            )
        }
    }
}
