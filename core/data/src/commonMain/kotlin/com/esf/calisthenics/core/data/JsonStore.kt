package com.esf.calisthenics.core.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path

internal val AppJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    allowStructuredMapKeys = true
}

/**
 * Small atomic JSON file store (write to a temp file, then atomic move). okio keeps it multiplatform:
 * the same code writes the app's files on Android and on iOS.
 *
 * The save before the last one stays next to it as `<name>.bak`. A file that can't be read any more (the phone died while
 * writing, a storage error) is put aside as `<name>.damaged` and the spare copy takes its place. Before this, the app took
 * a damaged file for a new athlete and wrote an empty profile over it.
 */
internal class JsonStore<T>(private val fs: FileSystem, private val file: Path, private val serializer: KSerializer<T>) {
    private val mutex = Mutex()
    private val folder = file.parent!!
    private val tmp = folder / (file.name + ".tmp")
    private val spare = folder / (file.name + ".bak")
    private val damaged = folder / (file.name + ".damaged")
    /** The file was read or written well since the app started, so it may become the spare copy. */
    private var sound = false

    suspend fun read(): T? = withContext(Dispatchers.Default) { mutex.withLock { load() } }

    private fun load(): T? {
        decode(file)?.let { sound = true; return it }
        val kept = decode(spare)
        if (fs.exists(file)) runCatching { fs.atomicMove(file, damaged) }
        // Back in its place, so that the next save doesn't move a missing file.
        if (kept != null) runCatching { put(kept); sound = true }
        return kept
    }

    private fun decode(path: Path): T? =
        if (!fs.exists(path)) null else runCatching { AppJson.decodeFromString(serializer, fs.read(path) { readUtf8() }) }.getOrNull()

    /** On the disk before it takes the place of the old file, or a phone that dies at the wrong moment keeps an empty one. */
    private fun put(value: T) {
        val text = AppJson.encodeToString(serializer, value)
        fs.write(tmp) { writeUtf8(text) }
        fs.openReadWrite(tmp).use { it.flush() }
        fs.atomicMove(tmp, file)
    }

    suspend fun write(value: T) = withContext(Dispatchers.Default) {
        mutex.withLock {
            fs.createDirectories(folder)
            if (!sound) load()
            if (sound && fs.exists(file)) fs.atomicMove(file, spare)
            put(value)
            sound = true
        }
    }

    /** Every copy goes: "Delete my data" may leave nothing behind. */
    suspend fun delete() = withContext(Dispatchers.Default) {
        mutex.withLock {
            sound = false
            listOf(file, tmp, spare, damaged).forEach { fs.delete(it, mustExist = false) }
        }
    }
}
