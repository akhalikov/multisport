package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import jakarta.transaction.Transactional
import multisport.engine.plan.PlannedSession
import multisport.engine.plan.PlannedWeek
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.PlannedSessionRepository
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate

@ApplicationScoped
class CreateWeekSessionsAction(
    private val athleteRepository: AthleteRepository,
    private val plannedSessionRepository: PlannedSessionRepository,
    private val clock: Clock,
) {

    data class Params(val weekStart: LocalDate, val sessions: List<PlannedSession>)

    @Transactional
    fun create(params: Params): PlannedWeek {
        val weekStart = params.weekStart
        val weekEnd = weekStart.plusDays(6)
        if (weekStart.dayOfWeek != DayOfWeek.MONDAY) throw InvalidWeekException("$weekStart is not a Monday.")
        if (weekEnd.isBefore(LocalDate.now(clock))) throw InvalidWeekException("The week of $weekStart is over. Plan this week or a later one.")
        val problems = params.sessions.flatMap { session ->
            val outsideWeek = session.date.isBefore(weekStart) || session.date.isAfter(weekEnd)
            (if (outsideWeek) listOf("${session.date} is not in the week of $weekStart.") else emptyList()) + session.shapeProblems()
        }
        if (problems.isNotEmpty()) throw InvalidWeekException(problems.joinToString(" "))

        val athlete = athleteRepository.getAthlete()
        val dayBefore = weekStart.minusDays(1)
        val sessionsDayBefore = plannedSessionRepository.getSessions(athlete.athleteId, dayBefore, dayBefore)
        val plannedWeek = PlannedWeek.of(weekStart, params.sessions, sessionsDayBefore)
        if (plannedWeek.isBreakingRules) throw WeekBreaksRulesException(plannedWeek.findings)

        plannedSessionRepository.updateWeek(athlete.athleteId, weekStart, params.sessions)
        return plannedWeek
    }
}
