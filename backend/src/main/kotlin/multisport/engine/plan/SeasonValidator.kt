package multisport.engine.plan

import multisport.engine.goals.GoalPriority
import multisport.engine.goals.GoalStack
import kotlin.math.abs

// Hard limits for any season plan — the planner's, a person's or an LLM's.
object SeasonValidator {
    private const val MAX_RAMP = 1.10
    // An 8 km easy run or a 45-min technique swim fits in an hour, with margin.
    private const val CONDITION_HOURS_PER_SESSION = 1.0

    fun validate(plan: SeasonPlan, stack: GoalStack): List<Finding> {
        val findings = mutableListOf<Finding>()
        var lastLoadHours: Double? = null
        var loadWeekStreak = 0
        val aRaceWeekStarts = stack.goals.filter { it.priority == GoalPriority.A }.map { SeasonPlanner.monday(it.date) }.toSet()

        for ((weekPosition, week) in plan.weeks.withIndex()) {
            when (week.type) {
                WeekType.LOAD -> {
                    loadWeekStreak++
                    if (loadWeekStreak > SeasonPlanner.LOAD_WEEKS_PER_CYCLE) {
                        findings += Finding(Severity.ERROR, "recovery-cadence", week.weekStart,
                            "Week ${week.index}: load week $loadWeekStreak in a row. Insert a recovery week after ${SeasonPlanner.LOAD_WEEKS_PER_CYCLE}.")
                    }
                    if (lastLoadHours != null && week.targetHours > lastLoadHours * MAX_RAMP + 0.05) {
                        findings += Finding(Severity.ERROR, "ramp", week.weekStart,
                            "Week ${week.index}: ${week.targetHours} h is more than +10% on the last load week ($lastLoadHours h).")
                    }
                    lastLoadHours = week.targetHours
                }
                WeekType.RECOVERY, WeekType.TAPER -> loadWeekStreak = 0
                WeekType.RACE -> {
                    loadWeekStreak = 0
                    if (week.weekStart in aRaceWeekStarts) lastLoadHours = null
                }
            }

            if (week.targetHours > SeasonPlanner.MAX_WEEK_HOURS) {
                findings += Finding(Severity.ERROR, "max-hours", week.weekStart,
                    "Week ${week.index}: ${week.targetHours} h is over the ${SeasonPlanner.MAX_WEEK_HOURS} h ceiling.")
            }
            if (abs(week.sportHours.total - week.targetHours) > 0.3) {
                findings += Finding(Severity.WARNING, "split-sum", week.weekStart,
                    "Week ${week.index}: sports add up to ${"%.1f".format(week.sportHours.total)} h, target is ${week.targetHours} h.")
            }

            stack.condition?.takeIf { !week.weekStart.isAfter(it.until) }?.let { condition ->
                if (week.sportHours.run > condition.maxRunsPerWeek * CONDITION_HOURS_PER_SESSION) {
                    findings += Finding(Severity.ERROR, "condition-run", week.weekStart,
                        "Week ${week.index}: ${week.sportHours.run} h of running before ${condition.until}. The condition allows ${condition.maxRunsPerWeek} easy runs of up to ${condition.maxRunKm} km.")
                }
                if (week.sportHours.swim > condition.maxSwimsPerWeek * CONDITION_HOURS_PER_SESSION) {
                    findings += Finding(Severity.ERROR, "condition-swim", week.weekStart,
                        "Week ${week.index}: ${week.sportHours.swim} h of swimming before ${condition.until}. The condition allows ${condition.maxSwimsPerWeek} technique sessions.")
                }
            }

            if (week.weekStart in aRaceWeekStarts) {
                if (week.type != WeekType.RACE) {
                    findings += Finding(Severity.ERROR, "race-week", week.weekStart, "Week ${week.index} holds an A-race but is not a race week.")
                }
                val weekBefore = plan.weeks.getOrNull(weekPosition - 1)
                if (weekBefore != null && weekBefore.type !in setOf(WeekType.TAPER, WeekType.RACE)) {
                    findings += Finding(Severity.ERROR, "taper", weekBefore.weekStart, "Week ${weekBefore.index}: the week before an A-race must be a taper.")
                }
            }
        }
        return findings
    }
}
