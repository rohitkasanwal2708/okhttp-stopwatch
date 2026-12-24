package io.github.rohitkasanwal2708.stopwatch.internal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.rohitkasanwal2708.stopwatch.HttpStopwatchConfig
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.ui.ApiTimingsUiEvent
import io.github.rohitkasanwal2708.stopwatch.internal.ui.ApiTimingsUiState
import io.github.rohitkasanwal2708.stopwatch.internal.ui.CallSort
import io.github.rohitkasanwal2708.stopwatch.internal.ui.QuickFilter
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerColors
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerType
import java.util.Locale

/** From how many milliseconds a call is shown as slow. The app sets it in its config. */
internal val LocalSlowCallMillis = staticCompositionLocalOf { HttpStopwatchConfig.DEFAULT_SLOW_CALL_MILLIS }

/**
 * The order of the list, and two filters that leave only the calls worth a look. Each chip is
 * filled while it changes what the list would show by itself; a second tap puts it back.
 */
@Composable
internal fun QuickFilterRow(
    state: ApiTimingsUiState,
    onEvent: (ApiTimingsUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QuickChip(
            text = stringResource(if (state.sort == CallSort.SLOWEST) R.string.httpstopwatch_list_sort_slowest else R.string.httpstopwatch_list_sort_newest),
            isSelected = state.sort == CallSort.SLOWEST,
            onClick = { onEvent(ApiTimingsUiEvent.SortTapped) },
        )
        Spacer(modifier = Modifier.weight(1f))
        QuickChip(
            text = stringResource(R.string.httpstopwatch_list_quick_slow, formatThreshold(state.slowMillis), state.slowCalls),
            isSelected = state.quick == QuickFilter.SLOW,
            onClick = { onEvent(ApiTimingsUiEvent.QuickFilterTapped(QuickFilter.SLOW)) },
        )
        QuickChip(
            text = stringResource(R.string.httpstopwatch_list_quick_failed, state.failedCalls),
            isSelected = state.quick == QuickFilter.FAILED,
            onClick = { onEvent(ApiTimingsUiEvent.QuickFilterTapped(QuickFilter.FAILED)) },
        )
    }
}

@Composable
private fun QuickChip(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier =
        Modifier
            .heightIn(min = 32.dp)
            .clip(shape)
            .background(if (isSelected) ProfilerColors.primaryLight else ProfilerColors.surface)
            .border(1.dp, if (isSelected) ProfilerColors.primaryLight else ProfilerColors.cardBorder, shape)
            .singleClickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = ProfilerType.labelSmallBold,
            color = if (isSelected) ProfilerColors.primary else ProfilerColors.textLabel,
            maxLines = 1,
        )
    }
}

/** 1000 is "1 s", 1500 is "1.5 s", 800 is "800 ms". */
internal fun formatThreshold(millis: Long): String =
    when {
        millis < MILLIS_IN_SECOND -> "$millis ms"
        millis % MILLIS_IN_SECOND == 0L -> "${millis / MILLIS_IN_SECOND} s"
        else -> String.format(Locale.US, "%.1f s", millis / MILLIS_IN_SECOND.toDouble())
    }

private const val MILLIS_IN_SECOND = 1_000L
