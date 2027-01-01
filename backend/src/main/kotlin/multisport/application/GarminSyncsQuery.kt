package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import multisport.infrastructure.outbound.GarminClient
import multisport.infrastructure.outbound.GarminSync
import multisport.infrastructure.outbound.GarminSyncRepository
import java.time.Instant

data class GarminSyncOverview(val isEnabled: Boolean, val lastSync: GarminSync?, val lastSuccessAt: Instant?)

@ApplicationScoped
class GarminSyncsQuery(
    private val garminClient: GarminClient,
    private val garminSyncRepository: GarminSyncRepository,
) {

    fun get() = GarminSyncOverview(
        isEnabled = garminClient.hasApiKey(),
        lastSync = garminSyncRepository.getLastSync(),
        lastSuccessAt = garminSyncRepository.getLastSuccessAt(),
    )
}
