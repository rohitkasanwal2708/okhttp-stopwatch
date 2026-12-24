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
import io.github.rohitkasanwal2708.stopwatch.internal.Profiler
import io.github.rohitkasanwal2708.stopwatch.internal.ProfilerRepository
import io.github.rohitkasanwal2708.stopwatch.internal.ui.components.LocalSlowCallMillis
import io.github.rohitkasanwal2708.stopwatch.internal.ui.theme.ProfilerTheme

/** The profiler's one window: its pages, and the details of the call that was tapped. */
internal class HttpStopwatchActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The page is always light, so the system bars get dark icons whatever the phone's theme.
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        super.onCreate(savedInstanceState)
        setContent {
            ProfilerTheme {
                CompositionLocalProvider(LocalSlowCallMillis provides Profiler.repository.slowCallMillis) {
                    ProfilerScreens(onClose = ::finish)
                }
            }
        }
    }
}

@Composable
private fun ProfilerScreens(onClose: () -> Unit) {
    val factory = remember { ProfilerViewModelFactory(Profiler.repository) }
    var openCallId by rememberSaveable { mutableStateOf<Long?>(null) }
    // Kept while the details are open, so Back returns to the page the call was opened from.
    var tab by rememberSaveable { mutableStateOf(ProfilerTab.CALLS) }
    val pages = rememberSaveableStateHolder()
    val callId = openCallId
    if (callId != null) {
        val details: ApiTimingDetailsViewModel = viewModel(factory = factory)
        val close = {
            details.onEvent(ApiTimingDetailsUiEvent.ScreenClosed)
            openCallId = null
        }
        BackHandler(onBack = close)
        ApiTimingDetailsScreen(viewModel = details, callId = callId, onNavigateBack = close)
        return
    }
    val tabs = @Composable { ProfilerTabs(selected = tab, onSelected = { tab = it }) }
    // Each page keeps its place (how far the list is scrolled, which group the timeline shows)
    // while another page or a call's details is on screen.
    pages.SaveableStateProvider(tab.name) {
        when (tab) {
            ProfilerTab.CALLS ->
                ApiTimingsScreen(
                    viewModel = viewModel(factory = factory),
                    onNavigateToDetails = { openCallId = it },
                    onNavigateBack = onClose,
                    tabs = tabs,
                )
            ProfilerTab.TIMELINE ->
                TimelineScreen(
                    repository = Profiler.repository,
                    marks = Profiler.marks::all,
                    tabs = tabs,
                    onOpenCall = { openCallId = it },
                    onNavigateBack = onClose,
                )
            ProfilerTab.INSIGHTS -> InsightsScreen(repository = Profiler.repository, tabs = tabs, onNavigateBack = onClose)
            ProfilerTab.COMPARE -> CompareScreen(repository = Profiler.repository, store = Profiler.baseline, tabs = tabs, onNavigateBack = onClose)
        }
    }
}

private class ProfilerViewModelFactory(private val repository: ProfilerRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        when (modelClass) {
            ApiTimingsViewModel::class.java -> ApiTimingsViewModel(repository)
            else -> ApiTimingDetailsViewModel(repository)
        } as T
}
