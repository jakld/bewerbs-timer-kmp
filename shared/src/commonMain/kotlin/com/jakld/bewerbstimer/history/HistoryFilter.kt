package com.jakld.bewerbstimer.history

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Date filter of the history screen; all days are local calendar days. */
sealed interface DateFilter {
    data object Today : DateFilter
    /** Today and the 6 days before. */
    data object Last7 : DateFilter
    /** Today and the 29 days before. */
    data object Last30 : DateFilter
    data object All : DateFilter
    /** Inclusive on both ends. */
    data class Range(val start: LocalDate, val end: LocalDate) : DateFilter
}

fun HistoryEntry.localDate(zone: TimeZone): LocalDate =
    Instant.fromEpochMilliseconds(finishedAtMs).toLocalDateTime(zone).date

/** Entries matching [filter], keeping their order. [today] is the current local date. */
fun List<HistoryEntry>.filterBy(filter: DateFilter, today: LocalDate, zone: TimeZone): List<HistoryEntry> {
    val range: ClosedRange<LocalDate>? = when (filter) {
        DateFilter.All -> null
        DateFilter.Today -> today..today
        DateFilter.Last7 -> today.minus(DatePeriod(days = 6))..today
        DateFilter.Last30 -> today.minus(DatePeriod(days = 29))..today
        is DateFilter.Range -> minOf(filter.start, filter.end)..maxOf(filter.start, filter.end)
    }
    return if (range == null) this else filter { it.localDate(zone) in range }
}

/** Consecutive entries grouped by local day (input newest first → groups newest first). */
fun List<HistoryEntry>.groupByDay(zone: TimeZone): List<Pair<LocalDate, List<HistoryEntry>>> =
    groupBy { it.localDate(zone) }.toList()
