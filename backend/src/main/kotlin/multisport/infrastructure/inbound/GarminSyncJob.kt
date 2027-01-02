package multisport.infrastructure.inbound

import io.quarkus.scheduler.Scheduled
import io.quarkus.scheduler.Scheduled.ConcurrentExecution
import jakarta.enterprise.context.ApplicationScoped
import multisport.application.CreateGarminSyncAction

@ApplicationScoped
class GarminSyncJob(private val createGarminSyncAction: CreateGarminSyncAction) {

    @Scheduled(cron = "0 30 7,10,21 * * ?", timeZone = "Europe/Warsaw", concurrentExecution = ConcurrentExecution.SKIP)
    fun createGarminSync() = createGarminSyncAction.create()

    // Garmin answered 504 to the runs at half past, so the retries avoid the round times.
    @Scheduled(cron = "0 37,47 7,10,21 * * ?", timeZone = "Europe/Warsaw", concurrentExecution = ConcurrentExecution.SKIP)
    fun createGarminSyncAfterFailure() = createGarminSyncAction.createAfterFailure()
}
