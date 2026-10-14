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

    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    PlatformBackHandler(enabled = settingsOpen) { settingsOpen = false }

    BewerbsTimerTheme(dark) {
        AnimatedContent(
            targetState = settingsOpen,
            transitionSpec = {
                if (targetState) {
                    slideInHorizontally { it } togetherWith slideOutHorizontally { -it / 3 }
                } else {
                    slideInHorizontally { -it / 3 } togetherWith slideOutHorizontally { it }
                }
            },
        ) { showSettings ->
            if (showSettings) {
                SettingsScreen(graph, onBack = { settingsOpen = false })
            } else {
                TimerScreen(graph, onOpenSettings = { settingsOpen = true })
            }
        }
    }
}
