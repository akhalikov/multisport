package multisport.infrastructure.inbound

import multisport.application.GateConfirmation

object GateConfirmationMapper {

    fun toResponse(gateConfirmation: GateConfirmation) = GateConfirmationResponse(
        gateKey = gateConfirmation.gateKey,
        confirmedOn = gateConfirmation.confirmedOn,
    )
}
