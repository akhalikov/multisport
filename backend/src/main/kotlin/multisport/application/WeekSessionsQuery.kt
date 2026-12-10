package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.plan.PlannedWeek
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.PlannedSessionRepository
import java.time.DayOfWeek
import java.time.LocalDate

@ApplicationScoped
class WeekSessionsQuery(
    private val athleteRepository: AthleteRepository,
    private val plannedSessionRepository: PlannedSessionRepository,
) {

    data class Params(val weekStart: LocalDate)

    fun get(params: Params): PlannedWeek {
        val weekStart = params.weekStart
        if (weekStart.dayOfWeek != DayOfWeek.MONDAY) throw InvalidWeekException("$weekStart is not a Monday.")

        val athlete = athleteRepository.getAthlete()
        val sessions = plannedSessionRepository.getSessions(athlete.athleteId, weekStart.minusDays(1), weekStart.plusDays(6))
        val (sessionsDayBefore, sessionsInWeek) = sessions.partition { it.date.isBefore(weekStart) }
        return PlannedWeek.of(weekStart, sessionsInWeek, sessionsDayBefore)
    }
}
