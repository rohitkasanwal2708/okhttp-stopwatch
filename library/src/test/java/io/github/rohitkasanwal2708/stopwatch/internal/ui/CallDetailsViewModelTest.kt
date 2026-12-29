package io.github.rohitkasanwal2708.stopwatch.internal.ui

import app.cash.turbine.test
import io.github.rohitkasanwal2708.stopwatch.internal.model.RepeatableApi
import io.github.rohitkasanwal2708.stopwatch.internal.report.toLines
import io.github.rohitkasanwal2708.stopwatch.testutils.FakeStopwatchRepository
import io.github.rohitkasanwal2708.stopwatch.testutils.MainDispatcherRule
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyNote
import io.github.rohitkasanwal2708.stopwatch.internal.model.BodyText
import io.github.rohitkasanwal2708.stopwatch.testutils.apiCall
import io.github.rohitkasanwal2708.stopwatch.testutils.exchange
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class CallDetailsViewModelTest {
    @get:Rule
    internal val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeStopwatchRepository()
    private val viewModel = CallDetailsViewModel(repository)
    private val wallet = RepeatableApi(api = "GET /v1/wallet", isLast = true)

    @Test
    fun `shows the call, the numbers of its api and those of all apis`() =
        runTest {
            val call = apiCall(id = 2)
            repository.calls.value = listOf(call, apiCall(id = 1), apiCall(id = 3, api = "GET /v1/rewards"))
            viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId = 2))
            advanceUntilIdle()
            val state = viewModel.uiState.value
            assertThat(state.call).isEqualTo(call)
            assertThat(state.lines).isEqualTo(call.toLines())
            assertThat(state.summary?.countedCalls).isEqualTo(2)
            assertThat(state.allApisSummary?.countedCalls).isEqualTo(3)
            assertThat(state.totalsByApi.map { it.api }).containsExactly("GET /v1/wallet", "GET /v1/rewards")
        }

    @Test
    fun `keeps showing a call that newer ones pushed out of the list`() =
        runTest {
            repository.calls.value = listOf(apiCall(id = 2))
            viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId = 2))
            advanceUntilIdle()
            repository.calls.value = listOf(apiCall(id = 3))
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.call?.id).isEqualTo(2)
        }

    @Test
    fun `opens on the graph and keeps the chosen view when a new call arrives`() =
        runTest {
            repository.calls.value = listOf(apiCall(id = 2))
            viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId = 2))
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.view).isEqualTo(TimingView.GRAPH)
            viewModel.onEvent(CallDetailsUiEvent.ViewSelected(TimingView.NUMBERS))
            repository.calls.value = listOf(apiCall(id = 3), apiCall(id = 2))
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.view).isEqualTo(TimingView.NUMBERS)
            assertThat(viewModel.uiState.value.summary?.countedCalls).isEqualTo(2)
        }

    @Test
    fun `ten more calls run one after the other and a second tap adds none`() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            repository.apis = listOf(wallet)
            repository.repeatGate = gate
            repository.calls.value = listOf(apiCall(id = 2))
            viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId = 2))
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.canRepeat).isTrue()
            viewModel.onEvent(CallDetailsUiEvent.CallMoreTapped)
            viewModel.onEvent(CallDetailsUiEvent.CallMoreTapped)
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.extraCall).isEqualTo(1)
            assertThat(repository.actions).containsExactly("GET /v1/wallet")
            gate.complete(Unit)
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.extraCall).isNull()
            assertThat(repository.actions).hasSize(CallDetailsViewModel.EXTRA_CALLS)
        }

    @Test
    fun `an api that is not safe to repeat is never called again from here`() =
        runTest {
            repository.calls.value = listOf(apiCall(id = 2, api = "POST /v1/convert"))
            viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId = 2))
            advanceUntilIdle()
            viewModel.onEvent(CallDetailsUiEvent.CallAgainTapped)
            viewModel.onEvent(CallDetailsUiEvent.CallMoreTapped)
            viewModel.onEvent(CallDetailsUiEvent.ShareTapped)
            advanceUntilIdle()
            assertThat(repository.actions).isEmpty()
            assertThat(viewModel.uiState.value.canRepeat).isFalse()
            assertThat(viewModel.uiState.value.shareOptions)
                .isEqualTo(ShareOptions(hasRequest = false, changesData = true))
        }

    @Test
    fun `the share sheet knows a read from a change and whether the request is kept`() =
        runTest {
            repository.exchange = exchange(method = "POST")
            // A POST the app declared safe to repeat only reads.
            repository.apis = listOf(RepeatableApi(api = "POST /v1/home", isLast = true))
            repository.calls.value = listOf(apiCall(id = 2, api = "POST /v1/home"))
            viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId = 2))
            advanceUntilIdle()
            viewModel.onEvent(CallDetailsUiEvent.ShareTapped)
            assertThat(viewModel.uiState.value.shareOptions)
                .isEqualTo(ShareOptions(hasRequest = true, changesData = false))
        }

    @Test
    fun `the averages keep growing after the call itself left the list`() =
        runTest {
            repository.calls.value = listOf(apiCall(id = 2))
            viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId = 2))
            advanceUntilIdle()
            repository.calls.value = (3L..17L).map { apiCall(id = it) }
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.call?.id).isEqualTo(2)
            assertThat(viewModel.uiState.value.summary?.countedCalls).isEqualTo(15)
        }

    @Test
    fun `the request and answer of the shown call are read once, and a kept read can be sent again after a restart`() =
        runTest {
            repository.exchange = exchange()
            repository.canRepeatKept = true
            repository.calls.value = listOf(apiCall(id = 2))
            viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId = 2))
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.exchange).isEqualTo(exchange(callId = 2))
            // The app has not called this API since it started: only what is kept can be sent.
            assertThat(viewModel.uiState.value.canRepeat).isTrue()
            repository.calls.value = listOf(apiCall(id = 3, api = "GET /v1/rewards"), apiCall(id = 2))
            advanceUntilIdle()
            assertThat(repository.exchangeReads).isEqualTo(1)

            viewModel.onEvent(CallDetailsUiEvent.TabSelected(DetailsTab.RESPONSE))
            assertThat(viewModel.uiState.value.tab).isEqualTo(DetailsTab.RESPONSE)
            viewModel.onEvent(CallDetailsUiEvent.CallAgainTapped)
            advanceUntilIdle()
            assertThat(repository.actions).containsExactly("kept https://host/v1/wallet?page=2")
        }

    @Test
    fun `a body that was still being read is asked for again when the list changes`() =
        runTest {
            repository.exchange = exchange(responseBody = BodyText(null, BodyNote.NOT_READ))
            repository.calls.value = listOf(apiCall(id = 2))
            viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId = 2))
            advanceUntilIdle()
            repository.exchange = exchange()
            repository.calls.value = listOf(apiCall(id = 3, api = "GET /v1/rewards"), apiCall(id = 2))
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.exchange?.responseBody?.note).isEqualTo(BodyNote.COMPLETE)
        }

    @Test
    fun `sharing closes the sheet and hands over the curl command or the numbers`() =
        runTest {
            repository.exchange = exchange()
            repository.calls.value = listOf(apiCall(id = 2))
            viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId = 2))
            advanceUntilIdle()
            viewModel.effects.test {
                viewModel.onEvent(CallDetailsUiEvent.ShareTapped)
                assertThat(viewModel.uiState.value.shareOptions?.hasRequest).isTrue()
                assertThat(viewModel.uiState.value.shareOptions?.changesData).isFalse()
                viewModel.onEvent(CallDetailsUiEvent.CopyCurlTapped)
                assertThat(viewModel.uiState.value.shareOptions).isNull()
                val curl = (awaitItem() as CallDetailsUiEffect.CopyCurl).command
                assertThat(curl).startsWith("curl -X GET 'https://host/v1/wallet?page=2'")
                assertThat(curl).contains("-H 'Authorization: Bearer jwt-1'")
                viewModel.onEvent(CallDetailsUiEvent.ShareTapped)
                viewModel.onEvent(CallDetailsUiEvent.ShareTextTapped)
                val shared = awaitItem() as CallDetailsUiEffect.ShareText
                assertThat(shared.text).contains("GET /v1/wallet")
                assertThat(shared.text).doesNotContain("curl")
                viewModel.onEvent(CallDetailsUiEvent.ShareTapped)
                viewModel.onEvent(CallDetailsUiEvent.SheetDismissed)
                assertThat(viewModel.uiState.value.shareOptions).isNull()
            }
        }

    @Test
    fun `sharing as har hands over this one call`() =
        runTest {
            repository.calls.value = listOf(apiCall(id = 3), apiCall(id = 2))
            viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId = 2))
            advanceUntilIdle()
            viewModel.effects.test {
                viewModel.onEvent(CallDetailsUiEvent.ShareTapped)
                viewModel.onEvent(CallDetailsUiEvent.ShareHarTapped)
                assertThat(viewModel.uiState.value.shareOptions).isNull()
                assertThat(awaitItem()).isEqualTo(CallDetailsUiEffect.ShareFile(SharedFile(extension = "har", text = "har of [2]")))
            }
        }

    @Test
    fun `calling again keeps the connection and shows the new call`() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            repository.apis = listOf(wallet)
            repository.repeatGate = gate
            repository.answer = apiCall(id = 9)
            repository.calls.value = listOf(apiCall(id = 2))
            viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId = 2))
            advanceUntilIdle()
            viewModel.onEvent(CallDetailsUiEvent.CallAgainTapped)
            viewModel.onEvent(CallDetailsUiEvent.CallAgainTapped)
            viewModel.onEvent(CallDetailsUiEvent.CallMoreTapped)
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.isCallingAgain).isTrue()
            gate.complete(Unit)
            advanceUntilIdle()
            // No "close", and the taps while it ran sent nothing.
            assertThat(repository.actions).containsExactly("GET /v1/wallet")
            assertThat(viewModel.uiState.value.isCallingAgain).isFalse()
            assertThat(viewModel.uiState.value.call?.id).isEqualTo(9)
            // The screen coming back does not go back to the old call.
            viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId = 2))
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.call?.id).isEqualTo(9)
        }

    @Test
    fun `leaving the screen stops the extra calls and the next call opens clean`() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            repository.apis = listOf(wallet)
            repository.repeatGate = gate
            repository.calls.value = listOf(apiCall(id = 3, api = "GET /v1/rewards"), apiCall(id = 2))
            viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId = 2))
            advanceUntilIdle()
            viewModel.onEvent(CallDetailsUiEvent.CallMoreTapped)
            advanceUntilIdle()
            viewModel.onEvent(CallDetailsUiEvent.ScreenClosed)
            gate.complete(Unit)
            advanceUntilIdle()
            assertThat(repository.actions).containsExactly("GET /v1/wallet")
            assertThat(viewModel.uiState.value).isEqualTo(CallDetailsUiState())

            viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId = 3))
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.call?.api).isEqualTo("GET /v1/rewards")
            assertThat(viewModel.uiState.value.isBusy).isFalse()
        }

    @Test
    fun `an api the app has not called since it started has no call again`() =
        runTest {
            repository.calls.value = listOf(apiCall(id = 2))
            viewModel.onEvent(CallDetailsUiEvent.ScreenOpened(callId = 2))
            viewModel.onEvent(CallDetailsUiEvent.CallAgainTapped)
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.canRepeat).isFalse()
            assertThat(repository.actions).isEmpty()
        }
}
