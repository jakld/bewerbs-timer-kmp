package com.jakld.bewerbstimer

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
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
import com.russhwolf.settings.Settings
import com.russhwolf.settings.SharedPreferencesSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.io.File

/** Holds the application context for the platform actuals. Call [init] before using [AppGraph]. */
@SuppressLint("StaticFieldLeak")
object AndroidPlatform {
    lateinit var context: Context
        private set

    fun init(context: Context) {
        this.context = context.applicationContext
    }
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)

internal actual fun createHttpClient(): HttpClient = HttpClient(OkHttp)

actual fun createPlatformSettings(): Settings =
    SharedPreferencesSettings(AndroidPlatform.context.getSharedPreferences("bewerbstimer", Context.MODE_PRIVATE))

actual fun createHistoryStorage(): HistoryStorage =
    FileHistoryStorage(FileSystem.SYSTEM, File(AndroidPlatform.context.filesDir, "history.json").absolutePath)

internal actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

actual suspend fun loadStartSoundPlayer(): StartSoundPlayer = createStartSoundPlayer(Res.readBytes("files/start.wav"))

actual fun platformInfo(): PlatformInfo = PlatformInfo()

private fun createStartSoundPlayer(bytes: ByteArray): StartSoundPlayer {
    val file = File(AndroidPlatform.context.cacheDir, "start.wav").apply { writeBytes(bytes) }
    val player = MediaPlayer().apply {
        setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        setDataSource(file.absolutePath)
        prepare()
    }
    return object : StartSoundPlayer {
        override val isReady = true

        override fun play(onFinished: () -> Unit) {
            player.setOnCompletionListener { onFinished() }
            player.seekTo(0)
            player.start()
        }

        override fun stop() {
            player.setOnCompletionListener(null)
            if (player.isPlaying) player.pause()
            player.seekTo(0)
        }
    }
}
