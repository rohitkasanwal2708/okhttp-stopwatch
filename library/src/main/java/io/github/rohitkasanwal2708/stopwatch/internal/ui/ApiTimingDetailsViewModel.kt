package io.github.rohitkasanwal2708.stopwatch.internal.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.rohitkasanwal2708.stopwatch.internal.ProfilerRepository
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyNote
import io.github.rohitkasanwal2708.stopwatch.internal.report.curlOf
import io.github.rohitkasanwal2708.stopwatch.internal.report.runningWith
import io.github.rohitkasanwal2708.stopwatch.internal.report.shareTextOf
import io.github.rohitkasanwal2708.stopwatch.internal.report.summary
import io.github.rohitkasanwal2708.stopwatch.internal.report.toLines
import io.github.rohitkasanwal2708.stopwatch.internal.report.totalsByApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

internal class ApiTimingDetailsViewModel(
    private val repository: ProfilerRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ApiTimingDetailsUiState())
    val uiState: StateFlow<ApiTimingDetailsUiState> = _uiState.asStateFlow()

    private val _effects = Channel<ApiTimingDetailsUiEffect>(Channel.BUFFERED)
    val effects = _effects.receiveAsFlow()

    private var observeJob: Job? = null
    private var repeatJob: Job? = null
    private var openedCallId: Long? = null

    fun onEvent(event: ApiTimingDetailsUiEvent) {
        when (event) {
            is ApiTimingDetailsUiEvent.ScreenOpened -> onScreenOpened(event.callId)
            ApiTimingDetailsUiEvent.ScreenClosed -> onScreenClosed()
            is ApiTimingDetailsUiEvent.TabSelected -> _uiState.update { it.copy(tab = event.tab) }
            is ApiTimingDetailsUiEvent.ViewSelected -> _uiState.update { it.copy(view = event.view) }
            ApiTimingDetailsUiEvent.CallAgainTapped -> callAgain()
            ApiTimingDetailsUiEvent.CallMoreTapped -> callMore()
            ApiTimingDetailsUiEvent.ShareTapped -> openShareSheet()
            ApiTimingDetailsUiEvent.CopyCurlTapped -> copyCurl()
            ApiTimingDetailsUiEvent.ShareTextTapped -> shareText()
            ApiTimingDetailsUiEvent.ShareHarTapped -> shareHar()
            ApiTimingDetailsUiEvent.SheetDismissed -> _uiState.update { it.copy(shareOptions = null) }
        }
    }

    private fun onScreenOpened(callId: Long) {
        // The screen can come back, as after a rotation, while it already shows a newer call.
        if (openedCallId == callId) return
        openedCallId = callId
        observe(callId)
    }

    private fun onScreenClosed() {
        repeatJob?.cancel()
        observeJob?.cancel()
        openedCallId = null
        _uiState.value = ApiTimingDetailsUiState()
    }

    /** Sends the API once over the open connection, then shows the new call in place of the old one. */
    private fun callAgain() {
        val state = _uiState.value
        val api = state.call?.api ?: return
        if (!state.canRepeat || state.isBusy) return
        val kept = state.exchange.takeUnless { repository.canRepeat(api) }
        // Set before the launch, so a double tap cannot send the call twice.
        _uiState.update { it.copy(isCallingAgain = true) }
        repeatJob =
            viewModelScope.launch {
                val newestId = repository.calls.value.maxOfOrNull { it.id } ?: 0
                if (kept != null) repository.repeat(kept) else repository.repeat(api)
                // The call is recorded in the background, a moment after it ends.
                val newCall =
                    withTimeoutOrNull(RECORD_TIMEOUT_MS.milliseconds) {
                        repository.calls.mapNotNull { calls -> calls.find { it.api == api && it.id > newestId } }.first()
                    }
                newCall?.let { observe(it.id) }
                _uiState.update { it.copy(isCallingAgain = false) }
            }
    }

    /** One after the other, so the calls do not slow each other down. Leaving the screen stops it. */
    private fun callMore() {
        val api = _uiState.value.call?.api ?: return
        if (!_uiState.value.canRepeat || _uiState.value.isBusy) return
        val kept = _uiState.value.exchange.takeUnless { repository.canRepeat(api) }
        // Set before the launch, so a double tap cannot start a second round.
        _uiState.update { it.copy(extraCall = 1) }
        repeatJob =
            viewModelScope.launch {
                for (number in 1..EXTRA_CALLS) {
                    _uiState.update { it.copy(extraCall = number) }
                    if (kept != null) repository.repeat(kept) else repository.repeat(api)
                }
                _uiState.update { it.copy(extraCall = null) }
            }
    }

    private fun openShareSheet() {
        val call = _uiState.value.call ?: return
        val options =
            ShareOptions(
                hasRequest = _uiState.value.exchange != null,
                changesData = !call.api.startsWith("GET ") && !call.api.startsWith("HEAD ") && !repository.canRepeat(call.api),
            )
        _uiState.update { it.copy(shareOptions = options) }
    }

    private fun copyCurl() {
        val curl = _uiState.value.exchange?.let(::curlOf) ?: return
        _uiState.update { it.copy(shareOptions = null) }
        _effects.trySend(ApiTimingDetailsUiEffect.CopyCurl(curl))
    }

    private fun shareText() {
        val state = _uiState.value
        val call = state.call ?: return
        val summary = state.summary ?: return
        _uiState.update { it.copy(shareOptions = null) }
        _effects.trySend(ApiTimingDetailsUiEffect.ShareText(shareTextOf(call, summary)))
    }

    private fun shareHar() {
        val call = _uiState.value.call ?: return
        _uiState.update { it.copy(shareOptions = null) }
        viewModelScope.launch { _effects.trySend(ApiTimingDetailsUiEffect.ShareFile(SharedFile.har(repository.harOf(listOf(call))))) }
    }

    private fun observe(callId: Long) {
        observeJob?.cancel()
        observeJob =
            viewModelScope.launch {
                repository.calls.collect { calls ->
                    // Newer calls can push this one out of the saved list; the screen then keeps it.
                    val call = calls.find { it.id == callId } ?: _uiState.value.call ?: return@collect
                    val together = calls.runningWith(call)
                    val summary = calls.filter { it.api == call.api }.summary()
                    _uiState.update {
                        it.copy(
                            call = call,
                            lines = call.toLines(),
                            summary = summary,
                            allApisSummary = calls.summary(),
                            totalsByApi = calls.totalsByApi(),
                            runningTogether = together,
                            // From the app's last request to this API, or from what is kept of this call.
                            canRepeat =
                            repository.canRepeat(call.api) ||
                                it.exchange?.takeIf { kept -> kept.callId == call.id }?.let(repository::canRepeat) == true,
                        )
                    }
                    loadExchange(call.id)
                }
            }
    }

    /**
     * Reads what the call sent and got back. Again when the shown call changes, and while the
     * answer's body was still being read when it was stored.
     */
    private suspend fun loadExchange(callId: Long) {
        val shown = _uiState.value.exchange
        if (shown != null && shown.callId == callId && shown.responseBody.note != BodyNote.NOT_READ) return
        val exchange = repository.exchangeOf(callId)
        _uiState.update {
            if (it.call?.id != callId) return@update it
            // A call from before the app restarted can be sent again from what is kept of it.
            it.copy(exchange = exchange, canRepeat = it.canRepeat || exchange?.let(repository::canRepeat) == true)
        }
    }

    companion object {
        const val EXTRA_CALLS = 10
        private const val RECORD_TIMEOUT_MS = 2_000L
    }
}
