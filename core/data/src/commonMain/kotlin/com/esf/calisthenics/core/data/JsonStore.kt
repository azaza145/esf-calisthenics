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
 */
internal class JsonStore<T>(private val fs: FileSystem, private val file: Path, private val serializer: KSerializer<T>) {
    private val mutex = Mutex()

    suspend fun read(): T? = withContext(Dispatchers.Default) {
        mutex.withLock {
            if (!fs.exists(file)) null
            else runCatching { AppJson.decodeFromString(serializer, fs.read(file) { readUtf8() }) }.getOrNull()
        }
    }

    suspend fun write(value: T) = withContext(Dispatchers.Default) {
        mutex.withLock {
            file.parent?.let { fs.createDirectories(it) }
            val tmp = file.parent!! / (file.name + ".tmp")
            fs.write(tmp) { writeUtf8(AppJson.encodeToString(serializer, value)) }
            fs.atomicMove(tmp, file)
        }
    }

    suspend fun delete() = withContext(Dispatchers.Default) { mutex.withLock { fs.delete(file, mustExist = false) } }
}
