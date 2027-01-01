package multisport.infrastructure.inbound

import io.quarkus.test.junit.QuarkusTest
import io.restassured.http.ContentType
import jakarta.inject.Inject
import multisport.engine.load.TimeOffPeriod
import multisport.engine.load.TimeOffType
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.AthleteTestRepository
import multisport.infrastructure.outbound.TestDatabase
import multisport.infrastructure.outbound.TimeOffRepository
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull

@QuarkusTest
class TimeOffResourceTest {

    @Inject
    lateinit var testDatabase: TestDatabase

    @Inject
    lateinit var athleteRepository: AthleteRepository

    @Inject
    lateinit var athleteTestRepository: AthleteTestRepository

    @Inject
    lateinit var timeOffRepository: TimeOffRepository

    @Inject
    lateinit var testSession: TestSession

    private val travel = TimeOffPeriod(TimeOffType.TRAVEL, LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 6), "Test trip")
    private val injury = TimeOffPeriod(TimeOffType.INJURY, LocalDate.of(2026, 11, 30))

    @BeforeEach
    fun resetDatabase() {
        testDatabase.clear()
        athleteTestRepository.create()
    }

    @Test
    fun `get returns every period, newest first`() {
        // given
        val athleteId = athleteRepository.getAthlete().athleteId
        val storedTravel = timeOffRepository.create(athleteId, travel)
        timeOffRepository.create(athleteId, injury)

        // when
        val response = testSession.given().get("/api/time-off")

        // then
        assertEquals(200, response.statusCode)
        val json = response.jsonPath()
        assertEquals(listOf("INJURY", "TRAVEL"), json.getList("type"))
        assertEquals(listOf(false, true), json.getList("allowsTraining"))
        assertNull(json.get("[0].lastDay"))
        assertEquals(storedTravel.periodId, json.getLong("[1].id"))
        assertEquals("2026-11-02", json.getString("[1].firstDay"))
        assertEquals("2026-11-06", json.getString("[1].lastDay"))
        assertEquals("Test trip", json.getString("[1].note"))
    }

    @Test
    fun `create stores a period without a last day`() {
        // given
        val athleteId = athleteRepository.getAthlete().athleteId

        // when
        val response = testSession.given().contentType(ContentType.JSON)
            .body("""{ "type": "INJURY", "firstDay": "2026-11-30", "lastDay": null, "note": null }""")
            .post("/api/time-off")

        // then
        assertEquals(201, response.statusCode)
        assertEquals("INJURY", response.jsonPath().getString("type"))
        assertEquals(listOf(injury), timeOffRepository.getPeriods(athleteId).map { it.period })
    }

    @Test
    fun `update changes one period and leaves the others`() {
        // given
        val athleteId = athleteRepository.getAthlete().athleteId
        timeOffRepository.create(athleteId, travel)
        val storedInjury = timeOffRepository.create(athleteId, injury)

        // when
        val response = testSession.given().contentType(ContentType.JSON)
            .body("""{ "type": "SICKNESS", "firstDay": "2026-11-29", "lastDay": "2026-12-01", "note": "Changed" }""")
            .put("/api/time-off/${storedInjury.periodId}")

        // then
        assertEquals(200, response.statusCode)
        assertEquals("2026-12-01", response.jsonPath().getString("lastDay"))
        val sickness = TimeOffPeriod(TimeOffType.SICKNESS, LocalDate.of(2026, 11, 29), LocalDate.of(2026, 12, 1), "Changed")
        assertEquals(listOf(sickness, travel), timeOffRepository.getPeriods(athleteId).map { it.period })
    }

    @Test
    fun `delete removes one period and leaves the others`() {
        // given
        val athleteId = athleteRepository.getAthlete().athleteId
        timeOffRepository.create(athleteId, travel)
        val storedInjury = timeOffRepository.create(athleteId, injury)

        // when
        val response = testSession.given().delete("/api/time-off/${storedInjury.periodId}")

        // then
        assertEquals(204, response.statusCode)
        assertEquals(listOf(travel), timeOffRepository.getPeriods(athleteId).map { it.period })
    }
}
