package multisport.application

import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.AthleteTestRepository
import multisport.infrastructure.outbound.FakeAnswer
import multisport.infrastructure.outbound.FakeGarmin
import multisport.infrastructure.outbound.FixedClockProducer.Companion.TODAY
import multisport.infrastructure.outbound.GarminActivityRepository
import multisport.infrastructure.outbound.GarminRecoveryRepository
import multisport.infrastructure.outbound.GarminSync
import multisport.infrastructure.outbound.GarminSyncFailure
import multisport.infrastructure.outbound.GarminSyncRepository
import multisport.infrastructure.outbound.TestDatabase
import multisport.jooq.tables.references.ACTIVITIES
import multisport.jooq.tables.references.ACTIVITY_HR_ZONES
import multisport.jooq.tables.references.ACTIVITY_SPLITS
import multisport.jooq.tables.references.DAILY_RECOVERY
import multisport.jooq.tables.references.SPORTS
import org.jooq.DSLContext
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.concurrent.ExecutorService
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class MovingClock(var instant: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneId.of("Europe/Warsaw")
    override fun withZone(zone: ZoneId) = this
    override fun instant(): Instant = instant
}

@QuarkusTest
class CreateGarminSyncActionTest {

    @Inject
    lateinit var testDatabase: TestDatabase

    @Inject
    lateinit var athleteTestRepository: AthleteTestRepository

    @Inject
    lateinit var athleteRepository: AthleteRepository

    @Inject
    lateinit var garminActivityRepository: GarminActivityRepository

    @Inject
    lateinit var garminRecoveryRepository: GarminRecoveryRepository

    @Inject
    lateinit var garminSyncRepository: GarminSyncRepository

    @Inject
    lateinit var executorService: ExecutorService

    @Inject
    lateinit var clock: Clock

    @Inject
    lateinit var dsl: DSLContext

    private lateinit var fakeGarmin: FakeGarmin

    @BeforeEach
    fun reset() {
        testDatabase.clear()
        athleteTestRepository.create()
        fakeGarmin = FakeGarmin()
    }

    @AfterEach
    fun closeFakeGarmin() = fakeGarmin.close()

    @Test
    fun `create fills an empty database with every activity and the recovery since July`() {
        // given
        val firstDay = LocalDate.of(2026, 7, 1)
        fakeGarmin.addActivity(LocalDate.of(2024, 5, 1), FakeGarmin.activity(1, LocalDate.of(2024, 5, 1)))
        fakeGarmin.addActivity(LocalDate.of(2025, 5, 1), FakeGarmin.activity(2, LocalDate.of(2025, 5, 1), "lap_swimming"))
        fakeGarmin.addActivity(TODAY, FakeGarmin.activity(3, TODAY, "pickleball"))
        addRecoveryDay(firstDay)
        addRecoveryDay(TODAY)

        // when
        createGarminSync()

        // then
        assertNull(garminSyncRepository.getLastSync()!!.failure)
        assertEquals(mapOf("1" to "cycling", "2" to "swimming", "3" to "other"), activityIdToSport())
        assertEquals(15, dsl.fetchCount(ACTIVITY_HR_ZONES))
        assertEquals(3, dsl.fetchCount(ACTIVITY_SPLITS))
        assertEquals(listOf(firstDay, TODAY), recoveryDates())
    }

    @Test
    fun `create stores the fields of an activity and no coordinate`() {
        // given
        fakeGarmin.addActivity(TODAY, FakeGarmin.activity(1, TODAY))

        // when
        createGarminSync()

        // then
        val activity = dsl.selectFrom(ACTIVITIES).fetchSingle()
        assertEquals("gravel_cycling", activity.sourceTypeKey)
        assertEquals(TODAY.atTime(9, 0), activity.startTimeLocal)
        assertEquals(OffsetDateTime.parse("${TODAY}T08:00:00Z").toInstant(), activity.startTimeGmt!!.toInstant())
        assertEquals(7000.0, activity.movingDurationS)
        assertEquals(50_000.0, activity.distanceM)
        assertEquals(131f, activity.avgHr)
        assertTrue(activity.sourceRaw!!.data().contains("normPower"))
        assertFalse(activity.sourceRaw!!.data().contains("itude"))
        assertNull(activity.startLat)
    }

