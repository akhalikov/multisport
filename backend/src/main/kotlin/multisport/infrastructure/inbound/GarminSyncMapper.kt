package multisport.infrastructure.inbound

import multisport.application.GarminSyncOverview

object GarminSyncMapper {

    fun toResponse(garminSyncOverview: GarminSyncOverview) = GarminSyncResponse(
        enabled = garminSyncOverview.isEnabled,
        running = garminSyncOverview.isRunning,
        lastSyncAt = garminSyncOverview.lastSync?.finishedAt,
        lastFailure = garminSyncOverview.lastSync?.failure?.name,
        lastSuccessAt = garminSyncOverview.lastSuccessAt,
    )
}
