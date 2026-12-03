package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.load.Readiness
import multisport.engine.load.ReadinessCalculator
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.RecoveryRepository
import java.time.Clock
import java.time.LocalDate

@ApplicationScoped
class ReadinessQuery(
    private val athleteRepository: AthleteRepository,
    private val recoveryRepository: RecoveryRepository,
    private val dailyTss: DailyTss,
    private val clock: Clock,
) {

    data class Params(val legsSore: Boolean?)

    fun get(params: Params): Readiness {
        val athlete = athleteRepository.getAthlete()
        return ReadinessCalculator.compute(
            today = LocalDate.now(clock),
            dailyTss = dailyTss.get(athlete),
            recovery = recoveryRepository.getRecoveryDays(athlete.athleteId),
            legsSore = params.legsSore,
        )
    }
}
