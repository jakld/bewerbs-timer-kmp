package com.jakld.bewerbstimer

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jakld.bewerbstimer.settings.AppSettings
import com.jakld.bewerbstimer.settings.ThemeMode
import com.jakld.bewerbstimer.ui.App
import com.jakld.bewerbstimer.ui.SettingsScreen
import com.jakld.bewerbstimer.ui.theme.BewerbsTimerTheme
import com.russhwolf.settings.MapSettings
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertTrue

/** Renders the real UI headlessly (Skia, no window) and writes PNGs to build/screenshots for inspection. */
class DesktopRenderTest {
    private val out = File("build/screenshots").apply { mkdirs() }

    private fun graph(mode: ThemeMode): AppGraph {
        lateinit var g: AppGraph
        // Port 9 (discard) refuses at once: the app runs offline/standalone.
        SwingUtilities.invokeAndWait {
            g = AppGraph("ws://127.0.0.1:9/ws", AppSettings(MapSettings()).apply { setThemeMode(mode) })
        }
        Thread.sleep(500) // let the connect attempt fail and the sound load
        return g
    }

    private fun render(name: String, width: Int, height: Int, content: @androidx.compose.runtime.Composable () -> Unit) {
        ImageComposeScene(width, height, Density(1.5f), content = content).use { scene ->
            scene.render(0)
            val image = scene.render(1_000_000_000L)
            val png = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
            File(out, "$name.png").writeBytes(png)
            assertTrue(png.size > 1000)
        }
    }

    @Test
    fun rendersTimerAndSettingsInBothThemes() {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            val g = graph(mode)
            render("timer-${mode.name.lowercase()}-portrait", 600, 1000) { App(g) }
            render("timer-${mode.name.lowercase()}-landscape", 1200, 700) { App(g) }
            render("settings-${mode.name.lowercase()}", 600, 1000) {
                BewerbsTimerTheme(dark = mode == ThemeMode.Dark) { SettingsScreen(g, onBack = {}) }
            }
        }
    }
}
