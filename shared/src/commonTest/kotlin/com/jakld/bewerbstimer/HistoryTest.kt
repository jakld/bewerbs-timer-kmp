package com.jakld.bewerbstimer

import com.jakld.bewerbstimer.history.DateFilter
import com.jakld.bewerbstimer.history.FileHistoryStorage
import com.jakld.bewerbstimer.history.HistoryEntry
import com.jakld.bewerbstimer.history.HistoryRepository
import com.jakld.bewerbstimer.history.filterBy
import com.jakld.bewerbstimer.history.groupByDay
import com.jakld.bewerbstimer.timer.RunSource
import com.jakld.bewerbstimer.ui.dayLabel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HistoryRepositoryTest {
    private val path = "/data/BewerbsTimer/history.json"

    private fun TestScope.repo(fs: FakeFileSystem) = HistoryRepository(this, FileHistoryStorage(fs, path), StandardTestDispatcher(testScheduler))

    @Test
    fun persistsAcrossReloads() = runTest {
        val fs = FakeFileSystem()
        val repo = repo(fs)
        repo.add(1_000, 41_230_000, RunSource.Esp)
        repo.add(2_000, 39_000_000, RunSource.Local)
        advanceUntilIdle()

        val reloaded = repo(fs).entries.value
        assertEquals(listOf(2_000L, 1_000L), reloaded.map { it.finishedAtMs }, "newest first")
        assertEquals(listOf(RunSource.Local, RunSource.Esp), reloaded.map { it.source })
        assertEquals(repo.entries.value, reloaded)
    }

    @Test
    fun deleteRestoreAndClearAll() = runTest {
        val fs = FakeFileSystem()
        val repo = repo(fs)
        repeat(3) { repo.add(it * 1000L, 1_000_000L * (it + 1), RunSource.Esp) }
        val victim = repo.entries.value[1]

        repo.delete(victim.id)
        assertEquals(2, repo.entries.value.size)
        repo.restore(victim)
        assertEquals(3, repo.entries.value.size)
        assertEquals(victim, repo.entries.value[1], "restored at its place")
        repo.restore(victim)
        assertEquals(3, repo.entries.value.size, "restoring twice doesn't duplicate")

        repo.clearAll()
        advanceUntilIdle()
        assertTrue(repo(fs).entries.value.isEmpty())
    }

    @Test
    fun brokenFileStartsEmpty() = runTest {
        val fs = FakeFileSystem()
        fs.createDirectories(path.toPath().parent!!)
        fs.write(path.toPath()) { writeUtf8("{not json") }
        val repo = repo(fs)
        assertTrue(repo.entries.value.isEmpty())
        repo.add(5, 5, RunSource.Local)
        advanceUntilIdle()
        assertEquals(1, repo(fs).entries.value.size, "the next write repairs the file")
    }
}

class HistoryFilterTest {
    private val zone = TimeZone.of("Europe/Berlin")
    private val today = LocalDate(2026, 10, 14)

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int, id: Long) =
        HistoryEntry(id, LocalDateTime(y, m, d, h, min).toInstant(zone).toEpochMilliseconds(), 40_000_000, RunSource.Esp)

    // Newest first, like the repository.
    private val entries = listOf(
        at(2026, 10, 14, 0, 5, 6), // just after midnight today
        at(2026, 10, 13, 23, 55, 5), // just before midnight yesterday
        at(2026, 10, 8, 12, 0, 4), // 6 days ago -> inside "7 Tage"
        at(2026, 10, 7, 12, 0, 3), // 7 days ago -> outside
        at(2026, 9, 15, 12, 0, 2), // 29 days ago -> inside "30 Tage"
        at(2026, 9, 14, 12, 0, 1), // 30 days ago -> outside
    )

    private fun ids(f: DateFilter) = entries.filterBy(f, today, zone).map { it.id }

    @Test
    fun quickFiltersUseLocalCalendarDays() {
        assertEquals(listOf(6L), ids(DateFilter.Today))
        assertEquals(listOf(6L, 5L, 4L), ids(DateFilter.Last7))
        assertEquals(listOf(6L, 5L, 4L, 3L, 2L), ids(DateFilter.Last30))
        assertEquals(listOf(6L, 5L, 4L, 3L, 2L, 1L), ids(DateFilter.All))
    }

    @Test
    fun rangeIsInclusiveInEitherOrder() {
        assertEquals(listOf(5L, 4L, 3L), ids(DateFilter.Range(LocalDate(2026, 10, 7), LocalDate(2026, 10, 13))))
        assertEquals(listOf(5L, 4L, 3L), ids(DateFilter.Range(LocalDate(2026, 10, 13), LocalDate(2026, 10, 7))))
        assertEquals(listOf(6L), ids(DateFilter.Range(today, today)))
    }

    @Test
    fun groupsByDayNewestFirst() {
        val groups = entries.take(3).groupByDay(zone)
        assertEquals(listOf(LocalDate(2026, 10, 14), LocalDate(2026, 10, 13), LocalDate(2026, 10, 8)), groups.map { it.first })
    }

    @Test
    fun dayLabels() {
        assertEquals("Heute", dayLabel(today, today))
        assertEquals("Gestern", dayLabel(LocalDate(2026, 10, 13), today))
        assertEquals("Do, 08.10.2026", dayLabel(LocalDate(2026, 10, 8), today))
    }
}