    @Test
    fun `create stores the sleep, the HRV and the stats of a day`() {
        // given
        addRecoveryDay(TODAY)

        // when
        createGarminSync()

        // then
        val day = dsl.selectFrom(DAILY_RECOVERY).fetchSingle()
        assertEquals(27_000, day.sleepSeconds)
        assertEquals(OffsetDateTime.parse("${TODAY}T06:10:00Z").toInstant(), day.sleepEnd!!.toInstant())
        assertEquals(80.toShort(), day.sleepScore)
        assertEquals(62f, day.hrvOvernightMs)
        assertEquals("BALANCED", day.hrvStatus)
        assertEquals(50.toShort(), day.restingHr)
        assertEquals(88.toShort(), day.bodyBatteryWake)
        assertEquals(25.toShort(), day.stressAvg)
        assertNotNull(day.sourceRaw)
    }

    @Test
    fun `create reads only the last days again and updates them`() {
        // given
        val newestDay = TODAY.minusDays(1)
        fakeGarmin.addActivity(newestDay, FakeGarmin.activity(1, newestDay))
        addRecoveryDay(newestDay)
        createGarminSync()
        fakeGarmin.close()
        fakeGarmin = FakeGarmin()
        fakeGarmin.addActivity(newestDay, FakeGarmin.activity(1, newestDay, name = "Renamed ride"))

        // when
        createGarminSync()

        // then
        assertEquals(listOf("Renamed ride"), dsl.select(ACTIVITIES.NAME).from(ACTIVITIES).fetch(ACTIVITIES.NAME))
        assertEquals(5, dsl.fetchCount(ACTIVITY_HR_ZONES))
        assertTrue(fakeGarmin.requests.any { it.contains("startDate=${newestDay.minusDays(7)}") })
        assertEquals(
            (-3L..1L).map { newestDay.plusDays(it) },
            fakeGarmin.requests.filter { "calendarDate=" in it }.map { LocalDate.parse(it.substringAfter("calendarDate=")) },
        )
    }

    @Test
    fun `create continues where a stopped sync ended`() {
        // given
        val dates = listOf(LocalDate.of(2024, 5, 1), LocalDate.of(2025, 5, 1), LocalDate.of(2026, 5, 1))
        dates.forEachIndexed { index, date -> fakeGarmin.addActivity(date, FakeGarmin.activity(index + 1L, date)) }
        fakeGarmin.failOn("start=2&", FakeAnswer(429))
        createGarminSync()
        assertEquals(setOf("1", "2"), activityIdToSport().keys)
        assertEquals(GarminSyncFailure.TOO_MANY_REQUESTS, garminSyncRepository.getLastSync()!!.failure)
        fakeGarmin.recover()

        // when
        createGarminSync()

        // then
        assertEquals(setOf("1", "2", "3"), activityIdToSport().keys)
        assertNull(garminSyncRepository.getLastSync()!!.failure)
    }

    @Test
    fun `create saves the failure when Garmin refuses the key`() {
        // given
        fakeGarmin.failOn("/token", FakeAnswer(401))

        // when
        createGarminSync()

        // then
        assertEquals(GarminSyncFailure.KEY_REFUSED, garminSyncRepository.getLastSync()!!.failure)
        assertNull(garminSyncRepository.getLastSuccessAt())
    }

    @Test
    fun `create saves the failure when there is no athlete`() {
        // given
        testDatabase.clear()

        // when
        createGarminSync()

        // then
        assertEquals(GarminSyncFailure.UNEXPECTED, garminSyncRepository.getLastSync()!!.failure)
        assertEquals(emptyList(), fakeGarmin.requests)
    }

    @Test
    fun `create does nothing without a key`() {
        // when
        createGarminSync(apiKey = null)

        // then
        assertNull(garminSyncRepository.getLastSync())
        assertEquals(emptyList(), fakeGarmin.requests)
    }

    @Test
    fun `create does nothing while another sync runs`() {
        // given
        val runningGarminSync = RunningGarminSync().apply { start() }

        // when
        createGarminSyncAction(runningGarminSync = runningGarminSync).create()

        // then
        assertEquals(emptyList(), fakeGarmin.requests)
        assertTrue(runningGarminSync.isRunning)
    }

    @Test
    fun `createAfterFailure syncs again when Garmin was unavailable`() {
        // given
        createLastSync(GarminSyncFailure.GARMIN_UNAVAILABLE)

        // when
        createGarminSyncAction().createAfterFailure()

        // then
        assertNull(garminSyncRepository.getLastSync()!!.failure)
        assertEquals(1, tokenRequestCount())
    }

