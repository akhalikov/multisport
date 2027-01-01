package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.TimeOffRepository

@ApplicationScoped
class DeleteTimeOffAction(
    private val athleteRepository: AthleteRepository,
    private val timeOffRepository: TimeOffRepository,
) {

    data class Params(val periodId: Long)

    fun delete(params: Params) {
        val athlete = athleteRepository.getAthlete()
        val isDeleted = timeOffRepository.delete(athlete.athleteId, params.periodId)
        if (!isDeleted) throw TimeOffNotFoundException(params.periodId)
    }
}
