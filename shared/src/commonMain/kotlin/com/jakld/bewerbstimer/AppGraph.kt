package com.jakld.bewerbstimer

import com.jakld.bewerbstimer.protocol.WS_URL
import com.jakld.bewerbstimer.history.HistoryRepository
import com.jakld.bewerbstimer.history.HistoryStorage
import com.jakld.bewerbstimer.settings.AppSettings
import com.jakld.bewerbstimer.timer.TimerEvent
import com.jakld.bewerbstimer.timer.StartSequencer
import com.jakld.bewerbstimer.timer.TimerController
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlin.time.Clock

/**
 * The app's long-lived objects. One per process, so the ESP socket survives
 * activity/window recreation.
 */
class AppGraph internal constructor(
    url: String,
    val settings: AppSettings = AppSettings(),
    historyStorage: HistoryStorage = createHistoryStorage(),
    val platform: PlatformInfo = platformInfo(),
) {
    private val scope = MainScope()
    val history = HistoryRepository(scope, historyStorage, ioDispatcher)
    val timer = TimerController(
        scope,
        settings,
        url = url,
        autoConnect = platform.canConnectToEsp,
        connectTimeoutMs = platform.connectTimeoutMs,
    )
    val startSequencer = StartSequencer(scope, timer, settings)

    init {
        // Every finished run goes into the history, stamped with the wall clock.
        scope.launch {
            timer.events.collect { event ->
                if (event is TimerEvent.RunFinished) {
                    history.add(Clock.System.now().toEpochMilliseconds(), event.resultUs, event.source)
                }
            }
        }
        scope.launch {
            startSequencer.player = runCatching { loadStartSoundPlayer() }.getOrNull()
        }
    }

    companion object {
        private var instance: AppGraph? = null

        /** Must be called on the main thread. [url] overrides the ESP address (debug/testing only). */
        fun get(url: String = WS_URL): AppGraph = instance ?: AppGraph(url).also { instance = it }
    }
}
