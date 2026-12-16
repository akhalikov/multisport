package multisport.infrastructure.outbound

import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import multisport.engine.plan.PlannedSession
import multisport.engine.plan.SessionKind
import multisport.engine.plan.StepTarget
import multisport.engine.plan.StepType
import multisport.engine.plan.TargetType
import multisport.engine.plan.WorkoutStep
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals

@QuarkusTest
class PlannedSessionRepositoryTest {

    @Inject
    lateinit var testDatabase: TestDatabase

    @Inject
    lateinit var athleteRepository: AthleteRepository

    @Inject
    lateinit var athleteTestRepository: AthleteTestRepository

    @Inject
    lateinit var plannedSessionRepository: PlannedSessionRepository

    private val monday = LocalDate.of(2026, 12, 14)

    @BeforeEach
    fun resetDatabase() {
        testDatabase.clear()
        athleteTestRepository.create()
    }

    @Test
    fun `updateWeek replaces the week and leaves the days around it`() {
        // given
        val athlete = athleteRepository.getAthlete()
        val sundayBefore = PlannedSession(monday.minusDays(1), SessionKind.STRENGTH_LEGS, 2700)
        val oldMonday = PlannedSession(monday, SessionKind.EASY_RIDE, 3600)
        plannedSessionRepository.updateWeek(athlete.athleteId, monday.minusWeeks(1), listOf(sundayBefore))
        plannedSessionRepository.updateWeek(athlete.athleteId, monday, listOf(oldMonday))
        val newSessions = listOf(
            PlannedSession(
                monday, SessionKind.QUALITY_RIDE, 4500, title = "Sweet spot", description = "Key ride.",
                steps = listOf(
                    WorkoutStep(StepType.REPEAT, count = 3, steps = listOf(WorkoutStep(StepType.INTERVAL, durationS = 720, target = StepTarget(TargetType.POWER_ZONE, 4)))),
                ),
            ),
            PlannedSession(monday, SessionKind.SWIM_TECHNIQUE, 2700),
            PlannedSession(monday.plusDays(5), SessionKind.BRICK, 9000, runDistanceM = 5000, qualityRun = true),
        )

        // when
        plannedSessionRepository.updateWeek(athlete.athleteId, monday, newSessions)

        // then
        assertEquals(
            listOf(sundayBefore) + newSessions,
            plannedSessionRepository.getSessions(athlete.athleteId, monday.minusDays(1), monday.plusDays(6)),
        )
    }
}
