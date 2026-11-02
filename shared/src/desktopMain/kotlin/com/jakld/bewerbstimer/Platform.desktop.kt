package com.jakld.bewerbstimer

import androidx.compose.runtime.Composable
import com.jakld.bewerbstimer.platform.StartSoundPlayer
import com.jakld.bewerbstimer.history.FileHistoryStorage
import com.jakld.bewerbstimer.history.HistoryStorage
import com.jakld.bewerbstimer.resources.Res
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import okio.FileSystem
import okio.SYSTEM
import com.russhwolf.settings.PreferencesSettings
import com.russhwolf.settings.Settings
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.io.ByteArrayInputStream
import java.io.File
import java.util.prefs.Preferences
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.LineEvent

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

internal actual fun createHttpClient(): HttpClient = HttpClient(OkHttp)

actual fun createPlatformSettings(): Settings =
    PreferencesSettings(Preferences.userRoot().node("com/jakld/bewerbstimer"))

actual fun createHistoryStorage(): HistoryStorage = FileHistoryStorage(FileSystem.SYSTEM, historyFilePath())

internal actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

actual suspend fun loadStartSoundPlayer(): StartSoundPlayer = createStartSoundPlayer(Res.readBytes("files/start.wav"))

actual fun platformInfo(): PlatformInfo = PlatformInfo()

private fun historyFilePath(): String {
    val os = System.getProperty("os.name").lowercase()
    val home = System.getProperty("user.home")
    val dir = when {
        os.startsWith("windows") -> File(System.getenv("APPDATA") ?: home, "BewerbsTimer")
        os.startsWith("mac") -> File(home, "Library/Application Support/BewerbsTimer")
        else -> File(System.getenv("XDG_DATA_HOME") ?: "$home/.local/share", "BewerbsTimer")
    }
    return File(dir, "history.json").absolutePath
}

private fun createStartSoundPlayer(bytes: ByteArray): StartSoundPlayer {
    val clip = AudioSystem.getClip()
    clip.open(AudioSystem.getAudioInputStream(ByteArrayInputStream(bytes)))
    return object : StartSoundPlayer {
        @Volatile private var onFinished: (() -> Unit)? = null

        init {
            clip.addLineListener { event ->
                // STOP also fires (asynchronously) when playback is cut; only the natural end counts.
                val atEnd = event.framePosition >= clip.frameLength - 1
                if (event.type == LineEvent.Type.STOP && atEnd) onFinished?.also { onFinished = null }?.invoke()
            }
        }

        override val isReady = true

        override fun play(onFinished: () -> Unit) {
            clip.stop()
            clip.framePosition = 0
            this.onFinished = onFinished
            clip.start()
        }

        override fun stop() {
            onFinished = null
            clip.stop()
            clip.framePosition = 0
        }
    }
}
