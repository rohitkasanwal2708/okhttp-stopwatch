package io.github.rohitkasanwal2708.stopwatch.internal.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.ui.ApiTimingsUiEvent

/** The ways to hand every kept call to someone else, as one file. */
@Composable
internal fun ExportSheet(
    calls: Int,
    onEvent: (ApiTimingsUiEvent) -> Unit,
) {
    TimingSheet(onDismiss = { onEvent(ApiTimingsUiEvent.SheetDismissed) }) {
        TimingSheetColumn(title = pluralStringResource(R.plurals.httpstopwatch_export_title, calls, calls)) {
            TimingSheetOption(
                label = stringResource(R.string.httpstopwatch_export_har),
                note = stringResource(R.string.httpstopwatch_export_har_note),
                onClick = { onEvent(ApiTimingsUiEvent.ExportHarTapped) },
            )
            TimingSheetOption(
                label = stringResource(R.string.httpstopwatch_export_csv),
                note = stringResource(R.string.httpstopwatch_export_csv_note),
                onClick = { onEvent(ApiTimingsUiEvent.ExportCsvTapped) },
            )
        }
    }
}
