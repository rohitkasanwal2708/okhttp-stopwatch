package io.github.rohitkasanwal2708.stopwatch.internal.ui.components

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.ui.CallsUiEvent

/** Which API's calls the list shows. */
@Composable
internal fun ApiFilterSheet(
    apis: List<String>,
    onEvent: (CallsUiEvent) -> Unit,
) {
    TimingSheet(onDismiss = { onEvent(CallsUiEvent.SheetDismissed) }) {
        TimingSheetColumn(title = stringResource(R.string.httpstopwatch_list_filter_title)) {
            TimingSheetOption(
                label = stringResource(R.string.httpstopwatch_list_filter_all),
                onClick = { onEvent(CallsUiEvent.FilterPicked(null)) },
            )
            LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                items(apis, key = { it }) { api ->
                    TimingSheetOption(label = api, onClick = { onEvent(CallsUiEvent.FilterPicked(api)) })
                }
            }
        }
    }
}
