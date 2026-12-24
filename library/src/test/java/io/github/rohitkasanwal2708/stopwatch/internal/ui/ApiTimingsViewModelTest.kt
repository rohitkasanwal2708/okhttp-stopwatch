package io.github.rohitkasanwal2708.stopwatch.internal.ui

import app.cash.turbine.test
import io.github.rohitkasanwal2708.stopwatch.internal.model.RepeatableApi
import io.github.rohitkasanwal2708.stopwatch.internal.model.RunningCall
import io.github.rohitkasanwal2708.stopwatch.testutils.FakeProfilerRepository
import io.github.rohitkasanwal2708.stopwatch.testutils.MainDispatcherRule
import io.github.rohitkasanwal2708.stopwatch.testutils.apiCall
import io.github.rohitkasanwal2708.stopwatch.testutils.apiSteps
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class ApiTimingsViewModelTest {
    @get:Rule
    internal val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeProfilerRepository()
    private val viewModel by lazy { ApiTimingsViewModel(repository) }
    private val home = RepeatableApi(api = "GET /v1/home", isLast = true)
    private val wallet = RepeatableApi(api = "GET /v1/wallet", isLast = false)

    @Test
    fun `opening the screen shows the kept calls and calls no api`() =
        runTest {
            repository.calls.value = listOf(apiCall(id = 1))
            assertThat(viewModel.uiState.value.calls.map { it.id }).containsExactly(1L)
            repository.calls.value = listOf(apiCall(id = 2), apiCall(id = 1))
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.calls.map { it.id }).containsExactly(2L, 1L).inOrder()
            assertThat(repository.actions).isEmpty()
        }

    @Test
    fun `close connection is offered only when a client was attached`() =
        runTest {
            repository.canCloseConnections = false
            assertThat(viewModel.uiState.value.canCloseConnections).isFalse()
            // A client attached later shows up with the next call.
            repository.canCloseConnections = true
            repository.calls.value = listOf(apiCall(id = 1))
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.canCloseConnections).isTrue()
        }

    @Test
    fun `a row opens its details`() =
        runTest {
            viewModel.effects.test {
                viewModel.onEvent(ApiTimingsUiEvent.CallTapped(callId = 5))
                assertThat(awaitItem()).isEqualTo(ApiTimingsUiEffect.OpenDetails(callId = 5))
            }
        }

    @Test
    fun `the list can be put slowest first and back, and equal calls stay newest first`() =
        runTest {
            repository.calls.value =
                listOf(
                    apiCall(id = 4, steps = apiSteps(total = 300.0)),
                    apiCall(id = 3, steps = apiSteps(total = 900.0)),
                    apiCall(id = 2, steps = apiSteps(total = 300.0)),
                    apiCall(id = 1, steps = apiSteps(total = 1_500.0)),
                )
            viewModel.onEvent(ApiTimingsUiEvent.SortTapped)
            assertThat(viewModel.uiState.value.sort).isEqualTo(CallSort.SLOWEST)
            assertThat(viewModel.uiState.value.calls.map { it.id }).containsExactly(1L, 3L, 4L, 2L).inOrder()
            // A call that arrives is sorted in.
            repository.calls.value = listOf(apiCall(id = 5, steps = apiSteps(total = 1_000.0))) + repository.calls.value
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.calls.map { it.id }).containsExactly(1L, 5L, 3L, 4L, 2L).inOrder()
            viewModel.onEvent(ApiTimingsUiEvent.SortTapped)
            assertThat(viewModel.uiState.value.calls.map { it.id }).containsExactly(5L, 4L, 3L, 2L, 1L).inOrder()
        }

    @Test
    fun `slow only and failed only leave those calls, and a second tap shows all again`() =
        runTest {
            repository.slowCallMillis = 800
            repository.calls.value =
                listOf(
                    apiCall(id = 4, steps = apiSteps(total = 799.0)),
                    apiCall(id = 3, steps = apiSteps(total = 800.0)),
                    apiCall(id = 2, httpStatus = 500),
                    apiCall(id = 1, httpStatus = null, error = "IOException", steps = apiSteps(total = 10_000.0)),
                )
            val all = viewModel.uiState.value
            assertThat(all.slowMillis).isEqualTo(800)
            assertThat(all.allCalls).isEqualTo(4)
            assertThat(all.slowCalls).isEqualTo(2)
            assertThat(all.failedCalls).isEqualTo(2)

            viewModel.onEvent(ApiTimingsUiEvent.QuickFilterTapped(QuickFilter.SLOW))
            assertThat(viewModel.uiState.value.calls.map { it.id }).containsExactly(3L, 1L).inOrder()
            viewModel.onEvent(ApiTimingsUiEvent.QuickFilterTapped(QuickFilter.FAILED))
            assertThat(viewModel.uiState.value.quick).isEqualTo(QuickFilter.FAILED)
            assertThat(viewModel.uiState.value.calls.map { it.id }).containsExactly(2L, 1L).inOrder()
            viewModel.onEvent(ApiTimingsUiEvent.QuickFilterTapped(QuickFilter.FAILED))
            assertThat(viewModel.uiState.value.quick).isNull()
            assertThat(viewModel.uiState.value.calls).hasSize(4)
        }

    @Test
    fun `the quick filter counts only the calls of the picked api and survives an empty result`() =
        runTest {
            repository.calls.value =
                listOf(
                    apiCall(id = 3, api = "GET /v1/home", steps = apiSteps(total = 2_000.0)),
                    apiCall(id = 2, api = "GET /v1/wallet"),
                    apiCall(id = 1, api = "GET /v1/wallet", httpStatus = 404),
                )
            viewModel.onEvent(ApiTimingsUiEvent.FilterPicked("GET /v1/wallet"))
            viewModel.onEvent(ApiTimingsUiEvent.QuickFilterTapped(QuickFilter.SLOW))
            val state = viewModel.uiState.value
            assertThat(state.calls).isEmpty()
            assertThat(state.allCalls).isEqualTo(2)
            assertThat(state.slowCalls).isEqualTo(0)
            assertThat(state.failedCalls).isEqualTo(1)
            assertThat(state.quick).isEqualTo(QuickFilter.SLOW)
        }

    @Test
    fun `calling an api again drops the order and the quick filter that could hide the new call`() =
        runTest {
            repository.apis = listOf(home)
            repository.calls.value = listOf(apiCall(id = 1, api = home.api, httpStatus = 500))
            viewModel.onEvent(ApiTimingsUiEvent.SortTapped)
            viewModel.onEvent(ApiTimingsUiEvent.QuickFilterTapped(QuickFilter.FAILED))
            viewModel.onEvent(ApiTimingsUiEvent.RepeatTapped(home))
            assertThat(viewModel.uiState.value.sort).isEqualTo(CallSort.NEWEST)
            assertThat(viewModel.uiState.value.quick).isNull()
            advanceUntilIdle()
        }

    @Test
    fun `the search box narrows the list by api, url, status or error, and running calls are shown`() =
        runTest {
            repository.calls.value =
                listOf(apiCall(id = 3, api = "GET /v1/home"), apiCall(id = 2, httpStatus = 503), apiCall(id = 1, httpStatus = null, error = "timeout"))
            advanceUntilIdle()
            viewModel.onEvent(ApiTimingsUiEvent.SearchChanged("HOME"))
            assertThat(viewModel.uiState.value.calls.map { it.id }).containsExactly(3L)
            viewModel.onEvent(ApiTimingsUiEvent.SearchChanged("503"))
            assertThat(viewModel.uiState.value.calls.map { it.id }).containsExactly(2L)
            viewModel.onEvent(ApiTimingsUiEvent.SearchChanged(" timeout "))
            assertThat(viewModel.uiState.value.calls.map { it.id }).containsExactly(1L)
            assertThat(viewModel.uiState.value.failedCalls).isEqualTo(1)
            viewModel.onEvent(ApiTimingsUiEvent.SearchChanged("nothing"))
            assertThat(viewModel.uiState.value.calls).isEmpty()
            // Still offered while nothing matches, so the search can be changed.
            assertThat(viewModel.uiState.value.apis).isNotEmpty()
            viewModel.onEvent(ApiTimingsUiEvent.SearchChanged(""))
            assertThat(viewModel.uiState.value.calls).hasSize(3)

            repository.running.value = listOf(RunningCall(id = 9, startedAtMillis = 9, api = "GET /v1/slow", url = "https://host/v1/slow"))
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.running.single().api).isEqualTo("GET /v1/slow")
        }

    @Test
    fun `sharing as har hands over every kept call, whatever the list is filtered to`() =
        runTest {
            repository.calls.value = listOf(apiCall(id = 2, api = "GET /v1/home"), apiCall(id = 1))
            viewModel.onEvent(ApiTimingsUiEvent.FilterPicked("GET /v1/home"))
            viewModel.effects.test {
                viewModel.onEvent(ApiTimingsUiEvent.ShareTapped)
                assertThat(viewModel.uiState.value.isExportOpen).isTrue()
                assertThat(viewModel.keptCalls).isEqualTo(2)
                viewModel.onEvent(ApiTimingsUiEvent.ExportHarTapped)
                assertThat(viewModel.uiState.value.isExportOpen).isFalse()
                assertThat(awaitItem()).isEqualTo(ApiTimingsUiEffect.ShareFile(SharedFile(extension = "har", text = "har of [2, 1]")))
                viewModel.onEvent(ApiTimingsUiEvent.ShareTapped)
                viewModel.onEvent(ApiTimingsUiEvent.SheetDismissed)
                assertThat(viewModel.uiState.value.isExportOpen).isFalse()
            }
        }

    @Test
    fun `sharing as csv hands over one row per kept call`() =
        runTest {
            repository.calls.value = listOf(apiCall(id = 2, api = "GET /v1/home"), apiCall(id = 1))
            viewModel.effects.test {
                viewModel.onEvent(ApiTimingsUiEvent.ShareTapped)
                viewModel.onEvent(ApiTimingsUiEvent.ExportCsvTapped)
                assertThat(viewModel.uiState.value.isExportOpen).isFalse()
                val file = (awaitItem() as ApiTimingsUiEffect.ShareFile).file
                assertThat(file.extension).isEqualTo("csv")
                assertThat(file.text.trim().lines()).hasSize(3)
            }
        }

    @Test
    fun `clear empties the list`() =
        runTest {
            repository.calls.value = listOf(apiCall())
            viewModel.onEvent(ApiTimingsUiEvent.ClearTapped)
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.calls).isEmpty()
        }

    @Test
    fun `picking an api closes the connection first and then calls it`() =
        runTest {
            repository.apis = listOf(home, wallet)
            viewModel.onEvent(ApiTimingsUiEvent.CloseConnectionTapped)
            assertThat(viewModel.uiState.value.repeatableApis).containsExactly(home, wallet).inOrder()
            viewModel.onEvent(ApiTimingsUiEvent.RepeatTapped(home))
            assertThat(viewModel.uiState.value.repeatableApis).isNull()
            assertThat(viewModel.uiState.value.isWorking).isTrue()
            advanceUntilIdle()
            assertThat(repository.actions).containsExactly("close", "GET /v1/home").inOrder()
            assertThat(viewModel.uiState.value.isWorking).isFalse()
        }

    @Test
    fun `only close calls nothing and says it is closed`() =
        runTest {
            viewModel.effects.test {
                viewModel.onEvent(ApiTimingsUiEvent.OnlyCloseTapped)
                assertThat(awaitItem()).isEqualTo(ApiTimingsUiEffect.ShowConnectionClosed)
            }
            assertThat(repository.actions).containsExactly("close")
        }

    @Test
    fun `a connection that stays open is reported and the api is still called`() =
        runTest {
            repository.closes = false
            viewModel.effects.test {
                viewModel.onEvent(ApiTimingsUiEvent.RepeatTapped(home))
                assertThat(awaitItem()).isEqualTo(ApiTimingsUiEffect.ShowConnectionStillOpen)
            }
            assertThat(repository.actions).containsExactly("close", "GET /v1/home").inOrder()
        }

    @Test
    fun `a second close is ignored while the first one runs`() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            repository.closeGate = gate
            viewModel.onEvent(ApiTimingsUiEvent.RepeatTapped(home))
            advanceUntilIdle()
            viewModel.onEvent(ApiTimingsUiEvent.OnlyCloseTapped)
            gate.complete(Unit)
            advanceUntilIdle()
            assertThat(repository.actions).containsExactly("close", "GET /v1/home").inOrder()
        }

    @Test
    fun `dismissing takes the sheets down`() =
        runTest {
            viewModel.onEvent(ApiTimingsUiEvent.CloseConnectionTapped)
            viewModel.onEvent(ApiTimingsUiEvent.FilterTapped)
            viewModel.onEvent(ApiTimingsUiEvent.SheetDismissed)
            assertThat(viewModel.uiState.value.repeatableApis).isNull()
            assertThat(viewModel.uiState.value.isFilterOpen).isFalse()
        }

    @Test
    fun `the filter shows one api and goes when that api leaves the list`() =
        runTest {
            repository.calls.value = listOf(apiCall(id = 3, api = "POST /v1/home"), apiCall(id = 2), apiCall(id = 1))
            assertThat(viewModel.uiState.value.apis).containsExactly("GET /v1/wallet", "POST /v1/home").inOrder()
            viewModel.onEvent(ApiTimingsUiEvent.FilterTapped)
            assertThat(viewModel.uiState.value.isFilterOpen).isTrue()
            viewModel.onEvent(ApiTimingsUiEvent.FilterPicked("GET /v1/wallet"))
            assertThat(viewModel.uiState.value.isFilterOpen).isFalse()
            assertThat(viewModel.uiState.value.calls.map { it.id }).containsExactly(2L, 1L).inOrder()
            repository.calls.value = listOf(apiCall(id = 4, api = "POST /v1/home"))
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.filter).isNull()
            assertThat(viewModel.uiState.value.calls.map { it.id }).containsExactly(4L)
        }

    @Test
    fun `calling another api drops the filter so the new call is seen`() =
        runTest {
            repository.calls.value = listOf(apiCall(id = 2, api = "GET /v1/home"), apiCall(id = 1))
            viewModel.onEvent(ApiTimingsUiEvent.FilterPicked("GET /v1/wallet"))
            viewModel.onEvent(ApiTimingsUiEvent.OnlyCloseTapped)
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.filter).isEqualTo("GET /v1/wallet")
            viewModel.onEvent(ApiTimingsUiEvent.RepeatTapped(home))
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.filter).isNull()
        }
}
