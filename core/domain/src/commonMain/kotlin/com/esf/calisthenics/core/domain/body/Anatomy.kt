package com.esf.calisthenics.core.domain.body

/** The parts of the body the muscles are sorted by. */
enum class BodyArea(val title: String) {
    NECK("Head and neck"), SHOULDERS("Shoulders"), CHEST("Chest"), BACK("Back"), ARMS("Arms"), FOREARMS("Forearms and hands"),
    CORE("Core"), HIPS("Hips"), THIGHS("Thighs"), LEGS("Lower legs and feet"),
}

/**
 * What the app says about one muscle. [id] is its name in the 3D body (tools/anatomy/parts.py).
 * The sources are in docs/MUSCLES.md. None of it is medical advice.
 */
data class MuscleInfo(
    val id: String,
    /** The name people use. */
    val name: String,
    /** The name in the books. */
    val latin: String,
    val area: BodyArea,
    val job: String,
    /** What a strong one gives. */
    val strong: String,
    /** What a weak or tight one costs. */
    val weak: String,
    /** How to feel it work, on its own. */
    val feel: String,
    val stretch: String,
    val fact: String,
    val limit: String,
    /** False: shown on the body, but nothing for a workout. */
    val trains: Boolean = true,
)

object Anatomy {
    val all: List<MuscleInfo> = upperMuscles + lowerMuscles
    private val byId = all.associateBy { it.id }

    fun find(id: String): MuscleInfo? = byId[id]
    fun of(id: String): MuscleInfo = requireNotNull(byId[id]) { "Unknown muscle $id" }

    /** By plain name, book name, part of the body or job. An empty search finds everything. */
    fun search(words: String): List<MuscleInfo> {
        val parts = words.lowercase().split(' ').filter { it.isNotBlank() }
        return all.filter { m -> parts.all { p -> listOf(m.name, m.latin, m.area.title, m.job).any { p in it.lowercase() } } }
            .sortedByDescending { m -> parts.count { it in m.name.lowercase() } }
    }
}
