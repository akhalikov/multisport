package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.load.DailyLoad
import multisport.infrastructure.outbound.ActivityRepository
import multisport.infrastructure.outbound.Athlete
import multisport.infrastructure.outbound.RecoveryRepository
import java.time.LocalDate

@ApplicationScoped
class DailyTss(
    private val activityRepository: ActivityRepository,
    private val recoveryRepository: RecoveryRepository,
) {

    // TSS depends on the thresholds, so it is computed on every read and never stored.
    fun get(athlete: Athlete): Map<LocalDate, Double> {
        val thresholds = athlete.thresholds.copy(restingHrBpm = recoveryRepository.getRestingHr(athlete.athleteId))
        return DailyLoad.tssByDate(activityRepository.getDatedActivityLoads(athlete.athleteId), thresholds)
    }
}
