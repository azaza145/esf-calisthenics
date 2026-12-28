package com.esf.calisthenics.core.domain.body

import com.esf.calisthenics.core.domain.training.GearFit
import com.esf.calisthenics.core.domain.training.JointCare
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.BodyGoal
import com.esf.calisthenics.core.model.Domain
import com.esf.calisthenics.core.model.Exercise
import com.esf.calisthenics.core.model.MeasureUnit

/** Something few athletes know, with where it comes from. [goals] empty: for everybody. */
data class Secret(val title: String, val text: String, val source: String, val url: String, val goals: Set<BodyGoal> = emptySet())

/** One step of waking up a muscle. */
data class WakeStep(val title: String, val text: String, val seconds: Int)

object MuscleSecrets {
    val all: List<Secret> = listOf(
        Secret(
            "Feel it on light sets, forget it on heavy ones",
            "Thinking of a muscle makes it work harder up to about 60% of your maximum. At 80% it no longer does. So squeeze and feel in the warm-up and on easy sets, and on hard reps think only of moving the bar or the floor.",
            "Calatayud and others, 2016, 18 trained men", "https://pubmed.ncbi.nlm.nih.gov/26700744/", setOf(BodyGoal.BIGGER, BodyGoal.CONTROL),
        ),
        Secret(
            "Squeezing grew the arms, not the legs",
            "Over 8 weeks, beginners told to squeeze the muscle grew their biceps by 12.4%. Those told to just move the weight: 6.9%. For the front of the thighs it made no difference.",
            "Schoenfeld and others, 2018, 30 students", "https://www.lookgreatnaked.com/blog/the-mind-muscle-connection-a-key-to-maximizing-growth/", setOf(BodyGoal.BIGGER, BodyGoal.CONTROL),
        ),
        Secret(
            "For strength, look outside your body",
            "\"Push the floor away\" beats \"use your chest\" when you go for strength. Ten studies together: people are stronger at once when they think of the movement and not of the muscle.",
            "Grgic and others, 2021", "https://pmc.ncbi.nlm.nih.gov/articles/PMC8622562/", setOf(BodyGoal.STRONGER),
        ),
        Secret(
            "Your helpers train too",
            "A pull-up is a full set for the lats and about half a set for the biceps. Counted this way, training volume explains growth and strength best. Next Move counts like this.",
            "Pelland and others, 2024, 67 studies", "https://sportrxiv.org/index.php/server/preprint/view/460",
        ),
        Secret(
            "Strength likes more days, not longer days",
            "With the same work, spreading it over more days makes you stronger. For size it hardly matters. More sets help both, but each extra set helps less than the one before.",
            "Pelland and others, 2024", "https://sportrxiv.org/index.php/server/preprint/view/460", setOf(BodyGoal.STRONGER),
        ),
        Secret(
            "Tendons only listen to heavy work",
            "Loads above 70% of your maximum made tendons stiffer and stronger. Lighter ones did almost nothing, whatever the exercise. Give it 12 weeks or more: tendons are slower than muscles, and straight-arm skills live on them.",
            "Bohm and others, 2015, 27 studies", "https://pmc.ncbi.nlm.nih.gov/articles/PMC4532714/", setOf(BodyGoal.STRONGER),
        ),
        Secret(
            "Five minutes a week make you supple",
            "About 5 minutes of stretching a week for a muscle, spread over 5 days, is what makes a difference. One long session is not better: 1 minute a day wins.",
            "Thomas and others, 2018, 23 studies", "https://pubmed.ncbi.nlm.nih.gov/29506306/", setOf(BodyGoal.CONTROL),
        ),
        Secret(
            "Rings ask more from the same dip",
            "Ring dips made the chest, the lats and the biceps work harder than bar dips. Bench dips push the shoulder to the end of its range: they are easy on the muscles, not on the joint.",
            "McKenzie and others, 2022", "https://pmc.ncbi.nlm.nih.gov/articles/PMC9603242/", setOf(BodyGoal.STRONGER, BodyGoal.BIGGER),
        ),
        Secret(
            "The step-up is the king of the glutes",
            "In a review of 16 studies, step-ups made the glutes work harder than hip thrusts, deadlifts and squats. All you need is a bench.",
            "Krause Neto and others, 2020", "https://pmc.ncbi.nlm.nih.gov/articles/PMC7039033/",
        ),
        Secret(
            "One exercise cuts hamstring injuries in half",
            "Teams that did nordic curls had 51% fewer hamstring injuries. Start with 3 slow reps, twice a week.",
            "Van Dyk and others, 2019, 8,459 athletes", "https://bjsm.bmj.com/content/early/2019/02/26/bjsports-2018-100045.long",
        ),
        Secret(
            "Work deep, where the muscle is long",
            "Reps where the muscle is stretched may build more than reps at the top. The studies don't all agree, but nobody lost by going deep: full squats, deep push-ups, heels under the step.",
            "Wolf and others, 2025, 8 studies", "https://pmc.ncbi.nlm.nih.gov/articles/PMC12869050/", setOf(BodyGoal.BIGGER),
        ),
        Secret(
            "The planche is an arm exercise too",
            "Seven ring gymnasts were measured in a planche. The front shoulders, the biceps and the boxer's muscle did most of the work, more than the chest.",
            "Rosaci and others, 2025", "https://pmc.ncbi.nlm.nih.gov/articles/PMC12097699/",
        ),
    )

