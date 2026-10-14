package com.jakld.bewerbstimer.platform

/** Plays the start signal through the loudspeaker (also when the ringer is silenced). */
interface StartSoundPlayer {
    /** True once the sound is loaded and can be played. */
    val isReady: Boolean

    /** Plays from the beginning; [onFinished] fires (on any thread) when playback reaches the end. */
    fun play(onFinished: () -> Unit)

    /** Cuts playback and rewinds; [onFinished] does not fire. */
    fun stop()
}
