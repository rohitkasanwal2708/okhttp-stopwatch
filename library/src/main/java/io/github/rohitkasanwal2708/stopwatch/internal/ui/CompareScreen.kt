package io.github.rohitkasanwal2708.stopwatch.internal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.ProfilerRepository
import io.github.rohitkasanwal2708.stopwatch.internal.data.BaselineStore
import io.github.rohitkasanwal2708.stopwatch.internal.report.ApiChange
import io.github.rohitkasanwal2708.stopwatch.internal.report.ApiMedian
import io.github.rohitkasanwal2708.stopwatch.internal.report.Baseline
import io.github.rohitkasanwal2708.stopwatch.internal.report.Comparison
import io.github.rohitkasanwal2708.stopwatch.internal.report.compareWith
import io.github.rohitkasanwal2708.stopwatch.internal.report.mediansByApi
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.BAR_GAP
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.CardTitle
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.GraphCard
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.Headline
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.ProfilerPage
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.TextButton
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.TimeBar
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.TimingNote
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.shortMillis
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerColors
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerTheme
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Before and after: "Set baseline" saves each API's median, and from then on the page shows how
 * the calls made since compare with it. For checking a backend or app change.
 */
@Composable
internal fun CompareScreen(
    repository: ProfilerRepository,
    store: BaselineStore,
    tabs: @Composable () -> Unit,
    onNavigateBack: () -> Unit,
) {
    LaunchedEffect(Unit) { repository.load() }
    val calls by repository.calls.collectAsStateWithLifecycle()
    var baseline by remember { mutableStateOf<Baseline?>(null) }
    var isLoaded by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(store) {
        baseline = withContext(Dispatchers.IO) { store.read() }
        isLoaded = true
    }
    val medians = remember(calls) { calls.mediansByApi() }
    val comparison = remember(calls, baseline) { baseline?.let { calls.compareWith(it) } }
    ProfilerPage(tabs = tabs, onBack = onNavigateBack) {
        if (!isLoaded) return@ProfilerPage
        CompareContent(
            comparison = comparison,
            apisNow = medians.size,
            onSet = {
                val next = Baseline(savedAtMillis = System.currentTimeMillis(), apis = medians)
                scope.launch { if (withContext(Dispatchers.IO) { store.save(next) }) baseline = next }
            },
            onClear = {
                scope.launch {
                    withContext(Dispatchers.IO) { store.clear() }
                    baseline = null
                }
            },
        )
    }
}

@Composable
private fun CompareContent(
    comparison: Comparison?,
    apisNow: Int,
    onSet: () -> Unit,
    onClear: () -> Unit,
) {
    if (comparison == null) {
        GraphCard {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CardTitle(stringResource(R.string.httpstopwatch_compare_empty_title))
                TimingNote(stringResource(R.string.httpstopwatch_compare_empty_note))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = pluralStringResource(R.plurals.httpstopwatch_compare_apis_now, apisNow, apisNow),
                    style = ProfilerType.bodySmallMedium,
                    color = ProfilerColors.textLabel,
                    modifier = Modifier.weight(1f),
                )
                TextButton(text = stringResource(R.string.httpstopwatch_compare_set), isEnabled = apisNow > 0, onClick = onSet)
            }
        }
        return
    }
    val change = comparison.afterMillis - comparison.beforeMillis
    GraphCard {
        Headline(
            title = stringResource(R.string.httpstopwatch_compare_title),
            millis = null,
            figure = if (comparison.compared == 0) "-" else signed(change),
            note =
            if (comparison.compared == 0) {
                stringResource(R.string.httpstopwatch_compare_nothing_yet)
            } else {
                pluralStringResource(
                    R.plurals.httpstopwatch_compare_summary,
                    comparison.compared,
                    comparison.compared,
                    shortMillis(comparison.beforeMillis),
                    shortMillis(comparison.afterMillis),
                )
            },
        )
        val scale = (comparison.changes.maxOfOrNull { maxOf(it.before?.median ?: 0.0, it.after?.median ?: 0.0) } ?: 0.0).coerceAtLeast(MIN_MILLIS)
        comparison.changes.forEach { ChangeRow(change = it, scale = scale) }
        if (comparison.changes.isNotEmpty()) TimingNote(stringResource(R.string.httpstopwatch_compare_legend))
    }
    GraphCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CardTitle(stringResource(R.string.httpstopwatch_compare_baseline_title))
            TimingNote(
                pluralStringResource(
                    R.plurals.httpstopwatch_compare_baseline_note,
                    comparison.baseline.apis.size,
                    comparison.baseline.apis.size,
                    formatDay(comparison.baseline.savedAtMillis),
                ),
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(text = stringResource(R.string.httpstopwatch_compare_set_again), isEnabled = apisNow > 0, onClick = onSet)
            TextButton(text = stringResource(R.string.httpstopwatch_compare_clear), onClick = onClear)
        }
    }
}

