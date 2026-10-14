package com.jakld.bewerbstimer.desktop

import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.jakld.bewerbstimer.AppGraph
import com.jakld.bewerbstimer.protocol.WS_URL
import com.jakld.bewerbstimer.ui.App
import org.jetbrains.skia.Image
import java.awt.Dimension
import java.awt.Toolkit

/** The app icon for the title bar, taskbar and dock (the installers use their own icon files). */
private fun appIcon(): BitmapPainter? =
    Thread.currentThread().contextClassLoader.getResourceAsStream("icon.png")
        ?.use { BitmapPainter(Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap()) }

/** Linux: names the window class after the installed launcher so docks match the window to its icon. */
private fun setLinuxWindowClass() {
    if (!System.getProperty("os.name").startsWith("Linux")) return
    runCatching {
        val toolkit = Toolkit.getDefaultToolkit()
        toolkit.javaClass.getDeclaredField("awtAppClassName").apply { isAccessible = true }
            .set(toolkit, "bewerbstimer-BewerbsTimer")
    }
}

fun main() {
    setLinuxWindowClass()
    val icon = appIcon()
    application {
        // Created on the UI thread: the graph's coroutines run on the Swing dispatcher.
        val graph = AppGraph.get(System.getProperty("bewerbstimer.wsUrl") ?: WS_URL)
        Window(
            onCloseRequest = ::exitApplication,
            title = "BewerbsTimer",
            icon = icon,
            state = rememberWindowState(size = DpSize(1000.dp, 700.dp)),
        ) {
            window.minimumSize = Dimension(360, 480)
            App(graph)
        }
    }
}
