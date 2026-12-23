package com.esf.calisthenics.core.domain.records

import com.esf.calisthenics.core.model.AssessmentTest
import com.esf.calisthenics.core.model.MeasureUnit

enum class RecordFormat(val displayName: String) {
    MAX_REPS_IN_TIME("Most reps in a time limit"),
    MAX_CONSECUTIVE_REPS("Most consecutive reps"),
    MAX_HOLD_SECONDS("Longest hold"),
}

enum class RecordSource(val displayName: String, val official: Boolean) {
    // Display name avoids the record organisation's trademark in the UI (store policy); sources stay in sourceUrl.
    OFFICIAL_GUINNESS("Official world record", true),
    UNOFFICIAL_CALIBASE("CaliBase (community)", false),
}

data class WorldRecord(
    val id: String,
    val title: String,
    val format: RecordFormat,
    /** For [RecordFormat.MAX_REPS_IN_TIME] only. */
    val durationSeconds: Int? = null,
    val value: Double,
    val holder: String,
    /** ISO 3166 alpha-2, null when the source does not say. */
    val country: String? = null,
    val year: Int? = null,
    val source: RecordSource,
    val sourceUrl: String,
    val female: Boolean = false,
) {
    val unit: MeasureUnit get() = if (format == RecordFormat.MAX_HOLD_SECONDS) MeasureUnit.SECONDS else MeasureUnit.REPS
    val official: Boolean get() = source.official

    /** Up to 1 minute can be attempted live in the app; longer ones are entered by hand (self-reported). */
    val liveAttempt: Boolean get() = format != RecordFormat.MAX_REPS_IN_TIME || (durationSeconds ?: 0) <= 60

    /** Flag emoji from the country code (regional indicator symbols). */
    val flag: String
        get() = country?.uppercase()?.takeIf { it.length == 2 }
            ?.map { flagChar(0x1F1E6 + (it - 'A')) }?.joinToString("") ?: ""
}

/**
 * Bodyweight world records, researched on 16 Dec 2026.
 * Official = Guinness World Records titles; unofficial = calibase.org community records (video-verified, no dates).
 */
object WorldRecords {
    const val DATASET_AS_OF = "2026-12-16"
    const val FOOTER = "Records as of 16 Dec 2026. Long-duration and unofficial results are self-reported."

    private const val MFO = "https://mensfitnessonline.com.au/pull-up-world-records/"
    private const val CALIBASE = "https://calibase.org/records/"
    private val G = RecordSource.OFFICIAL_GUINNESS
    private val C = RecordSource.UNOFFICIAL_CALIBASE
    private val T = RecordFormat.MAX_REPS_IN_TIME
    private val R = RecordFormat.MAX_CONSECUTIVE_REPS
    private val H = RecordFormat.MAX_HOLD_SECONDS

