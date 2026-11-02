package com.jakld.bewerbstimer.web

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.jakld.bewerbstimer.AppGraph
import com.jakld.bewerbstimer.keepWebScreenOn
import com.jakld.bewerbstimer.protocol.WS_URL
import com.jakld.bewerbstimer.setWebThemeColor
import com.jakld.bewerbstimer.ui.App
import com.jakld.bewerbstimer.webEspUrlOverride
import kotlinx.browser.document

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    keepWebScreenOn()
    val graph = AppGraph.get(webEspUrlOverride() ?: WS_URL)
    document.getElementById("loading")?.remove()
    ComposeViewport(document.body!!) {
        App(graph, onThemeApplied = { _, dark -> setWebThemeColor(dark) })
    }
}
