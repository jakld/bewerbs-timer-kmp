package com.jakld.bewerbstimer

import com.jakld.bewerbstimer.protocol.WS_URL
import com.jakld.bewerbstimer.resources.Res
import com.jakld.bewerbstimer.settings.AppSettings
import com.jakld.bewerbstimer.timer.StartSequencer
import com.jakld.bewerbstimer.timer.TimerController
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/**
 * The app's long-lived objects. One per process, so the ESP socket survives
 * activity/window recreation.
 */
class AppGraph internal constructor(url: String, val settings: AppSettings = AppSettings()) {
    private val scope = MainScope()
    val timer = TimerController(scope, settings, url = url)
    val startSequencer = StartSequencer(scope, timer, settings)

    init {
        scope.launch {
            startSequencer.player = runCatching { createStartSoundPlayer(Res.readBytes("files/start.wav")) }.getOrNull()
        }
    }

    companion object {
        private var instance: AppGraph? = null

        /** Must be called on the main thread. [url] overrides the ESP address (debug/testing only). */
        fun get(url: String = WS_URL): AppGraph = instance ?: AppGraph(url).also { instance = it }
    }
}
