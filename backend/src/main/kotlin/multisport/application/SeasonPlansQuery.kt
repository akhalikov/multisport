package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.goals.ArturGoalStack
import multisport.engine.goals.Goal
import multisport.engine.plan.ArturSeason
import multisport.engine.plan.Finding
import multisport.engine.plan.SeasonPlan
import multisport.engine.plan.SeasonPlanner
import multisport.engine.plan.SeasonValidator
import java.time.Clock
import java.time.LocalDate

data class ValidatedSeasonPlan(val plan: SeasonPlan, val findings: List<Finding>, val goals: List<Goal>)

@ApplicationScoped
class SeasonPlansQuery(private val clock: Clock) {

    fun get(): ValidatedSeasonPlan {
        // The ramp and the recovery weeks count from block A1, so plan from there and keep only the weeks from now on.
        val seasonPlan = ArturSeason.plan(ArturSeason.blocks().first().from)
        val currentWeekStart = SeasonPlanner.monday(LocalDate.now(clock))
        val weeksFromCurrentWeek = seasonPlan.weeks.filter { !it.weekStart.isBefore(currentWeekStart) }
        return ValidatedSeasonPlan(
            plan = seasonPlan.copy(weeks = weeksFromCurrentWeek),
            findings = SeasonValidator.validate(seasonPlan, ArturGoalStack.stack),
            goals = ArturGoalStack.stack.ordered,
        )
    }
}