    @Test
    fun `createAfterFailure does nothing after a good sync or another failure`() {
        // given
        val failures = listOf(
            null,
            GarminSyncFailure.KEY_REFUSED,
            GarminSyncFailure.TOO_MANY_REQUESTS,
            GarminSyncFailure.UNEXPECTED,
        )

        // when
        failures.forEach { failure ->
            createLastSync(failure)
            createGarminSyncAction().createAfterFailure()
        }

        // then
        assertEquals(emptyList(), fakeGarmin.requests)
    }

    @Test
    fun `createInBackground does nothing while another sync runs`() {
        // given
        val runningGarminSync = RunningGarminSync().apply { start() }

        // when
        createGarminSyncAction(runningGarminSync = runningGarminSync).createInBackground()

        // then
        assertEquals(emptyList(), fakeGarmin.requests)
        assertTrue(runningGarminSync.isRunning)
    }

    @Test
    fun `createInBackground does nothing without a key`() {
        // given
        val runningGarminSync = RunningGarminSync()

        // when
        createGarminSyncAction(apiKey = null, runningGarminSync = runningGarminSync).createInBackground()

        // then
        assertFalse(runningGarminSync.isRunning)
        assertNull(garminSyncRepository.getLastSync())
    }

    @Test
    fun `createInBackground refuses a second sync within five minutes, also after a failure`() {
        // given
        val runningGarminSync = RunningGarminSync()
        val createGarminSyncAction = createGarminSyncAction(runningGarminSync = runningGarminSync)
        fakeGarmin.failOn("/token", FakeAnswer(401))
        createGarminSyncAction.createInBackground()
        waitForEnd(runningGarminSync)

        // when
        val exception = assertFailsWith<GarminSyncTooSoonException> { createGarminSyncAction.createInBackground() }

        // then
        assertEquals("Wait 5 minutes between two manual syncs.", exception.message)
        assertEquals(1, tokenRequestCount())
        assertFalse(runningGarminSync.isRunning)
    }

    @Test
    fun `createInBackground starts again after five minutes`() {
        // given
        val movingClock = MovingClock(clock.instant())
        val runningGarminSync = RunningGarminSync()
        val createGarminSyncAction = createGarminSyncAction(runningGarminSync = runningGarminSync, clock = movingClock)
        fakeGarmin.failOn("/token", FakeAnswer(401))
        createGarminSyncAction.createInBackground()
        waitForEnd(runningGarminSync)
        movingClock.instant += Duration.ofMinutes(5)

        // when
        createGarminSyncAction.createInBackground()

        // then
        waitForEnd(runningGarminSync)
        assertEquals(2, tokenRequestCount())
    }

    private fun createGarminSync(apiKey: String? = "test-key") = createGarminSyncAction(apiKey).create()

    private fun createGarminSyncAction(
        apiKey: String? = "test-key",
        runningGarminSync: RunningGarminSync = RunningGarminSync(),
        clock: Clock = this.clock,
    ) = CreateGarminSyncAction(
        athleteRepository,
        fakeGarmin.client(apiKey),
        garminActivityRepository,
        garminRecoveryRepository,
        garminSyncRepository,
        runningGarminSync,
        executorService,
        clock,
    )

    private fun createLastSync(failure: GarminSyncFailure?) =
        garminSyncRepository.create(GarminSync(clock.instant(), clock.instant(), failure))

    private fun tokenRequestCount() = fakeGarmin.requests.count { "/token" in it }

    private fun waitForEnd(runningGarminSync: RunningGarminSync) {
        val deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos()
        while (runningGarminSync.isRunning) {
            check(System.nanoTime() < deadline) { "The sync did not end." }
            Thread.sleep(10)
        }
    }

    private fun addRecoveryDay(date: LocalDate) =
        fakeGarmin.addRecoveryDay(date, FakeGarmin.sleep(date), FakeGarmin.hrv(date), FakeGarmin.stats(date))

    private fun activityIdToSport(): Map<String, String> =
        dsl.select(ACTIVITIES.SOURCE_ACTIVITY_ID, SPORTS.SPORT_KEY)
            .from(ACTIVITIES)
            .join(SPORTS).on(SPORTS.SPORT_ID.eq(ACTIVITIES.SPORT_ID))
            .fetch()
            .associate { it[ACTIVITIES.SOURCE_ACTIVITY_ID]!! to it[SPORTS.SPORT_KEY]!! }

    private fun recoveryDates(): List<LocalDate?> =
        dsl.select(DAILY_RECOVERY.DATE).from(DAILY_RECOVERY).orderBy(DAILY_RECOVERY.DATE).fetch(DAILY_RECOVERY.DATE)
}
