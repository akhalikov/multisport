package multisport.infrastructure.inbound

import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import multisport.engine.Sport
import multisport.engine.load.TimeOffPeriod
import multisport.engine.load.TimeOffType
import multisport.engine.plan.PlannedSession
import multisport.engine.plan.SessionKind
import multisport.infrastructure.outbound.ActivityTestRepository
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.AthleteTestRepository
import multisport.infrastructure.outbound.FixedClockProducer
import multisport.infrastructure.outbound.PlannedSessionRepository
import multisport.infrastructure.outbound.RecoveryTestRepository
import multisport.infrastructure.outbound.TestDatabase
import multisport.infrastructure.outbound.TimeOffRepository
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@QuarkusTest
class TodayResourceTest {

    @Inject
    lateinit var testDatabase: TestDatabase

    @Inject
    lateinit var athleteRepository: AthleteRepository

    @Inject
    lateinit var athleteTestRepository: AthleteTestRepository

    @Inject
    lateinit var activityTestRepository: ActivityTestRepository

    @Inject
    lateinit var recoveryTestRepository: RecoveryTestRepository

    @Inject
    lateinit var plannedSessionRepository: PlannedSessionRepository

    @Inject
    lateinit var timeOffRepository: TimeOffRepository

    @Inject
    lateinit var testSession: TestSession

    @BeforeEach
    fun resetDatabase() {
        testDatabase.clear()
        athleteTestRepository.create()
    }

    @Test
    fun `get returns EASY when the legs are sore after a steady month, and an easy swap for today's quality ride`() {
        // given
        val today = FixedClockProducer.TODAY
        val athlete = athleteRepository.getAthlete()
        val thresholdPowerW = athlete.thresholds.ftpWatts!!.toDouble()
        (1L..35L).forEach { daysAgo ->
            activityTestRepository.create(
                athleteId = athlete.athleteId,
                sourceActivityId = "ride-$daysAgo",
                sport = Sport.CYCLING,
                start = today.minusDays(daysAgo).atTime(7, 0),
                durationS = 1800.0,
                normalizedPowerW = thresholdPowerW,
            )
        }
        recoveryTestRepository.create(athlete.athleteId, today, hrvStatus = "LOW")
        plannedSessionRepository.updateWeek(
            athlete.athleteId, today.minusDays(2),
            listOf(PlannedSession(today, SessionKind.QUALITY_RIDE, 90 * 60, title = "Sweet spot")),
        )

        // when
        val response = testSession.given().queryParam("legsSore", true).get("/api/today")

        // then
        assertEquals(200, response.statusCode)
        val json = response.jsonPath()
        assertEquals("2026-12-02", json.getString("date"))
        assertEquals("EASY", json.getString("verdict"))
        assertEquals(1.0, json.getDouble("acwr"))
        assertEquals(350.0, json.getDouble("acuteTss"))
        assertEquals(350.0, json.getDouble("chronicWeeklyTss"))
        val reasons = json.getList<String>("reasons")
        assertEquals(3, reasons.size)
        assertTrue(reasons.first().startsWith("Body check says the legs are sore."))
        assertTrue(reasons.any { "HRV is below your normal band" in it })
        assertEquals("Sweet spot", json.getString("sessions[0].session.title"))
        assertEquals("GO_EASY", json.getString("sessions[0].call"))
        assertEquals("EASY_RIDE", json.getString("sessions[0].swap.kind"))
        assertEquals(3600, json.getInt("sessions[0].swap.durationS"))
    }

    @Test
    fun `get returns TIME_OFF and calls the session off during an open sickness period`() {
        // given
        val today = FixedClockProducer.TODAY
        val athlete = athleteRepository.getAthlete()
        timeOffRepository.create(athlete.athleteId, TimeOffPeriod(TimeOffType.SICKNESS, today.minusDays(2)))
        plannedSessionRepository.updateWeek(
            athlete.athleteId, today.minusDays(2),
            listOf(PlannedSession(today, SessionKind.QUALITY_RIDE, 90 * 60)),
        )

        // when
        val response = testSession.given().get("/api/today")

        // then
        assertEquals(200, response.statusCode)
        val json = response.jsonPath()
        assertEquals("TIME_OFF", json.getString("verdict"))
        assertEquals(listOf("Time off: sickness since 2026-11-30."), json.getList("reasons"))
        assertEquals("OFF", json.getString("sessions[0].call"))
        assertNull(json.get("sessions[0].swap"))
    }
}
