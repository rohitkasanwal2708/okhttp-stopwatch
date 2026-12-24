package io.github.rohitkasanwal2708.stopwatch.internal.ui

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.style.TextOverflow
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.SearchField
import io.github.rohitkasanwal2708.stopwatch.R
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiCallTiming
import io.github.rohitkasanwal2708.stopwatch.internal.model.ApiTimingSteps
import io.github.rohitkasanwal2708.stopwatch.internal.report.formatMillis
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.ActionSpinner
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.ApiFilterSheet
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.BackHeader
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.CloseConnectionSheet
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.ExportSheet
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.LocalSlowCallMillis
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.QuickFilterRow
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.apiCallNotes
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.isFailed
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.singleClickable
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerColors
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerTheme
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerType
import kotlinx.coroutines.launch

/** The last API calls, newest first, and the buttons that close the connection and clear the list. */
@Composable
internal fun ApiTimingsScreen(
    viewModel: ApiTimingsViewModel,
    onNavigateToDetails: (callId: Long) -> Unit,
    onNavigateBack: () -> Unit,
    tabs: @Composable () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ApiTimingsUiEffect.OpenDetails -> onNavigateToDetails(effect.callId)
                ApiTimingsUiEffect.ShowConnectionClosed ->
                    Toast.makeText(context, R.string.httpstopwatch_list_closed, Toast.LENGTH_SHORT).show()
                ApiTimingsUiEffect.ShowConnectionStillOpen ->
                    Toast.makeText(context, R.string.httpstopwatch_list_not_closed, Toast.LENGTH_SHORT).show()
                is ApiTimingsUiEffect.ShareFile -> context.shareFile(effect.file)
            }
        }
    }

    ApiTimingsContent(state = state, onEvent = viewModel::onEvent, onBack = onNavigateBack, tabs = tabs)

    state.repeatableApis?.let { apis -> CloseConnectionSheet(apis = apis, onEvent = viewModel::onEvent) }
    if (state.isFilterOpen) ApiFilterSheet(apis = state.apis, onEvent = viewModel::onEvent)
    if (state.isExportOpen) ExportSheet(calls = viewModel.keptCalls, onEvent = viewModel::onEvent)
}

@Composable
internal fun ApiTimingsContent(
    state: ApiTimingsUiState,
    onEvent: (ApiTimingsUiEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    tabs: @Composable () -> Unit = {},
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val ids = remember(state.calls) { state.calls.map { it.id } }
    val currentIds by rememberUpdatedState(ids)
    val newCalls = remember { NewCalls() }
    var unseenCalls by remember { mutableIntStateOf(0) }
    val isAtTop by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    // Keyed rows hold their place when calls land above them. At the top the list follows the new
    // call; scrolled away it stays where the tester is reading and only counts what arrived.
    LaunchedEffect(ids) {
        val firstVisible = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? Long
        val list = Triple(state.filter, state.sort, state.quick)
        val update = newCalls.onRows(list, ids, firstVisible, listState.firstVisibleItemIndex)
        if (update.scrollsToTop) listState.scrollToItem(0)
        unseenCalls = update.unseen
    }
    LaunchedEffect(isAtTop) {
        if (isAtTop) {
            newCalls.onReachedTop(currentIds)
            unseenCalls = 0
        }
    }
    Column(
        modifier =
        modifier
            .fillMaxSize()
            .background(ProfilerColors.page)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = PAGE_INSET),
    ) {
        Box {
            BackHeader(
                title = stringResource(R.string.httpstopwatch_list_title),
                titleStyle = ProfilerType.heading5Medium,
                topGap = HEADER_TOP_GAP,
                onBack = onBack,
            )
            // Shares every kept call as one file; there is nothing to share before the first call.
            if (state.apis.isNotEmpty()) {
                ShareButton(onClick = { onEvent(ApiTimingsUiEvent.ShareTapped) }, modifier = Modifier.align(Alignment.BottomEnd))
            }
        }
        tabs()
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = if (state.apis.size > 1) 2.dp else 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Closing needs the client itself, so it is offered only after HttpStopwatch.attach(client).
            if (state.canCloseConnections) {
                ActionPill(
                    label = R.string.httpstopwatch_list_close,
                    fill = ProfilerColors.primary,
                    labelColor = ProfilerColors.surface,
                    isLoading = state.isWorking,
                    onClick = { onEvent(ApiTimingsUiEvent.CloseConnectionTapped) },
                    modifier = Modifier.weight(1f),
                )
            }
            ActionPill(
                label = R.string.httpstopwatch_list_clear,
                fill = ProfilerColors.primaryLight,
                labelColor = ProfilerColors.primary,
                isLoading = false,
                onClick = { onEvent(ApiTimingsUiEvent.ClearTapped) },
                modifier = Modifier.weight(1f),
            )
        }
        if (state.apis.size > 1) {
            FilterRow(filter = state.filter, calls = state.calls.size, onClick = { onEvent(ApiTimingsUiEvent.FilterTapped) })
        }
        if (state.apis.isNotEmpty()) {
            SearchField(
                text = state.query,
                hint = stringResource(R.string.httpstopwatch_list_search),
                onChange = { onEvent(ApiTimingsUiEvent.SearchChanged(it)) },
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        if (state.allCalls > 0) QuickFilterRow(state = state, onEvent = onEvent, modifier = Modifier.padding(bottom = 12.dp))
        if (state.running.isNotEmpty()) {
            Text(
                text = pluralStringResource(R.plurals.httpstopwatch_list_running, state.running.size, state.running.size, state.running.first().api),
                style = ProfilerType.labelSmallMedium,
                color = ProfilerColors.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            )
        }
        if (state.calls.isEmpty()) {
            Text(
                text =
                stringResource(
                    when {
                        state.allCalls > 0 -> R.string.httpstopwatch_list_empty_quick
                        state.query.isNotBlank() -> R.string.httpstopwatch_list_empty_search
                        else -> R.string.httpstopwatch_list_empty
                    },
                ),
                style = ProfilerType.bodySmallMedium,
                color = ProfilerColors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
            )
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.calls, key = { it.id }) { call ->
                    ApiCallRow(call = call, onClick = { onEvent(ApiTimingsUiEvent.CallTapped(call.id)) })
                }
            }
            if (unseenCalls > 0) {
                NewCallsChip(
                    count = unseenCalls,
                    onClick = { scope.launch { listState.animateScrollToItem(0) } },
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
                )
            }
        }
    }
}

