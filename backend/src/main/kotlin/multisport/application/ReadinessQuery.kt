package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.load.Readiness
import multisport.engine.load.ReadinessCalculator
import multisport.engine.plan.DailyCall
import multisport.engine.plan.SessionCall
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.PlannedSessionRepository
import multisport.infrastructure.outbound.RecoveryRepository
import multisport.infrastructure.outbound.TimeOffRepository
import java.time.Clock
import java.time.LocalDate

data class ReadinessToday(val readiness: Readiness, val sessionCalls: List<SessionCall>)

@ApplicationScoped
class ReadinessQuery(
    private val athleteRepository: AthleteRepository,
    private val recoveryRepository: RecoveryRepository,
    private val plannedSessionRepository: PlannedSessionRepository,
    private val timeOffRepository: TimeOffRepository,
    private val dailyTss: DailyTss,
    private val clock: Clock,
) {

    data class Params(val legsSore: Boolean?)

    fun get(params: Params): ReadinessToday {
        val athlete = athleteRepository.getAthlete()
        val today = LocalDate.now(clock)
        val readiness = ReadinessCalculator.compute(
            today = today,
            dailyTss = dailyTss.get(athlete),
            recovery = recoveryRepository.getRecoveryDays(athlete.athleteId),
            legsSore = params.legsSore,
            timeOff = timeOffRepository.getPeriods(athlete.athleteId).map { it.period },
        )
        val sessionsToday = plannedSessionRepository.getSessions(athlete.athleteId, today, today)
        return ReadinessToday(readiness, DailyCall.of(readiness.verdict, sessionsToday))
    }
}
