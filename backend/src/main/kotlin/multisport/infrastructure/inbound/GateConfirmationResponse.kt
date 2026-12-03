package multisport.infrastructure.inbound

import java.time.LocalDate

data class GateConfirmationResponse(val gateKey: String, val confirmedOn: LocalDate)
