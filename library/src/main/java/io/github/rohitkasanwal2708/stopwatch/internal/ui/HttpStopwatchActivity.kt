package io.github.rohitkasanwal2708.stopwatch.internal.ui

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.rohitkasanwal2708.stopwatch.internal.StopwatchCore
import io.github.rohitkasanwal2708.stopwatch.internal.StopwatchRepository
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.LocalSlowCallMillis
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.StopwatchTheme

/** The stopwatch's one window: its pages, and the details of the call that was tapped. */
internal class HttpStopwatchActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The page is light or dark with the phone, and the system bars' icons follow it.
        val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        super.onCreate(savedInstanceState)
        setContent {
            StopwatchTheme {
                // The one place the screens are handed what they read from.
                val repository = StopwatchCore.repository
                CompositionLocalProvider(LocalSlowCallMillis provides repository.slowCallMillis) {
                    StopwatchScreens(repository = repository, onClose = ::finish)
                }
            }
        }
    }
}

@Composable
private fun StopwatchScreens(
    repository: StopwatchRepository,
    onClose: () -> Unit,
) {
    val factory = remember(repository) { StopwatchViewModelFactory(repository) }
    var openCallId by rememberSaveable { mutableStateOf<Long?>(null) }
    // Kept while the details are open, so Back returns to the page the call was opened from.
    var tab by rememberSaveable { mutableStateOf(StopwatchTab.CALLS) }
    val pages = rememberSaveableStateHolder()
    val callId = openCallId
    if (callId != null) {
        val details: CallDetailsViewModel = viewModel(factory = factory)
        val close = {
            details.onEvent(CallDetailsUiEvent.ScreenClosed)
            openCallId = null
        }
        BackHandler(onBack = close)
        CallDetailsScreen(viewModel = details, callId = callId, onNavigateBack = close)
        return
    }
    val tabs = @Composable { StopwatchTabs(selected = tab, onSelected = { tab = it }) }
    // Each page keeps its place (how far the list is scrolled, which group the timeline shows)
    // while another page or a call's details is on screen.
    pages.SaveableStateProvider(tab.name) {
        when (tab) {
            StopwatchTab.CALLS ->
                CallsScreen(
                    viewModel = viewModel(factory = factory),
                    onNavigateToDetails = { openCallId = it },
                    onNavigateBack = onClose,
                    tabs = tabs,
                )
            StopwatchTab.TIMELINE ->
                TimelineScreen(
                    repository = repository,
                    tabs = tabs,
                    onOpenCall = { openCallId = it },
                    onNavigateBack = onClose,
                )
            StopwatchTab.INSIGHTS -> InsightsScreen(repository = repository, tabs = tabs, onNavigateBack = onClose)
            StopwatchTab.COMPARE -> CompareScreen(repository = repository, tabs = tabs, onNavigateBack = onClose)
        }
    }
}

private class StopwatchViewModelFactory(private val repository: StopwatchRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        when (modelClass) {
            CallsViewModel::class.java -> CallsViewModel(repository)
            else -> CallDetailsViewModel(repository)
        } as T
}
