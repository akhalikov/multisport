package multisport.infrastructure.inbound

import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import multisport.engine.Sport
import multisport.infrastructure.outbound.ActivityTestRepository
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.AthleteTestRepository
import multisport.infrastructure.outbound.RecoveryTestRepository
import multisport.infrastructure.outbound.TestDatabase
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.assertEquals

@QuarkusTest
class FitnessResourceTest {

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
    fun `get returns the days of the range and the weeks they touch`() {
        // given
        val athlete = athleteRepository.getAthlete()
        activityTestRepository.create(
            athleteId = athlete.athleteId,
            sourceActivityId = "ride-1",
            sport = Sport.CYCLING,
            start = LocalDateTime.of(2026, 11, 25, 7, 0),
            durationS = 3600.0,
            normalizedPowerW = athlete.thresholds.ftpWatts!!.toDouble(),
            secondsByZone = mapOf(2 to 3000.0, 4 to 600.0),
        )

        // when
        val response = testSession.given()
            .queryParam("from", "2026-11-26")
            .queryParam("to", "2026-11-27")
            .get("/api/fitness")

        // then
        assertEquals(200, response.statusCode)
        val json = response.jsonPath()
        assertEquals("2026-11-26", json.getString("from"))
        assertEquals("2026-11-27", json.getString("to"))
        assertEquals(listOf("2026-11-26", "2026-11-27"), json.getList<String>("days.date"))
        assertEquals(0.0, json.getDouble("days[0].tss"))
        assertEquals(2.3, json.getDouble("days[0].ctl"))
        assertEquals(12.2, json.getDouble("days[0].atl"))
        assertEquals(-11.9, json.getDouble("days[0].tsb"))
        assertEquals(1, json.getList<Any>("weeks").size)
        assertEquals("2026-11-23", json.getString("weeks[0].weekStart"))
        assertEquals(1.0, json.getDouble("weeks[0].totalHours"))
        assertEquals(0.83, json.getDouble("weeks[0].lowShare"))
        assertEquals(0.0, json.getDouble("weeks[0].moderateShare"))
        assertEquals(0.17, json.getDouble("weeks[0].highShare"))
        assertEquals("ON_TARGET", json.getString("weeks[0].verdict"))
    }

    @Test
    fun `get scores a run without power from its average heart rate and the latest resting heart rate`() {
        // given
        val athlete = athleteRepository.getAthlete()
        val nightToRestingHr = mapOf(
            LocalDate.of(2026, 11, 22) to 80,
            LocalDate.of(2026, 11, 23) to 50,
            LocalDate.of(2026, 11, 24) to 50,
            LocalDate.of(2026, 11, 25) to 50,
            LocalDate.of(2026, 11, 26) to 50,
            LocalDate.of(2026, 11, 27) to 50,
            LocalDate.of(2026, 11, 28) to 50,
            LocalDate.of(2026, 11, 29) to 56,
        )
        nightToRestingHr.forEach { (night, restingHr) ->
            recoveryTestRepository.create(athlete.athleteId, night, restingHr = restingHr)
        }
        val latestSevenNightsMeanRestingHr = 51
        val lthrRunBpm = athlete.thresholds.lthrRunBpm!!
        activityTestRepository.create(
            athleteId = athlete.athleteId,
            sourceActivityId = "run-1",
            sport = Sport.RUNNING,
            start = LocalDateTime.of(2026, 11, 30, 7, 0),
            durationS = 3600.0,
            avgHr = latestSevenNightsMeanRestingHr + (lthrRunBpm - latestSevenNightsMeanRestingHr) / 2.0,
        )

        // when
        val response = testSession.given()
            .queryParam("from", "2026-11-30")
            .queryParam("to", "2026-11-30")
            .get("/api/fitness")

        // then
        assertEquals(200, response.statusCode)
        assertEquals(25.0, response.jsonPath().getDouble("days[0].tss"))
    }
}
