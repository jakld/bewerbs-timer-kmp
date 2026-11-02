package com.jakld.bewerbstimer

import androidx.compose.runtime.Composable
import com.jakld.bewerbstimer.history.HistoryStorage
import com.jakld.bewerbstimer.platform.StartSoundPlayer
import com.jakld.bewerbstimer.timer.TimerController
import com.russhwolf.settings.Settings
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow

/** System back (Android back button/gesture, browser back); no-op where the platform has none. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

/** Platform HTTP client (OkHttp on Android/desktop, Darwin on iOS, the browser on web). */
internal expect fun createHttpClient(): HttpClient

/** Platform key-value store (SharedPreferences / NSUserDefaults / java.util.prefs / localStorage). */
expect fun createPlatformSettings(): Settings

/** Where the run history is stored on this platform. */
expect fun createHistoryStorage(): HistoryStorage

/** Dispatcher for blocking storage writes (IO where there are threads). */
internal expect val ioDispatcher: CoroutineDispatcher

/** Loads the start signal (files/start.wav); throws if audio is unavailable. */
expect suspend fun loadStartSoundPlayer(): StartSoundPlayer

/** What this platform can do; the defaults describe the native apps. */
class PlatformInfo(
    val isWeb: Boolean = false,
    /**
     * Whether to talk to the ESP at all. False for the web app in a browser tab: an
     * unencrypted ws:// connection there marks the site "not secure" and Chrome
     * then refuses to install it — the ESP is only used by the installed app.
     */
    val canConnectToEsp: Boolean = true,
    /** Long on web: Chrome shows its local-network permission prompt while connecting. */
    val connectTimeoutMs: Long = TimerController.CONNECT_TIMEOUT_MS,
    /** Installing as an app (web only). */
    val install: InstallSupport? = null,
)

/** The browser's "install this web app" flow. */
interface InstallSupport {
    /** The browser offered installation (Chrome's beforeinstallprompt). */
    val canPrompt: StateFlow<Boolean>

    /** iPhone/iPad: no prompt exists, installation goes through Share → "Zum Home-Bildschirm". */
    val isIos: Boolean

    fun prompt()
}

expect fun platformInfo(): PlatformInfo
