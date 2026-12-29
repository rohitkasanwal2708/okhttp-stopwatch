package io.github.rohitkasanwal2708.stopwatch.internal.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rohitkasanwal2708.stopwatch.internal.StopwatchRepository
import io.github.rohitkasanwal2708.stopwatch.internal.report.csvOf
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.isFailed
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class CallsViewModel(
    private val repository: StopwatchRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(CallsUiState().showing(filter = null))
    val uiState: StateFlow<CallsUiState> = _uiState.asStateFlow()

    private val _effects = Channel<CallsUiEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    /** How many calls an export holds: all that are kept, whatever the list is filtered to. */
    val keptCalls: Int
        get() = repository.calls.value.size

    init {
        viewModelScope.launch {
            repository.calls.collect { _uiState.update { it.showing(it.filter) } }
        }
        viewModelScope.launch {
            repository.running.collect { running -> _uiState.update { it.copy(running = running) } }
        }
    }

    fun onEvent(event: CallsUiEvent) {
        when (event) {
            is CallsUiEvent.CallTapped -> _effects.trySend(CallsUiEffect.OpenDetails(event.callId))
            CallsUiEvent.ClearTapped -> repository.clear()
            is CallsUiEvent.SearchChanged -> _uiState.update { it.showing(it.filter, query = event.text) }
            CallsUiEvent.FilterTapped -> _uiState.update { it.copy(isFilterOpen = true) }
            is CallsUiEvent.FilterPicked -> _uiState.update { it.showing(event.api).copy(isFilterOpen = false) }
            CallsUiEvent.SortTapped ->
                _uiState.update { it.showing(it.filter, sort = if (it.sort == CallSort.NEWEST) CallSort.SLOWEST else CallSort.NEWEST) }
            is CallsUiEvent.QuickFilterTapped ->
                _uiState.update { it.showing(it.filter, quick = event.filter.takeIf { tapped -> tapped != it.quick }) }
            CallsUiEvent.ShareTapped -> _uiState.update { it.copy(isExportOpen = true) }
            CallsUiEvent.ExportHarTapped -> {
                // The sheet closes at once; the file is read from the store in the background.
                _uiState.update { it.copy(isExportOpen = false) }
                viewModelScope.launch { share(SharedFile.har(repository.harOf(repository.calls.value))) }
            }
            CallsUiEvent.ExportCsvTapped -> share(SharedFile.csv(csvOf(repository.calls.value)))
            CallsUiEvent.CloseConnectionTapped ->
                _uiState.update { it.copy(repeatableApis = repository.repeatableApis()) }
            is CallsUiEvent.RepeatTapped -> closeAndCall(event.api.api)
            CallsUiEvent.OnlyCloseTapped -> closeAndCall(api = null)
            CallsUiEvent.SheetDismissed ->
                _uiState.update { it.copy(repeatableApis = null, isFilterOpen = false, isExportOpen = false) }
        }
    }

    private fun share(file: SharedFile) {
        _uiState.update { it.copy(isExportOpen = false) }
        _effects.trySend(CallsUiEffect.ShareFile(file))
    }

    private fun CallsUiState.showing(
        filter: String?,
        sort: CallSort = this.sort,
        quick: QuickFilter? = this.quick,
        query: String = this.query,
    ): CallsUiState {
        val all = repository.calls.value
        val apis = all.map { it.api }.distinct().sorted()
        // Gone from the list, as after "Clear list": show everything rather than nothing.
        val api = filter.takeIf { it in apis }
        val word = query.trim()
        val ofApi =
            all.filter { call ->
                (api == null || call.api == api) &&
                    (word.isEmpty() || listOf(call.api, call.url, call.httpStatus?.toString(), call.error).any { it?.contains(word, ignoreCase = true) == true })
            }
        val slowMillis = repository.slowCallMillis
        val slow = ofApi.filter { it.isSlow(slowMillis) }
        val failed = ofApi.filter { it.isFailed }
        val shown =
            when (quick) {
                QuickFilter.SLOW -> slow
                QuickFilter.FAILED -> failed
                null -> ofApi
            }
        return copy(
            // Stable, so calls that took the same time stay newest first.
            calls = if (sort == CallSort.SLOWEST) shown.sortedByDescending { it.steps.total } else shown,
            apis = apis,
            filter = api,
            query = query,
            canCloseConnections = repository.canCloseConnections,
            sort = sort,
            quick = quick,
            slowMillis = slowMillis,
            allCalls = ofApi.size,
            slowCalls = slow.size,
            failedCalls = failed.size,
        )
    }

    private fun closeAndCall(api: String?) {
        if (_uiState.value.isWorking) return
        _uiState.update {
            // The new call must be seen landing on top, so a filter on another API goes,
            // and so do the order and the quick filter that could hide it.
            val filter = it.filter.takeIf { filter -> api == null || api == filter }
            val shown = if (api == null) it.showing(filter) else it.showing(filter, sort = CallSort.NEWEST, quick = null, query = "")
            shown.copy(repeatableApis = null, isWorking = true)
        }
        viewModelScope.launch {
            val isClosed = repository.closeConnections()
            when {
                !isClosed -> _effects.send(CallsUiEffect.ShowConnectionStillOpen)
                api == null -> _effects.send(CallsUiEffect.ShowConnectionClosed)
            }
            // The answer needs no message: the call lands on top of the list.
            if (api != null) repository.repeat(api)
            _uiState.update { it.copy(isWorking = false) }
        }
    }
}
