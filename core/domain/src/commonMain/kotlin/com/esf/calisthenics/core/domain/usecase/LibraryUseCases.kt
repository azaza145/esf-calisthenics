package com.esf.calisthenics.core.domain.usecase

import com.esf.calisthenics.core.domain.repository.AthleteRepository
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.model.Circuit
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.GearProfile
import com.esf.calisthenics.core.model.SoreArea

/** The athlete's own exercises and saved circuits. */
class LibraryUseCases(private val athletes: AthleteRepository) {
    suspend fun saveExercise(exercise: Exercise) {
        val a = athletes.current() ?: return
        val x = exercise.copy(custom = true, name = exercise.name.trim().take(40), cue = exercise.cue.trim().take(120))
        athletes.save(a.copy(customExercises = a.customExercises.filterNot { it.id == x.id } + x))
    }

    suspend fun deleteExercise(id: String) {
        val a = athletes.current() ?: return
        athletes.save(a.copy(customExercises = a.customExercises.filterNot { it.id == id }))
    }

    /** Equipment and added weight. The next workouts follow it. */
    suspend fun saveGear(gear: GearProfile) {
        val a = athletes.current() ?: return
        athletes.save(a.copy(gear = gear.copy(maxKg = gear.maxKg.coerceIn(2.5, 200.0))))
    }

    /** Starts or stops going easy on a sore joint. */
    suspend fun saveSore(area: SoreArea, on: Boolean, today: Long) {
        val a = athletes.current() ?: return
        athletes.save(JointCare.set(a, area, on, today))
    }

    suspend fun saveCircuit(circuit: Circuit) {
        val a = athletes.current() ?: return
        val rest = a.savedCircuits.filterNot { it.id == circuit.id }
        athletes.save(a.copy(savedCircuits = listOf(circuit.copy(custom = true)) + rest))
    }

    suspend fun deleteCircuit(id: String) {
        val a = athletes.current() ?: return
        athletes.save(a.copy(savedCircuits = a.savedCircuits.filterNot { it.id == id }))
    }
}