/** Calls that arrived while the list was scrolled away from its top; a tap goes there. */
@Composable
private fun NewCallsChip(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier =
        modifier
            .shadow(elevation = 3.dp, shape = shape, ambientColor = ProfilerColors.backShadow, spotColor = ProfilerColors.backShadow)
            .heightIn(min = 32.dp)
            .clip(shape)
            .background(ProfilerColors.primary)
            .singleClickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = pluralStringResource(R.plurals.httpstopwatch_list_new_calls, count, count),
            style = ProfilerType.labelSmallBold,
            color = ProfilerColors.surface,
        )
    }
}

/** What the list shows and how many calls that is; a tap picks another API. */
@Composable
private fun FilterRow(
    filter: String?,
    calls: Int,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().singleClickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = filter ?: stringResource(R.string.httpstopwatch_list_filter_all),
            style = ProfilerType.bodySmallSemiBold,
            color = ProfilerColors.accent,
        )
        Image(
            painter = painterResource(R.drawable.httpstopwatch_ic_chevron),
            contentDescription = stringResource(R.string.httpstopwatch_list_filter_title),
            colorFilter = ColorFilter.tint(ProfilerColors.accent),
            modifier = Modifier.padding(start = 6.dp).size(12.dp).rotate(QUARTER_TURN),
        )
        Text(
            text = stringResource(R.string.httpstopwatch_list_filter_calls, calls),
            style = ProfilerType.labelSmallMedium,
            color = ProfilerColors.textSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Method, path and total time over the status, the start time and what was special about the call. */
@Composable
private fun ApiCallRow(
    call: ApiCallTiming,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier =
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ProfilerColors.surface)
            .border(1.dp, ProfilerColors.cardBorder, shape)
            .singleClickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = call.api,
                style = ProfilerType.bodySmallSemiBold,
                color = ProfilerColors.title,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatMillis(call.steps.total),
                style = ProfilerType.bodySmallSemiBold,
                color = if (call.isSlow(LocalSlowCallMillis.current)) ProfilerColors.error else ProfilerColors.accent,
            )
        }
        Text(
            text = apiCallNotes(call),
            style = ProfilerType.labelSmallMedium,
            color = if (call.isFailed) ProfilerColors.error else ProfilerColors.textSecondary,
        )
    }
}

@Composable
private fun ActionPill(
    @StringRes label: Int,
    fill: Color,
    labelColor: Color,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
        modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(fill)
            .singleClickable(enabled = !isLoading, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Laid out but invisible while loading, so the pill keeps its size.
        Text(
            text = stringResource(label),
            style = ProfilerType.buttonSmallSemiBold,
            color = labelColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.alpha(if (isLoading) 0f else 1f),
        )
        if (isLoading) ActionSpinner()
    }
}

@Preview(widthDp = 360, heightDp = 780)
@Composable
private fun ApiTimingsContentPreview() {
    val reused = ApiTimingSteps(send = 0.6, wait = 421.0, download = 2.1, beforeRequest = 6.0, afterAnswer = 9.4, total = 440.1)
    val call =
        ApiCallTiming(
            id = 1,
            startedAtMillis = 0,
            api = "POST /v1/home",
            httpStatus = 200,
            error = null,
            hadTokenRefresh = false,
            connection = "h2, TLSv1.3",
            url = "",
            steps = reused,
        )
    ProfilerTheme {
        ApiTimingsContent(
            state =
            ApiTimingsUiState(
                canCloseConnections = true,
                allCalls = 3,
                failedCalls = 1,
                calls =
                listOf(
                    call,
                    call.copy(id = 2, api = "GET /v1/wallet", steps = reused.copy(dns = 21.0, connect = 60.0, tls = 74.0, total = 612.0)),
                    call.copy(id = 3, api = "GET /v1/rewards", httpStatus = null, error = "UnknownHostException"),
                ),
            ),
            onEvent = {},
            onBack = {},
        )
    }
}

private val PAGE_INSET = 16.dp
private val HEADER_TOP_GAP = 10.dp
private const val QUARTER_TURN = 90f
