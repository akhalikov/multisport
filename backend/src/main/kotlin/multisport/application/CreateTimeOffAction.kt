package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.load.TimeOffPeriod
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.StoredTimeOffPeriod
import multisport.infrastructure.outbound.TimeOffRepository
import java.time.Clock
import java.time.LocalDate

@ApplicationScoped
class CreateTimeOffAction(
    private val athleteRepository: AthleteRepository,
    private val timeOffRepository: TimeOffRepository,
    private val clock: Clock,
) {

    data class Params(val period: TimeOffPeriod)

    fun create(params: Params): StoredTimeOffPeriod {
        val period = params.period
        period.dateProblem(LocalDate.now(clock))?.let { throw InvalidTimeOffException(it) }

        val athlete = athleteRepository.getAthlete()
        timeOffRepository.getPeriods(athlete.athleteId)
            .firstOrNull { it.period.type == period.type && it.period.overlaps(period) }
            ?.let { throw TimeOffOverlapException(it.period) }
        return timeOffRepository.create(athlete.athleteId, period)
    }
}
