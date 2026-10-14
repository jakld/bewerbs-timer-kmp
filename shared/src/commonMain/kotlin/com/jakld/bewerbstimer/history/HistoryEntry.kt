package com.jakld.bewerbstimer.history

import com.jakld.bewerbstimer.timer.RunSource
import kotlinx.serialization.Serializable

/** One finished run. */
@Serializable
data class HistoryEntry(
    val id: Long,
    /** When the run ended (epoch ms, wall clock). */
    val finishedAtMs: Long,
    /** Final displayed result in µs (see TimerController for the ESP correction). */
    val resultUs: Long,
    val source: RunSource,
)
