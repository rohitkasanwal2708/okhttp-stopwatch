package io.github.rohitkasanwal2708.stopwatch.internal.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.SegmentedControl

/** The pages of the profiler, in the order of the switch under the title. */
internal enum class ProfilerTab(
    /** A string resource. */
    val label: Int,
) {
    CALLS(R.string.httpstopwatch_tab_calls),
    TIMELINE(R.string.httpstopwatch_tab_timeline),
    INSIGHTS(R.string.httpstopwatch_tab_insights),
    COMPARE(R.string.httpstopwatch_tab_compare),
}

/** The switch between the pages. With a single page there is nothing to switch, so nothing is drawn. */
@Composable
internal fun ProfilerTabs(
    selected: ProfilerTab,
    onSelected: (ProfilerTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (ProfilerTab.entries.size < 2) return
    SegmentedControl(
        options = ProfilerTab.entries,
        selected = selected,
        onSelected = onSelected,
        label = { stringResource(it.label) },
        modifier = modifier.padding(top = 14.dp),
    )
}
