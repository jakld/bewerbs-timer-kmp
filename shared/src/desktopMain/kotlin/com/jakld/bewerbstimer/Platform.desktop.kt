package com.jakld.bewerbstimer

import androidx.compose.runtime.Composable
import com.jakld.bewerbstimer.platform.StartSoundPlayer
import com.russhwolf.settings.PreferencesSettings
import com.russhwolf.settings.Settings
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.io.ByteArrayInputStream
import java.util.prefs.Preferences
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.LineEvent

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

internal actual fun createHttpClient(): HttpClient = HttpClient(OkHttp)

actual fun createPlatformSettings(): Settings =
    PreferencesSettings(Preferences.userRoot().node("com/jakld/bewerbstimer"))

actual fun createStartSoundPlayer(bytes: ByteArray): StartSoundPlayer {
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
