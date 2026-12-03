package multisport.infrastructure.inbound

import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import multisport.engine.Sport
import multisport.infrastructure.outbound.ActivityTestRepository
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.AthleteTestRepository
import multisport.infrastructure.outbound.FixedClockProducer
import multisport.infrastructure.outbound.RecoveryTestRepository
import multisport.infrastructure.outbound.TestDatabase
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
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
    lateinit var testSession: TestSession

    @BeforeEach
    fun resetDatabase() {
        testDatabase.clear()
        athleteTestRepository.create()
    }

    @Test
    fun `get returns EASY when the legs are sore after a steady month`() {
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
    }
}
