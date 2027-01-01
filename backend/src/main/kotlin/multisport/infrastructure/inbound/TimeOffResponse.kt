package multisport.infrastructure.inbound

import java.time.LocalDate

data class TimeOffResponse(
    val id: Long,
    val type: String,
    val allowsTraining: Boolean,
    val firstDay: LocalDate,
    val lastDay: LocalDate?,
    val note: String?,
)
