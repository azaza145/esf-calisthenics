package com.esf.calisthenics.live

import com.esf.calisthenics.core.domain.repository.SessionStore
import com.esf.calisthenics.core.domain.training.SessionStep
import com.esf.calisthenics.core.domain.training.SessionSteps
import com.esf.calisthenics.core.model.OpenSession
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The workout under way on disk, and as it is now for everything that shows it outside the workout page: the pill, the lock screen and the widget. */
class LiveSessions(private val disk: SessionStore, private val now: () -> Long) : SessionStore {
    private val _open = MutableStateFlow<OpenSession?>(null)
    val open: StateFlow<OpenSession?> = _open
    override val outside = MutableSharedFlow<OpenSession>(extraBufferCapacity = 8)

    override suspend fun load(): OpenSession? = disk.load().also { _open.value = it }

    override suspend fun save(session: OpenSession) {
        _open.value = session
        disk.save(session)
    }

    override suspend fun clear() {
        _open.value = null
        disk.clear()
    }

    /** One tap away from the workout page. [stamp] is what the button was drawn for: an old button, or a second tap, does nothing. */
    suspend fun step(step: SessionStep, stamp: String) {
        val s = _open.value ?: load() ?: return
        if (SessionSteps.stamp(s.run) != stamp) return
        val next = s.copy(run = SessionSteps.take(step, s.circuit, s.run, now()))
        _open.value = next
        outside.emit(next)
        disk.save(next)
    }
}
