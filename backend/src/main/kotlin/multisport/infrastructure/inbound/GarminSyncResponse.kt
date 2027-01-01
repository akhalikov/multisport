package multisport.infrastructure.inbound

import java.time.Instant

data class GarminSyncResponse(
    val enabled: Boolean,
    val running: Boolean,
    val lastSyncAt: Instant?,
    val lastFailure: String?,
    val lastSuccessAt: Instant?,
)
