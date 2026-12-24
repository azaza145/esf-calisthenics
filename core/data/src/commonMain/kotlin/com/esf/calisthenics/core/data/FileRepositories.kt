package com.esf.calisthenics.core.data

import com.esf.calisthenics.core.domain.repository.AthleteRepository
import com.esf.calisthenics.core.domain.repository.DraftStore
import com.esf.calisthenics.core.domain.repository.RivalRepository
import com.esf.calisthenics.core.domain.repository.SessionStore
import com.esf.calisthenics.core.domain.rivals.RivalSimulator
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Draft
import com.esf.calisthenics.core.model.OpenSession
import com.esf.calisthenics.core.model.Rival
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import okio.FileSystem
import okio.Path

/** Offline-first: the file is the source of truth, a StateFlow mirrors it for the UI. */
class FileAthleteRepository(private val fs: FileSystem, directory: Path) : AthleteRepository {
    private val file = directory / "athlete.json"
    private val store = JsonStore(fs, file, Athlete.serializer())
    private val state = MutableStateFlow<Loaded<Athlete?>?>(null)

    private data class Loaded<T>(val value: T)

    private suspend fun ensureLoaded(): Athlete? {
        state.value?.let { return it.value }
        state.compareAndSet(null, Loaded(store.read()))
        return state.value!!.value
    }

    override val athlete: Flow<Athlete?> = kotlinx.coroutines.flow.flow {
        ensureLoaded()
        emitAll(state.filterNotNull().map { it.value })
    }

    override suspend fun current(): Athlete? = ensureLoaded()

    override suspend fun save(athlete: Athlete) {
        store.write(athlete)
        state.value = Loaded(athlete)
    }

    override suspend fun delete() {
        store.delete()
        state.value = Loaded(null)
    }
}

class FileRivalRepository(private val fs: FileSystem, directory: Path) : RivalRepository {
    private val file = directory / "rivals.json"
    private val store = JsonStore(fs, file, ListSerializer(Rival.serializer()))
    private val state = MutableStateFlow<List<Rival>?>(null)

    private suspend fun ensureLoaded(): List<Rival> {
        state.value?.let { return it }
        val loaded = store.read() ?: RivalSimulator.seed().also { store.write(it) }
        state.compareAndSet(null, loaded)
        return state.value!!
    }

    override val rivals: Flow<List<Rival>> = kotlinx.coroutines.flow.flow {
        ensureLoaded()
        emitAll(state.filterNotNull())
    }

    override suspend fun current(): List<Rival> = ensureLoaded()

    override suspend fun save(rivals: List<Rival>) {
        store.write(rivals)
        state.value = rivals
    }

    override suspend fun delete() {
        store.delete()
        state.value = null
    }
}

class FileGrowthRepository(private val fs: FileSystem, directory: Path) : com.esf.calisthenics.core.domain.repository.GrowthRepository {
    private val file = directory / "growth.json"
    private val store = JsonStore(fs, file, com.esf.calisthenics.core.model.GrowthState.serializer())
    private val state = MutableStateFlow<com.esf.calisthenics.core.model.GrowthState?>(null)
    private val lock = kotlinx.coroutines.sync.Mutex()

    private suspend fun ensureLoaded(): com.esf.calisthenics.core.model.GrowthState {
        state.value?.let { return it }
        state.compareAndSet(null, store.read() ?: com.esf.calisthenics.core.model.GrowthState())
        return state.value!!
    }

    override val growth: Flow<com.esf.calisthenics.core.model.GrowthState> = kotlinx.coroutines.flow.flow {
        ensureLoaded()
        emitAll(state.filterNotNull())
    }

    override suspend fun current() = ensureLoaded()

    override suspend fun update(transform: (com.esf.calisthenics.core.model.GrowthState) -> com.esf.calisthenics.core.model.GrowthState) =
        lock.withLockCompat {
            val next = transform(ensureLoaded())
            store.write(next)
            state.value = next
            next
        }

    override suspend fun clear() {
        lock.withLockCompat {
            store.delete()
            state.value = com.esf.calisthenics.core.model.GrowthState()
        }
    }
}

class FileSessionStore(fs: FileSystem, directory: Path) : SessionStore {
    private val store = JsonStore(fs, directory / "session.json", OpenSession.serializer())

    override suspend fun load(): OpenSession? = store.read()
    override suspend fun save(session: OpenSession) = store.write(session)
    override suspend fun clear() = store.delete()
}

class FileDraftStore(fs: FileSystem, directory: Path) : DraftStore {
    private val store = JsonStore(fs, directory / "draft.json", Draft.serializer())
    private val lock = kotlinx.coroutines.sync.Mutex()

    override suspend fun current(): Draft = store.read() ?: Draft()

    override suspend fun update(transform: (Draft) -> Draft) = lock.withLockCompat {
        val before = current()
        val next = transform(before)
        when (next) {
            before -> Unit
            Draft() -> store.delete()
            else -> store.write(next)
        }
    }
}

private suspend fun <T> kotlinx.coroutines.sync.Mutex.withLockCompat(block: suspend () -> T): T {
    lock()
    try { return block() } finally { unlock() }
}
