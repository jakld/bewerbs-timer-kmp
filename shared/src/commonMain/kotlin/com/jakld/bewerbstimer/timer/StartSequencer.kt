package com.jakld.bewerbstimer.timer

import com.jakld.bewerbstimer.platform.StartSoundPlayer
import com.jakld.bewerbstimer.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The start-signal sequence: with "Startsignal" on, Start plays the start sound
 * first and the timer only starts once it has finished. A press of the
 * device's physical button (`armRequest`) runs the very same sequence.
 *
 * All methods must be called on [scope]'s (single-threaded) dispatcher.
 */
class StartSequencer(
    private val scope: CoroutineScope,
    private val controller: TimerController,
    private val settings: AppSettings,
) {
    /** Set once the sound has loaded; until then (or if it fails to load) Start starts immediately. */
    var player: StartSoundPlayer? = null

    private val _arming = MutableStateFlow(false)

    /** Start signal is playing; the timer has not started yet. */
    val arming: StateFlow<Boolean> = _arming.asStateFlow()

    private var pendingStart = false
    private var safetyJob: Job? = null

    init {
        scope.launch {
            controller.events.collect { event ->
                when (event) {
                    // Guarded so a press while already running/arming is ignored.
                    TimerEvent.ArmRequest ->
                        if (!controller.state.value.displayRunning && !pendingStart) start()
                    // The ESP aborted the sequence (button press during arming, or
                    // its arm timeout): cut the audio and go back to idle without starting.
                    TimerEvent.ArmCancel -> if (pendingStart) {
                        runCatching { player?.stop() }
                        finishArming()
                    }
                }
            }
        }
    }

    /** The Start button. */
    fun start() {
        val p = player
        if (!settings.startSignal.value || p == null || !p.isReady) {
            controller.start()
            return
        }
        pendingStart = true
        _arming.value = true
        try {
            // Tell the ESP we're in the start-signal phase so its button can
            // cancel it and its arm-timeout backstop applies.
            controller.sendArming()
            p.play(onFinished = { scope.launch { if (pendingStart) startNow() } })
            // Force-start if the end-of-playback event is missed.
            safetyJob = scope.launch {
                delay(ARM_SAFETY_MS)
                if (pendingStart) startNow()
            }
        } catch (_: Exception) {
            startNow()
        }
    }

    private fun startNow() {
        finishArming()
        controller.start()
    }

    private fun finishArming() {
        safetyJob?.cancel()
        safetyJob = null
        pendingStart = false
        _arming.value = false
    }

    companion object {
        const val ARM_SAFETY_MS = 18_000L
    }
}
