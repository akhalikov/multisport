package multisport.infrastructure.inbound

import io.quarkus.test.junit.QuarkusTest
import io.restassured.http.ContentType
import jakarta.inject.Inject
import multisport.engine.Sport
import multisport.engine.plan.PlannedSession
import multisport.engine.plan.SessionKind
import multisport.engine.plan.StepTarget
import multisport.engine.plan.StepType
import multisport.engine.plan.TargetType
import multisport.engine.plan.WorkoutStep
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.AthleteTestRepository
import multisport.infrastructure.outbound.PlannedSessionRepository
import multisport.infrastructure.outbound.TestDatabase
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull

@QuarkusTest
class WeekSessionsResourceTest {

    @Inject
    lateinit var testDatabase: TestDatabase

    @Inject
    lateinit var athleteRepository: AthleteRepository

    @Inject
    lateinit var athleteTestRepository: AthleteTestRepository

    @Inject
    lateinit var plannedSessionRepository: PlannedSessionRepository

    @Inject
    lateinit var testSession: TestSession

    private val monday = LocalDate.of(2026, 12, 7)

    @BeforeEach
    fun resetDatabase() {
        testDatabase.clear()
        athleteTestRepository.create()
    }

    @Test
    fun `create stores a week that keeps the rules and answers with its warnings`() {
        // given
        val athlete = athleteRepository.getAthlete()
        val body = """
            {
              "sessions": [
                { "date": "2026-12-07", "kind": "REST", "sport": null, "durationS": 0 },
                { "date": "2026-12-08", "kind": "QUALITY_RIDE", "sport": "CYCLING", "durationS": 4500,
                  "title": "Sweet spot 3 × 12 min", "description": "The key ride of the week.",
                  "steps": [
                    { "type": "WARMUP", "durationS": 900, "target": { "type": "HR_ZONE", "zone": 2 } },
                    { "type": "REPEAT", "count": 3, "steps": [
                      { "type": "INTERVAL", "durationS": 720, "target": { "type": "POWER_ZONE", "zone": 4 } },
                      { "type": "RECOVERY", "durationS": 300, "target": { "type": "POWER_ZONE", "zone": 1 } }
                    ] },
                    { "type": "COOLDOWN", "durationS": 600, "target": { "type": "NONE" } }
                  ] },
                { "date": "2026-12-10", "kind": "EASY_RUN", "sport": "RUNNING", "durationS": 2400, "runDistanceM": 6000 }
              ]
            }
        """.trimIndent()

        // when
        val response = testSession.given().contentType(ContentType.JSON).body(body).post("/api/weeks/2026-12-07/sessions")

        // then
        assertEquals(200, response.statusCode, response.body.asString())
        val json = response.jsonPath()
        assertEquals("2026-12-07", json.getString("weekStart"))
        assertEquals("LOAD", json.getString("weekType"))
        assertEquals(listOf("REST", "QUALITY_RIDE", "EASY_RUN"), json.getList<String>("sessions.kind"))
        assertEquals(true, json.getBoolean("sessions[1].hard"))
        assertEquals(3, json.getInt("sessions[1].steps[1].count"))
        assertEquals(1.3, json.getDouble("plannedHours.bike"))
        assertEquals(listOf("key-long-ride"), json.getList<String>("findings.rule"))
        val storedSessions = plannedSessionRepository.getSessions(athlete.athleteId, monday, monday.plusDays(6))
        assertEquals(listOf(SessionKind.REST, SessionKind.QUALITY_RIDE, SessionKind.EASY_RUN), storedSessions.map { it.kind })
        assertEquals(
            WorkoutStep(StepType.WARMUP, durationS = 900, target = StepTarget(TargetType.HR_ZONE, 2)),
            storedSessions[1].steps.first(),
        )
    }

    @Test
    fun `get returns the stored week with its season targets`() {
        // given
        val athlete = athleteRepository.getAthlete()
        plannedSessionRepository.updateWeek(
            athlete.athleteId, monday,
            listOf(
                PlannedSession(monday.plusDays(2), SessionKind.SWIM_TECHNIQUE, 2700, title = "Drills"),
                PlannedSession(monday.plusDays(4), SessionKind.BENCHMARK, 3600, sport = Sport.CYCLING, title = "FTP test"),
            ),
        )

        // when
        val response = testSession.given().get("/api/weeks/2026-12-07/sessions")

        // then
        assertEquals(200, response.statusCode, response.body.asString())
        val json = response.jsonPath()
        assertEquals(listOf("2026-12-09", "2026-12-11"), json.getList<String>("sessions.date"))
        assertEquals(listOf("SWIMMING", "CYCLING"), json.getList<String>("sessions.sport"))
        assertEquals("Drills", json.getString("sessions[0].title"))
        assertNull(json.get<String?>("sessions[0].description"))
        assertEquals(0.8, json.getDouble("plannedHours.swim"))
        assertEquals(json.getDouble("sportHours.total"), json.getDouble("targetHours"), 0.31)
    }
}
