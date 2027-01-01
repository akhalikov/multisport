package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.load.TimeOffPeriod
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.StoredTimeOffPeriod
import multisport.infrastructure.outbound.TimeOffRepository
import java.time.Clock
import java.time.LocalDate

@ApplicationScoped
class UpdateTimeOffAction(
    private val athleteRepository: AthleteRepository,
    private val timeOffRepository: TimeOffRepository,
    private val clock: Clock,
) {

    data class Params(val periodId: Long, val period: TimeOffPeriod)

    fun update(params: Params): StoredTimeOffPeriod {
        val (periodId, period) = params
        period.dateProblem(LocalDate.now(clock))?.let { throw InvalidTimeOffException(it) }

        val athlete = athleteRepository.getAthlete()
        val (samePeriod, otherPeriods) = timeOffRepository.getPeriods(athlete.athleteId).partition { it.periodId == periodId }
        if (samePeriod.isEmpty()) throw TimeOffNotFoundException(periodId)
        otherPeriods
            .firstOrNull { it.period.type == period.type && it.period.overlaps(period) }
            ?.let { throw TimeOffOverlapException(it.period) }

        val updatedPeriod = StoredTimeOffPeriod(periodId, period)
        timeOffRepository.update(athlete.athleteId, updatedPeriod)
        return updatedPeriod
    }
}
