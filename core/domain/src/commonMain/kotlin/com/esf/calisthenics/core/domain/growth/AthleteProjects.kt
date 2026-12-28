package com.esf.calisthenics.core.domain.growth

import com.esf.calisthenics.core.domain.currentYear
import com.esf.calisthenics.core.domain.elo.EloTitle
import com.esf.calisthenics.core.domain.events.Sponsors
import com.esf.calisthenics.core.domain.skills.SkillCatalog
import com.esf.calisthenics.core.domain.skills.SkillEngine
import com.esf.calisthenics.core.domain.skills.SkillPaths
import com.esf.calisthenics.core.domain.skills.SkillStatus
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AthleteProject
import com.esf.calisthenics.core.model.ProjectCost
import com.esf.calisthenics.core.model.Skill
import com.esf.calisthenics.core.model.SponsorBook

/**
 * The athlete's file for a sponsor: goal, steps, regularity, costs and open accounts. What the app knows is filled in from the
 * athlete's own history, never typed, and the file says where each thing comes from. No money passes through the app, and
 * nothing is promised in exchange.
 */
object AthleteProjects {
    const val MAX_ABOUT = 300
    const val MAX_COSTS = 12
    private const val RECENT_DAYS = 28

    /** One part of the file: the same on the page, in the text and in the PDF. */
    data class Part(val title: String, val lines: List<String>)

    /** Skills the athlete can start on now, then the ones that wait for something. Never a hidden one. */
    fun goals(a: Athlete): List<Skill> = SkillCatalog.skills.filter { SkillPaths.goalMove(it.id) != null }
        .map { it to SkillEngine.status(it, a) }
        .filter { (_, s) -> s != SkillStatus.Unlocked && s != SkillStatus.Hidden }
        .sortedBy { (_, s) -> if (s == SkillStatus.Available) 0 else 1 }.map { it.first }

    fun goal(p: AthleteProject): Skill? = SkillCatalog.skills.firstOrNull { it.id == p.goal && SkillPaths.goalMove(it.id) != null }

    fun write(p: AthleteProject, about: String) = p.copy(about = about.filter { it == '\n' || it >= ' ' }.take(MAX_ABOUT))

    fun addCost(p: AthleteProject, what: String, cents: Long): AthleteProject {
        val w = Sponsors.clean(what, Sponsors.MAX_WHAT)
        return if (w.isEmpty() || cents <= 0 || p.costs.size >= MAX_COSTS) p else p.copy(costs = p.costs + ProjectCost(w, cents))
    }

    fun removeCost(p: AthleteProject, cost: ProjectCost) = p.copy(costs = p.costs - cost)

    /** Only while no amount is written: amounts are never converted. */
    fun currency(p: AthleteProject, code: String) = if (p.costs.isEmpty()) p.copy(book = Sponsors.currency(p.book, code)) else p

    /** Changes the accounts. Another currency would give the costs another price, so it is refused once there are costs. */
    fun accounts(p: AthleteProject, how: (SponsorBook) -> SponsorBook): AthleteProject {
        val new = how(p.book)
        return if (new.currency != p.book.currency && p.costs.isNotEmpty()) p else p.copy(book = new)
    }

    fun needed(p: AthleteProject): Long = p.costs.sumOf { it.cents }

    /** What no sponsor has covered yet. */
    fun missing(p: AthleteProject): Long = (needed(p) - Sponsors.given(p.book)).coerceAtLeast(0)

    fun under18(a: Athlete, year: Int = currentYear()): Boolean? = a.body?.age(year)?.let { it < 18 }

    /** There is something to show, and for a child a parent agreed. */
    fun mayShare(a: Athlete, p: AthleteProject, year: Int = currentYear()): Boolean =
        (goal(p) != null || p.about.isNotBlank()) && (under18(a, year) != true || p.guardianAgreed)

    fun parts(a: Athlete, p: AthleteProject, now: Long): List<Part> = buildList {
        goal(p)?.let { skill ->
            val steps = SkillPaths.of(a, skill.id, now).steps
            add(Part("Goal: ${skill.name}", listOf(skill.requirement, "${steps.count { it.done }} of ${steps.size} steps done") + steps.map { s ->
                "${if (s.done) "[done]" else "[next]"} ${s.exercise.name}: ${s.goal} ${s.exercise.unit.short}" + if (!s.done && s.best != null) " (best so far ${s.best})" else ""
            }))
        }
        if (p.about.isNotBlank()) add(Part("In my words", listOf(p.about.trim())))
        val done = a.workouts.filter { !it.suspicious && it.atMillis <= now }
        add(Part("Training", listOf(
            "Level: ${a.tier.displayName}, ${if (a.verified) "checked in a live circuit" else "not checked yet"}",
            "Elo in the app: ${a.rating} (${EloTitle.of(a.rating).displayName})",
            "Workouts: ${done.count { it.atMillis > now - RECENT_DAYS * DAY_MS }} in the last 4 weeks, ${done.size} in all",
            "Skills unlocked: ${a.unlockedSkills.size}",
        )))
        val code = p.book.currency
        if (p.costs.isNotEmpty()) add(Part("What it costs", p.costs.map { "${it.what}: ${Sponsors.amount(it.cents, code)}" } + "Together: ${Sponsors.amount(needed(p), code)}" + "Not covered yet: ${Sponsors.amount(missing(p), code)}"))
        if (p.book.lines.isNotEmpty()) add(Part("Accounts", Sponsors.lines(p.book)))
    }

    /** Where the facts come from, under every copy of the file. [day]: when it was made. */
    fun note(a: Athlete, day: String): String =
        "Written by ${a.name.ifBlank { "the athlete" }} with ESF Calisthenics, $day. Level, steps and workouts come from the athlete's phone, the rest is typed by the athlete. " +
            "ESF doesn't check the accounts, never moves money and is not part of any agreement."

    fun report(a: Athlete, p: AthleteProject, now: Long, day: String): String =
        "${a.name.ifBlank { "Athlete" }}, calisthenics\n\n" + parts(a, p, now).joinToString("\n\n") { it.title.uppercase() + "\n" + it.lines.joinToString("\n") } + "\n\n" + note(a, day)
}
