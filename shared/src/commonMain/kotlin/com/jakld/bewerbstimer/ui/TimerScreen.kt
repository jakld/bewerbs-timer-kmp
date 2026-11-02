package com.jakld.bewerbstimer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.jakld.bewerbstimer.AppGraph
import com.jakld.bewerbstimer.timer.Connection
import com.jakld.bewerbstimer.ui.components.Brand
import com.jakld.bewerbstimer.ui.components.ConnectionBanner
import com.jakld.bewerbstimer.ui.components.ConnectionDialog
import com.jakld.bewerbstimer.ui.components.Controls
import com.jakld.bewerbstimer.ui.components.GearButton
import com.jakld.bewerbstimer.ui.components.HeaderBar
import com.jakld.bewerbstimer.ui.components.InstallDialog
import com.jakld.bewerbstimer.ui.components.TimerDisplay
import com.jakld.bewerbstimer.ui.components.TimerPhase
import com.jakld.bewerbstimer.ui.theme.LocalAppColors

@Composable
fun TimerScreen(graph: AppGraph, onOpenSettings: () -> Unit) {
    val timer = graph.timer
    val state by timer.state.collectAsState()
    val arming by graph.startSequencer.arming.collectAsState()
    var dialogVisible by rememberSaveable { mutableStateOf(false) }
    val platform = graph.platform
    val installRequired = !platform.canConnectToEsp

    // Being offline is a normal, supported state (the app works standalone) —
    // the help dialog is opened on demand via the connection pill, not popped
    // automatically. Auto-close it if the ESP then connects.
    LaunchedEffect(state.connection) {
        if (state.connection == Connection.Connected) dialogVisible = false
    }

    val phase = when {
        state.displayRunning -> TimerPhase.Running
        state.lastResultUs != null -> TimerPhase.Stopped
        else -> TimerPhase.Idle
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(LocalAppColors.current.bg)) {
        val landscape = maxWidth > maxHeight
        // Make the readout as large as the available space allows; it shrinks to fit.
        val timeFontSize = with(LocalDensity.current) { (if (landscape) maxHeight * 0.46f else maxWidth * 0.22f).toSp() }

        Column(Modifier.fillMaxSize()) {
            HeaderBar(horizontalPadding = 22.dp, bottomPadding = 10.dp) {
                Brand(Modifier.weight(1f, fill = false))
                Row(
                    Modifier.padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (landscape) ConnectionBanner(state.connection, onClick = { dialogVisible = true }, installRequired = installRequired)
                    GearButton(onClick = onOpenSettings)
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                    .padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!landscape) ConnectionBanner(state.connection, onClick = { dialogVisible = true }, installRequired = installRequired)

                // The timer fills all free space; the button sits beneath it (small
                // in landscape so the readout stays as large as possible).
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimerDisplay(
                        running = state.displayRunning,
                        nowMs = timer.nowMs,
                        elapsedUsAt = state::elapsedUsAt,
                        fontSize = timeFontSize,
                    )
                }
                Controls(
                    phase = phase,
                    arming = arming,
                    compact = landscape,
                    onStart = graph.startSequencer::start,
                    onStop = timer::stop,
                    onReset = timer::reset,
                    onCancel = graph.startSequencer::cancel,
                )
            }
        }

        if (dialogVisible) {
            val install = platform.install
            if (installRequired && install != null) {
                InstallDialog(install, onClose = { dialogVisible = false })
            } else {
                ConnectionDialog(
                    onClose = { dialogVisible = false },
                    onReconnect = timer::reconnect,
                    localNetworkHint = platform.isWeb,
                )
            }
        }
    }
}
