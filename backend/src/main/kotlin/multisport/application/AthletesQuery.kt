package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.load.TrainingStreak
import multisport.infrastructure.outbound.ActivityRepository
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.TimeOffRepository
import java.time.Clock
import java.time.LocalDate

data class AthleteProfile(val name: String, val streak: TrainingStreak)

@ApplicationScoped
class AthletesQuery(
    private val athleteRepository: AthleteRepository,
    private val activityRepository: ActivityRepository,
    private val timeOffRepository: TimeOffRepository,
    private val clock: Clock,
) {

    fun get(): AthleteProfile {
        val athlete = athleteRepository.getAthlete()
        return AthleteProfile(
            name = athlete.name,
            streak = TrainingStreak.of(
                activityDates = activityRepository.getActivityDates(athlete.athleteId),
                timeOff = timeOffRepository.getPeriods(athlete.athleteId).map { it.period },
                today = LocalDate.now(clock),
            ),
        )
    }
}
