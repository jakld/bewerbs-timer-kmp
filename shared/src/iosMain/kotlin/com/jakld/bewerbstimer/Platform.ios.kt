@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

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
import com.russhwolf.settings.NSUserDefaultsSettings
import com.russhwolf.settings.Settings
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioPlayerDelegateProtocol
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.Foundation.NSUserDefaults
import platform.Foundation.create
import platform.darwin.NSObject

// iOS has no system back; the settings screen supports an edge swipe instead.
@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

internal actual fun createHttpClient(): HttpClient = HttpClient(Darwin)

actual fun createPlatformSettings(): Settings = NSUserDefaultsSettings(NSUserDefaults.standardUserDefaults)

actual fun createHistoryStorage(): HistoryStorage = FileHistoryStorage(FileSystem.SYSTEM, historyFilePath())

internal actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

actual suspend fun loadStartSoundPlayer(): StartSoundPlayer = createStartSoundPlayer(Res.readBytes("files/start.wav"))

actual fun platformInfo(): PlatformInfo = PlatformInfo()

private fun historyFilePath(): String {
    val dir = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String
    return "$dir/history.json"
}

private fun ByteArray.toNSData(): NSData = usePinned {
    NSData.create(bytes = it.addressOf(0), length = size.toULong())
}

private class FinishDelegate : NSObject(), AVAudioPlayerDelegateProtocol {
    var onFinished: (() -> Unit)? = null

    override fun audioPlayerDidFinishPlaying(player: AVAudioPlayer, successfully: Boolean) {
        onFinished?.also { onFinished = null }?.invoke()
    }
}

private fun createStartSoundPlayer(bytes: ByteArray): StartSoundPlayer {
    // Play through the speaker even when the ringer is silenced.
    AVAudioSession.sharedInstance().run {
        setCategory(AVAudioSessionCategoryPlayback, error = null)
        setActive(true, error = null)
    }
    val player = AVAudioPlayer(data = bytes.toNSData(), error = null)
    val delegate = FinishDelegate() // AVAudioPlayer holds its delegate weakly; this object keeps it alive
    player.delegate = delegate
    player.prepareToPlay()
    return object : StartSoundPlayer {
        private val keepDelegate = delegate

        override val isReady = true

        override fun play(onFinished: () -> Unit) {
            keepDelegate.onFinished = onFinished
            player.currentTime = 0.0
            player.play()
        }

        override fun stop() {
            keepDelegate.onFinished = null
            player.stop()
            player.currentTime = 0.0
        }
    }
}
