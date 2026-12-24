package io.github.rohitkasanwal2708.stopwatch.internal.ui.components

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.model.RepeatableApi
import io.github.rohitkasanwal2708.stopwatch.internal.ui.ApiTimingsUiEvent
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerTheme

/** What to call once the connection is closed: the last API, any other one, or nothing. */
@Composable
internal fun CloseConnectionSheet(
    apis: List<RepeatableApi>,
    onEvent: (ApiTimingsUiEvent) -> Unit,
) {
    TimingSheet(onDismiss = { onEvent(ApiTimingsUiEvent.SheetDismissed) }) {
        CloseConnectionSheetContent(apis = apis, onEvent = onEvent)
    }
}

@Composable
private fun CloseConnectionSheetContent(
    apis: List<RepeatableApi>,
    onEvent: (ApiTimingsUiEvent) -> Unit,
) {
    TimingSheetColumn(
        title = stringResource(R.string.httpstopwatch_list_sheet_title),
        note = stringResource(R.string.httpstopwatch_list_sheet_body),
    ) {
        LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
            items(apis, key = { it.api }) { api ->
                TimingSheetOption(
                    label = api.api,
                    note = if (api.isLast) stringResource(R.string.httpstopwatch_list_last_call) else "",
                    onClick = { onEvent(ApiTimingsUiEvent.RepeatTapped(api)) },
                )
            }
        }
        TimingSheetOption(
            label = stringResource(R.string.httpstopwatch_list_only_close),
            onClick = { onEvent(ApiTimingsUiEvent.OnlyCloseTapped) },
        )
    }
}

/** Sheet windows do not render in Layoutlib, so the preview shows the content alone. */
@Preview(showBackground = true, widthDp = 360)
@Composable
private fun CloseConnectionSheetPreview() {
    ProfilerTheme {
        CloseConnectionSheetContent(
            apis =
            listOf(
                RepeatableApi(api = "GET /v1/home", isLast = true),
                RepeatableApi(api = "GET /v1/wallet", isLast = false),
            ),
            onEvent = {},
        )
    }
}
