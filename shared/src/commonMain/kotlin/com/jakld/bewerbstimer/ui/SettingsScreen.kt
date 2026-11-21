package com.jakld.bewerbstimer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jakld.bewerbstimer.AppGraph
import com.jakld.bewerbstimer.timer.PrerollSync
import com.jakld.bewerbstimer.ui.components.BackButton
import com.jakld.bewerbstimer.ui.components.BatteryCard
import com.jakld.bewerbstimer.ui.components.HeaderBar
import com.jakld.bewerbstimer.ui.components.HistoryCard
import com.jakld.bewerbstimer.ui.components.StartSignalToggle
import com.jakld.bewerbstimer.ui.components.ThemeSelector
import com.jakld.bewerbstimer.ui.theme.LocalAppColors

@Composable
fun SettingsScreen(graph: AppGraph, onBack: () -> Unit, onOpenHistory: () -> Unit) {
    val settings = graph.settings
    val startSignal by settings.startSignal.collectAsState()
    val themeMode by settings.themeMode.collectAsState()
    val history by graph.history.entries.collectAsState()
    val timerState by graph.timer.state.collectAsState()
    val colors = LocalAppColors.current

    // The ESP copy is authoritative: if a push definitively failed, snap the
    // toggle back to the last ESP-confirmed value instead of showing a state
    // the device never acknowledged.
    LaunchedEffect(timerState.prerollSync, timerState.espPreroll, startSignal) {
        val esp = timerState.espPreroll
        if (timerState.prerollSync == PrerollSync.Failed && esp != null && startSignal != esp) {
            settings.setStartSignal(esp)
        }
    }

    Column(Modifier.fillMaxSize().background(colors.bg).edgeSwipeBack(onBack)) {
        HeaderBar(horizontalPadding = 12.dp, bottomPadding = 8.dp) {
            BackButton(onBack)
            BasicText("Einstellungen", style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = colors.ink))
            Box(Modifier.widthIn(min = 88.dp))
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            HistoryCard(count = history.size, onClick = onOpenHistory)
            StartSignalToggle(value = startSignal, onChange = settings::setStartSignal, sync = timerState.prerollSync)
            BatteryCard(connection = timerState.connection, batteryMv = timerState.batteryMv)
            ThemeSelector(mode = themeMode, onChange = settings::setThemeMode)
        }
    }
}
