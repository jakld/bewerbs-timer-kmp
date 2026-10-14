package com.jakld.bewerbstimer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jakld.bewerbstimer.AppGraph
import com.jakld.bewerbstimer.timer.PrerollSync
import com.jakld.bewerbstimer.ui.components.HeaderBar
import com.jakld.bewerbstimer.ui.components.StartSignalToggle
import com.jakld.bewerbstimer.ui.components.ThemeSelector
import com.jakld.bewerbstimer.ui.theme.LocalAppColors

@Composable
fun SettingsScreen(graph: AppGraph, onBack: () -> Unit) {
    val settings = graph.settings
    val startSignal by settings.startSignal.collectAsState()
    val themeMode by settings.themeMode.collectAsState()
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
            StartSignalToggle(value = startSignal, onChange = settings::setStartSignal, sync = timerState.prerollSync)
            ThemeSelector(mode = themeMode, onChange = settings::setThemeMode)
        }
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    val ink = LocalAppColors.current.ink
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        Modifier
            .widthIn(min = 88.dp)
            .alpha(if (pressed) 0.5f else 1f)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onBack)
            .semantics { contentDescription = "Zurück" }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText("‹", Modifier.padding(end = 2.dp), style = TextStyle(fontSize = 30.sp, lineHeight = 30.sp, color = ink))
        BasicText("Zurück", style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = ink))
    }
}
