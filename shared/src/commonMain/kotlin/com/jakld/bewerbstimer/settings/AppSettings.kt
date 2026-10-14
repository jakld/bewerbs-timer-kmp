package com.jakld.bewerbstimer.settings

import com.jakld.bewerbstimer.createPlatformSettings
import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { System, Light, Dark }

/** Persisted user settings. Loaded synchronously, so they are usable immediately. */
class AppSettings(private val store: Settings = createPlatformSettings()) {
    private val _startSignal = MutableStateFlow(store.getBoolean(START_SIGNAL_KEY, true))

    /**
     * Play the start sound before the timer starts. This is the *desired* value
     * (persisted across restarts); the ESP32 holds the authoritative copy and
     * the timer controller pushes this value to it on every connect and change —
     * see `prerollSync` on the timer state for whether it is confirmed.
     */
    val startSignal: StateFlow<Boolean> = _startSignal.asStateFlow()

    private val _themeMode = MutableStateFlow(
        ThemeMode.entries.firstOrNull { it.name == store.getStringOrNull(THEME_MODE_KEY) } ?: ThemeMode.System,
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    fun setStartSignal(value: Boolean) {
        _startSignal.value = value
        store.putBoolean(START_SIGNAL_KEY, value)
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        store.putString(THEME_MODE_KEY, mode.name)
    }

    private companion object {
        const val START_SIGNAL_KEY = "bewerbs-timer:startSignal"
        const val THEME_MODE_KEY = "bewerbs-timer:themeMode"
    }
}
