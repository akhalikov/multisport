package multisport.infrastructure.inbound

import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import multisport.engine.Sport
import multisport.infrastructure.outbound.ActivityTestRepository
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.AthleteTestRepository
import multisport.infrastructure.outbound.FixedClockProducer
import multisport.infrastructure.outbound.GateConfirmationRepository
import multisport.infrastructure.outbound.TestDatabase
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNull

@QuarkusTest
class GatesResourceTest {

    @Inject
    lateinit var testDatabase: TestDatabase

    @Inject
    lateinit var athleteRepository: AthleteRepository

    @Inject
    lateinit var athleteTestRepository: AthleteTestRepository

    @Inject
    lateinit var activityTestRepository: ActivityTestRepository

    @Inject
    lateinit var gateConfirmationRepository: GateConfirmationRepository

    @Inject
    lateinit var testSession: TestSession

    @BeforeEach
    fun resetDatabase() {
        testDatabase.clear()
        athleteTestRepository.create()
    }

    @Test
    fun `get returns the gates, the go-no-go decision and the breaches of this week`() {
        // given
        val athlete = athleteRepository.getAthlete()
        activityTestRepository.create(
            athleteId = athlete.athleteId,
            sourceActivityId = "swim-1",
            sport = Sport.SWIMMING,
            start = LocalDateTime.of(2026, 11, 28, 8, 0),
            durationS = 1800.0,
            movingDurationS = 1750.0,
            elapsedDurationS = 1800.0,
            distanceM = 1000.0,
        )
        (0L..2L).forEach { daysAfterMonday ->
            activityTestRepository.create(
                athleteId = athlete.athleteId,
                sourceActivityId = "run-$daysAfterMonday",
                sport = Sport.RUNNING,
                start = LocalDateTime.of(2026, 11, 30, 7, 0).plusDays(daysAfterMonday),
                durationS = 1800.0,
                distanceM = 5000.0,
            )
        }
        gateConfirmationRepository.create(athlete.athleteId, "B2", LocalDate.of(2026, 12, 1))

        // when
        val response = testSession.given().get("/api/gates")

        // then
        assertEquals(200, response.statusCode)
        val json = response.jsonPath()
        assertEquals(
            listOf("S1", "S2", "T1", "B1", "R1", "S3", "R2", "B2", "R3", "T2", "S4", "B3"),
            json.getList<String>("gates.key"),
        )
        assertEquals("CANDIDATE", json.getString("gates.find { it.key == 'S1' }.state"))
        assertEquals(listOf("swim-1"), json.getList<String>("gates.find { it.key == 'S1' }.activityIds"))
        assertEquals("2027-02", json.getString("gates.find { it.key == 'S1' }.targetFrom"))
        assertEquals(
            "2026-11-28: 1000 m swim — no long stops in the data. Confirm if it was continuous.",
            json.getString("gates.find { it.key == 'S1' }.evidence"),
        )
        assertEquals("CANDIDATE", json.getString("gates.find { it.key == 'S2' }.state"))
        assertEquals("OPEN", json.getString("gates.find { it.key == 'S3' }.state"))
        assertNull(json.get<String?>("gates.find { it.key == 'S3' }.evidence"))
        assertEquals("PASSED", json.getString("gates.find { it.key == 'B2' }.state"))
        assertEquals("Confirmed on 2026-12-01.", json.getString("gates.find { it.key == 'B2' }.evidence"))
        assertEquals("ironman-703-2028", json.getString("goNoGo.goalKey"))
        assertEquals("PENDING", json.getString("goNoGo.decision"))
        assertEquals(listOf("S3", "R3"), json.getList<String>("goNoGo.missing"))
        assertEquals("2027-07-31", json.getString("condition.until"))
        assertEquals(1, json.getList<Any>("condition.breaches").size)
        assertEquals("2026-11-30", json.getString("condition.breaches[0].weekStart"))
        assertNull(json.get<String?>("condition.breaches[0].activityId"))
        assertEquals("3 runs this week (limit 2).", json.getString("condition.breaches[0].message"))
    }

    @Test
    fun `create confirms the gate on today's date`() {
        // given
        val athlete = athleteRepository.getAthlete()

        // when
        val response = testSession.given().post("/api/gates/S1/confirmation")

        // then
        assertEquals(201, response.statusCode)
        assertEquals("S1", response.jsonPath().getString("gateKey"))
        assertEquals("2026-12-02", response.jsonPath().getString("confirmedOn"))
        assertEquals(
            mapOf("S1" to FixedClockProducer.TODAY),
            gateConfirmationRepository.getConfirmations(athlete.athleteId),
        )
    }
}
