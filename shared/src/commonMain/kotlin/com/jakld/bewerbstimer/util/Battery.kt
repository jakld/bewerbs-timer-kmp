package com.jakld.bewerbstimer.util

/**
 * Typical 1S LiPo (3.7 V nominal) discharge curve under light load: voltage in mV → charge in %.
 * Points from the usual LiPo tables; values in between are interpolated linearly.
 */
private val LIPO_CURVE = listOf(
    4200 to 100, 4150 to 95, 4110 to 90, 4080 to 85, 4020 to 80, 3980 to 75, 3950 to 70,
    3910 to 65, 3870 to 60, 3850 to 55, 3840 to 50, 3820 to 45, 3800 to 40, 3790 to 35,
    3770 to 30, 3750 to 25, 3730 to 20, 3710 to 15, 3690 to 10, 3610 to 5, 3270 to 0,
)

/** Estimated charge (0–100 %) of a 1S LiPo at [mv]. */
fun lipoPercent(mv: Int): Int {
    if (mv >= LIPO_CURVE.first().first) return 100
    if (mv <= LIPO_CURVE.last().first) return 0
    val (hiMv, hiPct) = LIPO_CURVE.last { it.first >= mv }
    val (loMv, loPct) = LIPO_CURVE.first { it.first <= mv }
    if (hiMv == loMv) return hiPct
    return loPct + (hiPct - loPct) * (mv - loMv) / (hiMv - loMv)
}

/** Below this the battery is shown as low (red). */
const val LOW_BATTERY_PERCENT = 15
