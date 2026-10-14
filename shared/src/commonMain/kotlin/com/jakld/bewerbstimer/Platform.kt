package com.jakld.bewerbstimer

import androidx.compose.runtime.Composable
import com.jakld.bewerbstimer.platform.StartSoundPlayer
import com.russhwolf.settings.Settings
import io.ktor.client.HttpClient

/** System back (Android back button/gesture); no-op where the platform has none. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

/** Platform HTTP client (OkHttp on Android/desktop, Darwin on iOS). */
internal expect fun createHttpClient(): HttpClient

/** Platform key-value store (SharedPreferences / NSUserDefaults / java.util.prefs). */
expect fun createPlatformSettings(): Settings

/** Absolute path of the run-history JSON file in the app's private data directory. */
expect fun historyFilePath(): String

/** Creates the platform player for the given (WAV) sound bytes; throws if audio is unavailable. */
expect fun createStartSoundPlayer(bytes: ByteArray): StartSoundPlayer
