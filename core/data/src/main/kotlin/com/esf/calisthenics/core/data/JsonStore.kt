package com.esf.calisthenics.core.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File

internal val AppJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    allowStructuredMapKeys = true
}

/** Small atomic JSON file store (write to temp, then rename). */
internal class JsonStore<T>(private val file: File, private val serializer: KSerializer<T>) {
    private val mutex = Mutex()

    suspend fun read(): T? = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!file.exists()) null
            else runCatching { AppJson.decodeFromString(serializer, file.readText()) }.getOrNull()
        }
    }

    suspend fun write(value: T) = withContext(Dispatchers.IO) {
        mutex.withLock {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(AppJson.encodeToString(serializer, value))
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        }
    }
}