    /** One a day, the ones for the athlete's goal more often. */
    fun ofDay(goal: BodyGoal, day: Long): Secret {
        val mine = all.filter { goal in it.goals }
        val list = if (day % 3 != 2L && mine.isNotEmpty()) mine else all
        return list[(day / 3 * 2 + day % 3).mod(list.size.toLong()).toInt()]
    }

    /**
     * Waking up a muscle on its own, before the big exercise: find it, squeeze it, move it slowly. Light on purpose, because
     * attention only reaches a muscle at light loads (see the first secret).
     */
    fun wake(muscle: String, a: Athlete): List<WakeStep> {
        val m = Anatomy.of(muscle)
        val slow = slowMove(muscle, a)
        return listOfNotNull(
            WakeStep("Find it", "Put a hand on it if you can. ${m.feel}", 30),
            WakeStep("Squeeze it alone", "Squeeze for 5 seconds at a third of your force, let go for 5. Everything around it stays soft, the face too.", 50),
            WakeStep("Hold and breathe", "Half force now. Hold and keep breathing out slowly.", 20),
            slow?.let {
                if (it.unit == MeasureUnit.SECONDS) WakeStep("Hold it light: ${it.name}", "${it.cue}. An easy hold: think only of the ${m.name.lowercase()}.", 30)
                else WakeStep("Move it slowly: ${it.name}", "${it.cue}. 3 seconds down, stop for 1, feel the ${m.name.lowercase()} on the way up. Stop long before it gets hard.", 45)
            },
        )
    }

    /** The easiest move the athlete can do in which [muscle] does the work. */
    fun slowMove(muscle: String, a: Athlete): Exercise? = moves(muscle, a).filter { it.domain != Domain.ENDURANCE }.minByOrNull { it.level }

    /** The moves for [muscle] that fit the athlete: their level, equipment and sore joints. Best first. */
    fun moves(muscle: String, a: Athlete): List<Exercise> {
        val gear = GearFit.of(a); val care = JointCare.of(a)
        val all = MuscleWork.movesFor(muscle)
        val top = all.maxOfOrNull { it.second } ?: return emptyList()
        return all.filter { (x, w) -> w >= minOf(top, MuscleWork.HELPER) && x.level <= a.tier && gear.can(x) && care.easy(x) }
            .sortedWith(compareByDescending<Pair<Exercise, Double>> { it.second }.thenByDescending { it.first.level })
            .map { it.first }
    }
}