    val all: List<WorldRecord> = listOf(
        // --- official (Guinness) ---
        WorldRecord("pullups_1min", "Pull-ups in 1 minute", T, 60, 90.0, "Yutaro Matsuta", "JP", 2026, G, MFO),
        WorldRecord("pullups_1h", "Pull-ups in 1 hour", T, 3600, 1280.0, "Milos Blagojevic", "RS", 2026, G, MFO),
        WorldRecord(
            "pullups_1h_f", "Pull-ups in 1 hour (female)", T, 3600, 733.0, "Jade Henderson", "AU", 2025, G,
            "https://www.guinnessworldrecords.com/news/2025/10/aussie-police-officer-breaks-long-standing-record-by-doing-over-700-pull-ups-in-an-hour",
            female = true,
        ),
        WorldRecord("pullups_24h", "Pull-ups in 24 hours", T, 86_400, 12_345.0, "Enrique Zapata", "MX", 2026, G, "https://en.wikipedia.org/wiki/Pull-up"),
        WorldRecord("pullups_24h_f", "Pull-ups in 24 hours (female)", T, 86_400, 7_079.0, "Olivia Vinson", "AU", 2025, G, "https://en.wikipedia.org/wiki/Pull-up", female = true),
        WorldRecord("pushups_1min", "Push-ups in 1 minute", T, 60, 152.0, "Glen Tenove", "US", null, G, "https://www.topendsports.com/testing/records/pushups.htm"),
        WorldRecord("pushups_1h", "Push-ups in 1 hour", T, 3600, 4224.0, "Ye Junjun", "CN", 2026, G, "https://www.guinnessworldrecords.com/world-records/most-push-ups-in-one-hour"),
        WorldRecord("muscleups_1h", "Muscle-ups in 1 hour", T, 3600, 402.0, "Xiao Lin", "CN", 2021, G, "https://www.guinnessworldrecords.com/world-records/97759-most-muscle-ups-in-one-hour"),
        WorldRecord("burpees_1min", "Chest-to-ground burpees in 1 minute", T, 60, 38.0, "Philippe Jouan", "CA", 2023, G, "https://en.wikipedia.org/wiki/Burpee_(exercise)"),
        WorldRecord("burpees_1h", "Chest-to-ground burpees in 1 hour", T, 3600, 1078.0, "Juan Martinez", "CO", 2025, G, "https://en.wikipedia.org/wiki/Burpee_(exercise)"),
        WorldRecord("burpees_12h", "Chest-to-ground burpees in 12 hours", T, 43_200, 8523.0, "Joseph Salas", "FR", 2024, G, "https://blog.workouthealthy.com/tommy-vu-burpee-world-record/"),
        WorldRecord("plank", "Abdominal plank", H, null, 34_727.0, "Josef Šálek", "CZ", 2023, G, "https://en.wikipedia.org/wiki/Plank_(exercise)"),
        WorldRecord("plank_f", "Abdominal plank (female)", H, null, 16_211.0, "DonnaJean Wilde", "CA", 2024, G, "https://en.wikipedia.org/wiki/Plank_(exercise)", female = true),
        WorldRecord("lsit", "L-sit hold", H, null, 219.0, "Mostafa Karami", "IR", 2025, G, "https://www.guinnessworldrecords.com/world-records/587124-longest-time-in-an-l-sit-male"),
        // --- unofficial (CaliBase) ---
        WorldRecord("pullups_consecutive", "Consecutive pull-ups (no rest)", R, null, 105.0, "Andrey Isypov", null, null, C, CALIBASE),
        WorldRecord("muscleups_consecutive", "Consecutive muscle-ups", R, null, 32.0, "Max True", null, null, C, CALIBASE),
        WorldRecord("dips_consecutive", "Consecutive dips", R, null, 367.0, "Bartek Kruk", null, null, C, CALIBASE),
        WorldRecord("oap_consecutive", "Consecutive one-arm pull-ups", R, null, 20.0, "Andrey Aleksandrov", null, null, C, CALIBASE),
        WorldRecord("planche_press", "Planche presses", R, null, 17.0, "Viktor Kamenov", null, null, C, CALIBASE),
        WorldRecord("front_lever", "Front lever hold", H, null, 62.0, "Michal Urbanik", null, null, C, CALIBASE),
        WorldRecord("human_flag", "Human flag hold", H, null, 65.0, "Wang Zhonghua", null, null, C, CALIBASE),
        WorldRecord("planche_parallettes", "Full planche on parallettes", H, null, 47.0, "Michele Esposito", null, null, C, CALIBASE),
        WorldRecord("maltese_parallettes", "Maltese on parallettes", H, null, 32.0, "Son Hanma", null, null, C, CALIBASE),
        WorldRecord("dragon_flag", "Dragon flag hold", H, null, 88.0, "David Dwyer", null, null, C, CALIBASE),
    )

    fun byId(id: String): WorldRecord = all.first { it.id == id }
    fun find(id: String?): WorldRecord? = id?.let { i -> all.firstOrNull { it.id == i } }

    /** Assessment / event / duel tests that measure the same thing as a record. */
    fun forTest(test: AssessmentTest): String? = when (test) {
        AssessmentTest.PULL_UPS -> "pullups_consecutive"
        AssessmentTest.DIPS -> "dips_consecutive"
        AssessmentTest.L_SIT -> "lsit"
        else -> null
    }

    /** A workout exercise whose best single round counts toward a record. */
    fun forExercise(exerciseId: String): String? = when (exerciseId) {
        "pullup" -> "pullups_consecutive"
        "bar_dip" -> "dips_consecutive"
        "l_sit" -> "lsit"
        "plank" -> "plank"
        else -> null
    }

    /** Skills whose performance is measured against a record. */
    fun forSkill(skillId: String): String? = when (skillId) {
        "front_lever" -> "front_lever"
        "human_flag" -> "human_flag"
        "full_planche" -> "planche_parallettes"
        "maltese" -> "maltese_parallettes"
        "one_arm_pullup" -> "oap_consecutive"
        "muscle_up" -> "muscleups_consecutive"
        "lsit_20" -> "lsit"
        else -> null
    }
}

/** A supplementary-plane code point as a UTF-16 surrogate pair (no java.lang.Character, so it runs on iOS too). */
internal fun flagChar(cp: Int): String {
    val v = cp - 0x10000
    return charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar()).concatToString()
}
