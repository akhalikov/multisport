package multisport.engine.plan

import multisport.engine.Sport
import multisport.engine.goals.ArturGoalStack
import multisport.engine.roundedTo
import java.time.LocalDate

/** A week of planned sessions, its week in the season plan (null outside the season) and its broken rules. */
data class PlannedWeek(
    val weekStart: LocalDate,
    val seasonWeek: PlanWeek?,
    val sessions: List<PlannedSession>,
    val findings: List<Finding>,
) {
    val isBreakingRules: Boolean get() = findings.any { it.severity == Severity.ERROR }

    // A brick counts as bike: its run part has no duration of its own.
    val plannedHours: SportHours
        get() {
            fun hours(sport: Sport) = (sessions.filter { it.sport == sport }.sumOf { it.durationS } / 3600.0).roundedTo(1)
            return SportHours(
                swim = hours(Sport.SWIMMING),
                bike = hours(Sport.CYCLING),
                run = hours(Sport.RUNNING),
                strength = hours(Sport.STRENGTH),
            )
        }

    companion object {
        /** [sessionsDayBefore]: the Sunday before is checked too, so a Sunday leg lift counts against Monday. */
        fun of(weekStart: LocalDate, sessions: List<PlannedSession>, sessionsDayBefore: List<PlannedSession>): PlannedWeek {
            val seasonWeek = ArturSeason.week(weekStart)
            val findings = WeekValidator.validate(
                weekStart = weekStart,
                sessions = sessionsDayBefore + sessions,
                weekType = seasonWeek?.type ?: WeekType.LOAD,
                condition = ArturGoalStack.CONDITION,
            )
            return PlannedWeek(weekStart, seasonWeek, sessions, findings)
        }
    }
}
