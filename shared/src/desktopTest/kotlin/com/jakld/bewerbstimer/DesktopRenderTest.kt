package com.jakld.bewerbstimer

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.jakld.bewerbstimer.history.FileHistoryStorage
import com.jakld.bewerbstimer.settings.AppSettings
import com.jakld.bewerbstimer.settings.ThemeMode
import com.jakld.bewerbstimer.timer.RunSource
import com.jakld.bewerbstimer.ui.App
import com.jakld.bewerbstimer.ui.HistoryScreen
import com.jakld.bewerbstimer.ui.SettingsScreen
import com.jakld.bewerbstimer.ui.theme.BewerbsTimerTheme
import com.russhwolf.settings.MapSettings
import okio.FileSystem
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
            g = AppGraph(
                "ws://127.0.0.1:9/ws",
                AppSettings(MapSettings()).apply { setThemeMode(mode) },
                historyStorage = FileHistoryStorage(
                    FileSystem.SYSTEM,
                    File.createTempFile("history", ".json").apply { delete(); deleteOnExit() }.absolutePath,
                ),
            )
            // Sample runs: today, yesterday and last week.
            val now = System.currentTimeMillis()
            val day = 86_400_000L
            listOf(
                Triple(now - 60_000, 41_230_000L, RunSource.Esp),
                Triple(now - 20 * 60_000, 39_870_000L, RunSource.Esp),
                Triple(now - day, 44_010_000L, RunSource.Local),
                Triple(now - day - 3_600_000, 40_550_000L, RunSource.Esp),
                Triple(now - 6 * day, 52_300_000L, RunSource.Esp),
            ).forEach { (at, us, src) -> g.history.add(at, us, src) }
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
                BewerbsTimerTheme(dark = mode == ThemeMode.Dark) { SettingsScreen(g, onBack = {}, onOpenHistory = {}) }
            }
            render("history-${mode.name.lowercase()}", 600, 1000) {
                BewerbsTimerTheme(dark = mode == ThemeMode.Dark) { HistoryScreen(g, onBack = {}) }
            }
        }
    }
}
