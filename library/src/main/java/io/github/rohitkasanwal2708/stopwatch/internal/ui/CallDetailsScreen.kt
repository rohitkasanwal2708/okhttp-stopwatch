package io.github.rohitkasanwal2708.stopwatch.internal.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiSummary
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTotalStats
import io.github.rohitkasanwal2708.stopwatch.internal.model.CallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.StepStats
import io.github.rohitkasanwal2708.stopwatch.internal.model.StepTimes
import io.github.rohitkasanwal2708.stopwatch.internal.model.TimingStep
import io.github.rohitkasanwal2708.stopwatch.internal.report.TimingLine
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.BackHeader
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.CallAgainButton
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.CallGraphCard
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.CallMoreButton
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.ExchangeView
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.GraphLegend
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.RunningTogetherCard
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.SegmentedControl
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.ShareSheet
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.SummaryGraphCard
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.TimingNote
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.TotalsGraphCard
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.singleClickable
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchColors
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchTheme
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchType

/** One call, then the average, min and max of its API and of all APIs, as bars or as exact numbers. */
@Composable
internal fun CallDetailsScreen(
    viewModel: CallDetailsViewModel,
    callId: Long,
    onNavigateBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(callId) { viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId)) }
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is CallDetailsUiEffect.CopyCurl -> context.copySensitive(effect.command)
                is CallDetailsUiEffect.ShareText -> context.shareText(effect.text)
                is CallDetailsUiEffect.ShareFile -> context.shareFile(effect.file)
            }
        }
    }

    CallDetailsContent(state = state, onEvent = viewModel::onEvent, onBack = onNavigateBack)

    state.shareOptions?.let { ShareSheet(options = it, onEvent = viewModel::onEvent) }
}

@Composable
internal fun CallDetailsContent(
    state: CallDetailsUiState,
    onEvent: (CallDetailsUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
        modifier
            .fillMaxSize()
            .background(StopwatchColors.page)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp),
    ) {
        Box {
            BackHeader(
                title = stringResource(R.string.httpstopwatch_details_title),
                titleStyle = StopwatchType.heading5Medium,
                topGap = 10.dp,
                onBack = onBack,
            )
            ShareButton(
                onClick = { onEvent(CallDetailsUiEvent.ShareTapped) },
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }
        SegmentedControl(
            options = DetailsTab.entries,
            selected = state.tab,
            onSelected = { onEvent(CallDetailsUiEvent.TabSelected(it)) },
            label = {
                stringResource(
                    when (it) {
                        DetailsTab.TIMING -> R.string.httpstopwatch_details_tab_timing
                        DetailsTab.REQUEST -> R.string.httpstopwatch_details_tab_request
                        DetailsTab.RESPONSE -> R.string.httpstopwatch_details_tab_response
                    },
                )
            },
            modifier = Modifier.padding(top = 14.dp),
        )
        val context = LocalContext.current
        when (state.tab) {
            DetailsTab.TIMING -> TimingTab(state, onEvent, Modifier.weight(1f))
            DetailsTab.REQUEST ->
                state.exchange?.let { kept ->
                    ExchangeView(
                        firstLine = "${kept.method} ${kept.url}",
                        headers = kept.requestHeaders,
                        body = kept.requestBody,
                        onCopy = context::copySensitive,
                        modifier = Modifier.weight(1f),
                    )
                } ?: NothingKept(R.string.httpstopwatch_exchange_missing)
            DetailsTab.RESPONSE -> {
                val kept = state.exchange
                val call = state.call
                when {
                    kept == null -> NothingKept(R.string.httpstopwatch_exchange_missing)
                    call?.httpStatus == null -> NothingKept(R.string.httpstopwatch_exchange_no_answer, call?.error)
                    else ->
                        ExchangeView(
                            firstLine = listOfNotNull(call.httpStatus.toString(), call.connection.substringBefore(',').takeIf { it.isNotBlank() }).joinToString("  ·  "),
                            headers = kept.responseHeaders,
                            body = kept.responseBody,
                            onCopy = context::copySensitive,
                            modifier = Modifier.weight(1f),
                        )
                }
            }
        }
    }
}

