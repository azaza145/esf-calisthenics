package com.esf.calisthenics.core.domain.repository

import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.Draft
import com.esf.calisthenics.core.model.OpenSession
import com.esf.calisthenics.core.model.Rival
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** Implemented in :core:data. Domain only knows these interfaces (dependency inversion). */
interface AthleteRepository {
    val athlete: Flow<Athlete?>
    suspend fun current(): Athlete?
    suspend fun save(athlete: Athlete)
    /** Settings > Delete my data: removes the profile from the phone. */
    suspend fun delete() {}
}

interface RivalRepository {
    val rivals: Flow<List<Rival>>
    suspend fun current(): List<Rival>
    suspend fun save(rivals: List<Rival>)
    suspend fun delete() {}
}

/** The workout under way, so that it survives the app being closed. */
interface SessionStore {
    suspend fun load(): OpenSession?
    suspend fun save(session: OpenSession)
    suspend fun clear()
    /** Steps taken away from the workout page, on the lock screen for example. The page follows them. */
    val outside: Flow<OpenSession> get() = emptyFlow()
}

/** Registration and verification under way, so that they survive the app being closed. */
interface DraftStore {
    suspend fun current(): Draft
    /** Atomic read-modify-write. */
    suspend fun update(transform: (Draft) -> Draft)
}

fun interface Clock {
    fun nowMillis(): Long
}

/** Gems, freezes, season, crews, Pro cache: everything in growth.json. */
interface GrowthRepository {
    val growth: Flow<com.esf.calisthenics.core.model.GrowthState>
    suspend fun current(): com.esf.calisthenics.core.model.GrowthState
    /** Atomic read-modify-write. */
    suspend fun update(transform: (com.esf.calisthenics.core.model.GrowthState) -> com.esf.calisthenics.core.model.GrowthState): com.esf.calisthenics.core.model.GrowthState
    /** Settings > Delete my data. */
    suspend fun clear()
}
