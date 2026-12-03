package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.goals.ArturGoalStack
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.GateConfirmationRepository
import java.time.Clock
import java.time.LocalDate

data class GateConfirmation(val gateKey: String, val confirmedOn: LocalDate)

@ApplicationScoped
class CreateGateConfirmationAction(
    private val athleteRepository: AthleteRepository,
    private val gateConfirmationRepository: GateConfirmationRepository,
    private val clock: Clock,
) {

    data class Params(val gateKey: String)

    fun create(params: Params): GateConfirmation {
        if (ArturGoalStack.GATES.none { it.key == params.gateKey }) throw GateNotFoundException(params.gateKey)

        val athlete = athleteRepository.getAthlete()
        val confirmedOn = LocalDate.now(clock)
        val isCreated = gateConfirmationRepository.create(athlete.athleteId, params.gateKey, confirmedOn)
        if (!isCreated) throw GateAlreadyConfirmedException(params.gateKey)
        return GateConfirmation(params.gateKey, confirmedOn)
    }
}
