package com.jakld.bewerbstimer.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.jakld.bewerbstimer.AppGraph
import com.jakld.bewerbstimer.PlatformBackHandler
import com.jakld.bewerbstimer.settings.ThemeMode
import com.jakld.bewerbstimer.ui.theme.BewerbsTimerTheme
import com.jakld.bewerbstimer.ui.theme.isDarkTheme

/** The app's screens, in navigation depth order. */
enum class Screen { Timer, Settings, History }

/**
 * Root composable. [onThemeApplied] lets the host follow the chosen theme
 * (system bar icons, window appearance).
 */
@Composable
fun App(
    graph: AppGraph = AppGraph.get(),
    onThemeApplied: (mode: ThemeMode, dark: Boolean) -> Unit = { _, _ -> },
) {
    val mode by graph.settings.themeMode.collectAsState()
    val dark = isDarkTheme(mode)
    LaunchedEffect(mode, dark) { onThemeApplied(mode, dark) }

    var screen by rememberSaveable { mutableStateOf(Screen.Timer) }
    val back = { screen = if (screen == Screen.History) Screen.Settings else Screen.Timer }
    PlatformBackHandler(enabled = screen != Screen.Timer, onBack = back)

    BewerbsTimerTheme(dark) {
        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                // Deeper screens slide in from the right, going back slides them out.
                if (targetState.ordinal > initialState.ordinal) {
                    slideInHorizontally { it } togetherWith slideOutHorizontally { -it / 3 }
                } else {
                    slideInHorizontally { -it / 3 } togetherWith slideOutHorizontally { it }
                }
            },
        ) { shown ->
            when (shown) {
                Screen.Timer -> TimerScreen(graph, onOpenSettings = { screen = Screen.Settings })
                Screen.Settings -> SettingsScreen(graph, onBack = back, onOpenHistory = { screen = Screen.History })
                Screen.History -> HistoryScreen(graph, onBack = back)
            }
        }
    }
}
