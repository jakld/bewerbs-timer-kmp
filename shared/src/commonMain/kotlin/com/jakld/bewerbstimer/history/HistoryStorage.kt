package com.jakld.bewerbstimer.history

import okio.FileSystem
import okio.Path.Companion.toPath

/** Where the history JSON lives: a file on Android/iOS/desktop, localStorage in the browser. */
interface HistoryStorage {
    /** The stored JSON, or null if nothing was stored yet. */
    fun read(): String?

    fun write(text: String)
}

/** One JSON file, replaced atomically (a crash mid-write leaves the previous file intact). */
class FileHistoryStorage(private val fs: FileSystem, path: String) : HistoryStorage {
    private val file = path.toPath()

    override fun read(): String? = if (fs.exists(file)) fs.read(file) { readUtf8() } else null

    override fun write(text: String) {
        file.parent?.let { fs.createDirectories(it) }
        val tmp = "$file.tmp".toPath()
        fs.write(tmp) { writeUtf8(text) }
        fs.atomicMove(tmp, file)
    }
}
