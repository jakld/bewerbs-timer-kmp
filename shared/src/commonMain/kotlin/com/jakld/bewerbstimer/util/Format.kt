package com.jakld.bewerbstimer.util

/**
 * Formats an elapsed duration (microseconds, ESP domain) as M:SS.cc.
 * The firmware targets 1/100 s resolution, so we display centiseconds.
 */
fun formatElapsed(us: Long): String {
    val totalCs = us.coerceAtLeast(0) / 10_000 // centiseconds
    val cs = totalCs % 100
    val totalSec = totalCs / 100
    val sec = totalSec % 60
    val min = totalSec / 60
    return "$min:${sec.toString().padStart(2, '0')}.${cs.toString().padStart(2, '0')}"
}
