package com.jakld.bewerbstimer.history

import com.jakld.bewerbstimer.timer.RunSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * The run history, kept as JSON on this device (see [HistoryStorage]). The list
 * in memory is the truth; every change is written out in the background.
 */
class HistoryRepository(
    private val scope: CoroutineScope,
    private val storage: HistoryStorage,
    private val ioDispatcher: CoroutineDispatcher,
) {
    private val writeLock = Mutex()

    private val _entries = MutableStateFlow(load())

    /** Newest first. */
    val entries: StateFlow<List<HistoryEntry>> = _entries.asStateFlow()

    fun add(finishedAtMs: Long, resultUs: Long, source: RunSource) {
        change { list ->
            val id = (list.maxOfOrNull { it.id } ?: 0) + 1
            (list + HistoryEntry(id, finishedAtMs, resultUs, source)).sortedForDisplay()
        }
    }

    fun delete(id: Long) = change { list -> list.filterNot { it.id == id } }

    /** Puts a deleted entry back (undo). */
    fun restore(entry: HistoryEntry) = change { list ->
        if (list.any { it.id == entry.id }) list else (list + entry).sortedForDisplay()
    }

    fun clearAll() = change { emptyList() }

    private fun List<HistoryEntry>.sortedForDisplay() = sortedWith(compareByDescending<HistoryEntry> { it.finishedAtMs }.thenByDescending { it.id })

    private fun change(transform: (List<HistoryEntry>) -> List<HistoryEntry>) {
        _entries.update(transform)
        scope.launch(ioDispatcher) {
            writeLock.withLock { save(_entries.value) }
        }
    }

    private fun load(): List<HistoryEntry> = try {
        storage.read()?.let { json.decodeFromString(serializer, it).sortedForDisplay() } ?: emptyList()
    } catch (_: Exception) {
        emptyList() // unreadable data: start over rather than crash
    }

    private fun save(list: List<HistoryEntry>) {
        runCatching { storage.write(json.encodeToString(serializer, list)) }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val serializer = ListSerializer(HistoryEntry.serializer())
    }
}
