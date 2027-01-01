package multisport.infrastructure.inbound

import multisport.infrastructure.outbound.StoredTimeOffPeriod

object TimeOffMapper {

    fun toResponse(storedPeriod: StoredTimeOffPeriod) = TimeOffResponse(
        id = storedPeriod.periodId,
        type = storedPeriod.period.type.name,
        allowsTraining = storedPeriod.period.type.allowsTraining,
        firstDay = storedPeriod.period.firstDay,
        lastDay = storedPeriod.period.lastDay,
        note = storedPeriod.period.note,
    )
}
