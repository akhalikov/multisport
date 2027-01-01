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
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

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

    private fun createGarminSync(apiKey: String? = "test-key") = CreateGarminSyncAction(
        athleteRepository,
        fakeGarmin.client(apiKey),
        garminActivityRepository,
        garminRecoveryRepository,
        garminSyncRepository,
        clock,
    ).create()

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
