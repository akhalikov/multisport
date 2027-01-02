package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.GarminActivityRepository
import multisport.infrastructure.outbound.GarminClient
import multisport.infrastructure.outbound.GarminException
import multisport.infrastructure.outbound.GarminRecoveryDay
import multisport.infrastructure.outbound.GarminRecoveryRepository
import multisport.infrastructure.outbound.GarminSync
import multisport.infrastructure.outbound.GarminSyncFailure
import multisport.infrastructure.outbound.GarminSyncRepository
import org.jboss.logging.Logger
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.ExecutorService

@ApplicationScoped
class CreateGarminSyncAction(
    private val athleteRepository: AthleteRepository,
    private val garminClient: GarminClient,
    private val garminActivityRepository: GarminActivityRepository,
    private val garminRecoveryRepository: GarminRecoveryRepository,
    private val garminSyncRepository: GarminSyncRepository,
    private val runningGarminSync: RunningGarminSync,
    private val executorService: ExecutorService,
    private val clock: Clock,
) {
    @Volatile
    private var lastManualStartAt: Instant? = null

    fun create() {
        if (garminClient.hasApiKey() && runningGarminSync.start()) createAndEnd()
    }

    fun createAfterFailure() {
        if (garminSyncRepository.getLastSync()?.failure == GarminSyncFailure.GARMIN_UNAVAILABLE) create()
    }

    // The first sync takes minutes, too long for one HTTP request.
    fun createInBackground() {
        if (!garminClient.hasApiKey() || runningGarminSync.isRunning) return

        val now = clock.instant()
        if (lastManualStartAt?.plus(MANUAL_SYNC_PAUSE)?.isAfter(now) == true) {
            throw GarminSyncTooSoonException(MANUAL_SYNC_PAUSE)
        }
        if (!runningGarminSync.start()) return
        lastManualStartAt = now
        executorService.execute(::createAndEnd)
    }

    private fun createAndEnd() {
        try {
            createGarminSync()
        } finally {
            runningGarminSync.end()
        }
    }

    private fun createGarminSync() {
        val startedAt = clock.instant()
        val failure = try {
            val athleteId = athleteRepository.getAthlete().athleteId
            val accessToken = garminClient.createAccessToken()
            createActivities(athleteId, accessToken)
            createRecoveryDays(athleteId, accessToken)
            null
        } catch (exception: GarminException) {
            exception.failure
        } catch (exception: Exception) {
            logger.error("The Garmin sync stopped.", exception)
            GarminSyncFailure.UNEXPECTED
        }
        garminSyncRepository.create(GarminSync(startedAt, clock.instant(), failure))
    }

    // Oldest first and saved one by one: a sync that stops leaves no gap, because the next one starts at the newest row.
    private fun createActivities(athleteId: Short, accessToken: String) {
        val from = garminActivityRepository.getNewestDate(athleteId)?.minusDays(ACTIVITY_DAYS_READ_AGAIN)
        var offset = 0
        while (true) {
            val activities = garminClient.getActivities(accessToken, from, offset)
            if (activities.isEmpty()) return
            activities.forEach { garminActivityRepository.createOrUpdate(athleteId, it) }
            offset += activities.size
        }
    }

    private fun createRecoveryDays(athleteId: Short, accessToken: String) {
        val today = LocalDate.now(clock)
        var from = garminRecoveryRepository.getNewestDate(athleteId)?.minusDays(RECOVERY_DAYS_READ_AGAIN) ?: FIRST_RECOVERY_DAY
        while (!from.isAfter(today)) {
            val to = minOf(from.plusDays(RECOVERY_DAYS_PER_REQUEST - 1), today)
            val dateToSleep = garminClient.getDateToSleep(accessToken, from, to)
            val dateToHrv = garminClient.getDateToHrv(accessToken, from, to)
            for (date in from.datesUntil(to.plusDays(1))) {
                val stats = garminClient.getDailyStats(accessToken, date)
                garminRecoveryRepository.createOrUpdate(
                    athleteId,
                    GarminRecoveryDay(date, dateToSleep[date], dateToHrv[date], stats),
                )
            }
            from = to.plusDays(1)
        }
    }

    private companion object {
        const val ACTIVITY_DAYS_READ_AGAIN = 7L
        const val RECOVERY_DAYS_READ_AGAIN = 3L

        // Garmin allows 31 days for sleep.
        const val RECOVERY_DAYS_PER_REQUEST = 28L
        val MANUAL_SYNC_PAUSE: Duration = Duration.ofMinutes(5)
        val FIRST_RECOVERY_DAY: LocalDate = LocalDate.of(2026, 7, 1)
        val logger: Logger = Logger.getLogger(CreateGarminSyncAction::class.java)
    }
}
