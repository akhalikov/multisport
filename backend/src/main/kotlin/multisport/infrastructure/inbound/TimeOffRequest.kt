package multisport.infrastructure.inbound

import multisport.engine.load.TimeOffType
import java.time.LocalDate

data class TimeOffRequest(
    val type: TimeOffType,
    val firstDay: LocalDate,
    val lastDay: LocalDate? = null,
    val note: String? = null,
)