@Composable
private fun TimingTab(
    state: CallDetailsUiState,
    onEvent: (CallDetailsUiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SegmentedControl(
            options = TimingView.entries,
            selected = state.view,
            onSelected = { onEvent(CallDetailsUiEvent.ViewSelected(it)) },
            label = {
                stringResource(
                    when (it) {
                        TimingView.GRAPH -> R.string.httpstopwatch_details_view_graph
                        TimingView.NUMBERS -> R.string.httpstopwatch_details_view_numbers
                    },
                )
            },
            modifier = Modifier.padding(top = 10.dp),
        )
        // Each view starts at its own top.
        key(state.view) {
            Column(
                modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (state.view) {
                    TimingView.GRAPH -> GraphCards(state, onEvent)
                    TimingView.NUMBERS -> NumberCards(state)
                }
                TimingNote(stringResource(R.string.httpstopwatch_details_left_out))
            }
        }
    }
}

@Composable
private fun NothingKept(
    @StringRes message: Int,
    detail: String? = null,
) {
    Text(
        text = listOfNotNull(stringResource(message), detail).joinToString("\n"),
        style = StopwatchType.bodySmallMedium,
        color = StopwatchColors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
    )
}

@Composable
private fun GraphCards(
    state: CallDetailsUiState,
    onEvent: (CallDetailsUiEvent) -> Unit,
) {
    state.call?.let { call ->
        CallGraphCard(call) {
            if (state.canRepeat) {
                CallAgainButton(
                    isCalling = state.isCallingAgain,
                    isEnabled = !state.isBusy,
                    onClick = { onEvent(CallDetailsUiEvent.CallAgainTapped) },
                )
            }
        }
        if (state.runningTogether.isNotEmpty()) RunningTogetherCard(calls = state.runningTogether, shown = call)
    }
    GraphLegend()
    state.summary?.let { summary ->
        SummaryGraphCard(title = R.string.httpstopwatch_details_summary_title, summary = summary) {
            if (state.canRepeat) {
                CallMoreButton(
                    extraCall = state.extraCall,
                    isEnabled = !state.isBusy,
                    onClick = { onEvent(CallDetailsUiEvent.CallMoreTapped) },
                )
            }
        }
    }
    state.allApisSummary?.let { SummaryGraphCard(title = R.string.httpstopwatch_details_all_title, summary = it) }
    if (state.totalsByApi.isNotEmpty()) TotalsGraphCard(state.totalsByApi)
}

@Composable
internal fun ShareButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
        modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(StopwatchColors.backFill)
            .border(1.dp, StopwatchColors.backBorder, CircleShape)
            .singleClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.httpstopwatch_ic_share),
            contentDescription = stringResource(R.string.httpstopwatch_share_title),
            modifier = Modifier.size(18.dp),
        )
    }
}

private fun Context.copySensitive(text: String) {
    val clip = ClipData.newPlainText("HTTP Stopwatch", text)
    // A command or a body can hold a login token: this keeps it out of the clipboard preview.
    clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
    // Android 13 and later show their own message.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(this, R.string.httpstopwatch_share_curl_copied, Toast.LENGTH_SHORT).show()
    }
}

private fun Context.shareText(text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(send, null))
}

@Preview(widthDp = 360, heightDp = 780)
@Composable
private fun CallDetailsContentPreview() {
    StopwatchTheme {
        CallDetailsContent(
            state =
            CallDetailsUiState(
                view = TimingView.NUMBERS,
                call =
                CallTiming(
                    id = 1,
                    startedAtMillis = 0,
                    api = "POST /v1/home",
                    httpStatus = 200,
                    error = null,
                    hadTokenRefresh = false,
                    connection = "h2, TLSv1.3",
                    url = "",
                    steps = StepTimes(beforeRequest = 6.0, afterAnswer = 9.4, total = 612.4),
                ),
                lines =
                listOf(
                    TimingLine("Started at", "14:02:11.482"),
                    TimingLine("HTTP status", "200"),
                    TimingLine("Total time", "612.4 ms"),
                    TimingLine("Connection time", "155.0 ms  (new connection)", depth = 1),
                    TimingLine("DNS lookup", "21.0 ms", depth = 2),
                ),
                summary =
                ApiSummary(
                    countedCalls = 12,
                    newConnections = 3,
                    steps = TimingStep.entries.map { StepStats(step = it, average = 501.2, min = 388.0, max = 1_204.6) },
                    median = 455.0,
                    ninetyPercentUnder = 980.0,
                ),
                totalsByApi =
                listOf(
                    ApiTotalStats(
                        api = "POST /v1/home",
                        countedCalls = 12,
                        total = StepStats(step = TimingStep.TOTAL, average = 501.2, min = 388.0, max = 1_204.6),
                    ),
                ),
            ),
            onEvent = {},
            onBack = {},
        )
    }
}

internal const val PLAIN_DEPTH = 2