/** The API, its two medians and the change; under it the baseline as a light bar and now as a solid one. */
@Composable
private fun ChangeRow(
    change: ApiChange,
    scale: Double,
) {
    val percent = change.changePercent
    Column(verticalArrangement = Arrangement.spacedBy(BAR_GAP)) {
        Text(text = change.api, style = ProfilerType.bodySmallMedium, color = ProfilerColors.textLabel)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.httpstopwatch_compare_before_after, shortMillis(change.before?.median), shortMillis(change.after?.median)),
                style = ProfilerType.bodySmallMedium,
                color = ProfilerColors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text =
                when {
                    percent != null -> stringResource(R.string.httpstopwatch_compare_percent, signedNumber(percent.roundToInt()))
                    change.after == null -> stringResource(R.string.httpstopwatch_compare_not_called)
                    else -> stringResource(R.string.httpstopwatch_compare_not_in_baseline)
                },
                style = ProfilerType.bodySmallSemiBold,
                // Slower is the one thing here that needs to be noticed.
                color = if (percent != null && percent >= SLOWER_PERCENT) ProfilerColors.error else ProfilerColors.textSecondary,
            )
        }
        change.before?.let { TimeBar(average = it.median / scale, color = ProfilerColors.chartRequestLight) }
        change.after?.let { TimeBar(average = it.median / scale, color = ProfilerColors.accent) }
    }
}

private fun signed(millis: Double): String = (if (millis > 0) "+" else if (millis < 0) "−" else "") + shortMillis(abs(millis))

private fun signedNumber(value: Int): String = (if (value > 0) "+" else if (value < 0) "−" else "") + abs(value)

private fun formatDay(millis: Long): String = SimpleDateFormat("d MMM, HH:mm", Locale.US).format(Date(millis))

@Preview(widthDp = 360, heightDp = 900)
@Composable
private fun CompareContentPreview() {
    val baseline =
        Baseline(
            savedAtMillis = 0,
            apis =
            listOf(
                ApiMedian(api = "POST /v1/home", median = 640.0, calls = 9),
                ApiMedian(api = "GET /v1/wallet", median = 310.0, calls = 12),
                ApiMedian(api = "GET /v1/streaks", median = 280.0, calls = 4),
            ),
        )
    val comparison =
        Comparison(
            baseline = baseline,
            changes =
            listOf(
                ApiChange("POST /v1/home", baseline.apis[0], ApiMedian("POST /v1/home", 410.0, 6)),
                ApiChange("GET /v1/wallet", baseline.apis[1], ApiMedian("GET /v1/wallet", 352.0, 5)),
                ApiChange("GET /v1/streaks", baseline.apis[2], null),
                ApiChange("GET /v1/rewards", null, ApiMedian("GET /v1/rewards", 220.0, 2)),
            ),
            compared = 2,
            beforeMillis = 950.0,
            afterMillis = 762.0,
        )
    ProfilerTheme {
        Column(modifier = Modifier.background(ProfilerColors.page).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CompareContent(comparison = comparison, apisNow = 3, onSet = {}, onClear = {})
            CompareContent(comparison = null, apisNow = 3, onSet = {}, onClear = {})
        }
    }
}

private const val MIN_MILLIS = 0.001

/** Under this a change is within what two runs of the same build differ by. */
private const val SLOWER_PERCENT = 10.0
