package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.StoredTimeOffPeriod
import multisport.infrastructure.outbound.TimeOffRepository

@ApplicationScoped
class TimeOffPeriodsQuery(
    private val athleteRepository: AthleteRepository,
    private val timeOffRepository: TimeOffRepository,
) {

    fun get(): List<StoredTimeOffPeriod> = timeOffRepository.getPeriods(athleteRepository.getAthlete().athleteId)
}
