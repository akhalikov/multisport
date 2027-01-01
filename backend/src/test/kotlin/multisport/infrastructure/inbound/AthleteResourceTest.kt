package multisport.infrastructure.inbound

import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import multisport.engine.Sport
import multisport.engine.load.TimeOffPeriod
import multisport.engine.load.TimeOffType
import multisport.infrastructure.outbound.ActivityTestRepository
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.AthleteTestRepository
import multisport.infrastructure.outbound.TestDatabase
import multisport.infrastructure.outbound.TimeOffRepository
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@QuarkusTest
class AthleteResourceTest {

    @Inject
    lateinit var testDatabase: TestDatabase

    @Inject
    lateinit var athleteRepository: AthleteRepository

    @Inject
    lateinit var athleteTestRepository: AthleteTestRepository

    @Inject
    lateinit var activityTestRepository: ActivityTestRepository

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
    fun `get returns the name and the streak, paused by time off`() {
        // given
        val athleteId = athleteRepository.getAthlete().athleteId
        listOf(Sport.MOBILITY to LocalDateTime.of(2026, 11, 22, 23, 30), Sport.CLIMBING to LocalDateTime.of(2026, 11, 23, 18, 0))
            .forEach { (sport, start) ->
                activityTestRepository.create(athleteId, sourceActivityId = sport.name, sport = sport, start = start, durationS = 1800.0)
            }
        timeOffRepository.create(athleteId, TimeOffPeriod(TimeOffType.FAMILY, LocalDate.of(2026, 11, 30)))

        // when
        val response = testSession.given().get("/api/athlete")

        // then
        assertEquals(200, response.statusCode)
        val json = response.jsonPath()
        assertEquals("Test Athlete", json.getString("name"))
        assertEquals(2, json.getInt("streak.weeks"))
        assertTrue(json.getBoolean("streak.paused"))
    }
}
