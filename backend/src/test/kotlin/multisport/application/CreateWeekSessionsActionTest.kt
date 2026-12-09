package multisport.application

import multisport.engine.load.Thresholds
import multisport.engine.plan.PlannedSession
import multisport.engine.plan.SessionKind
import multisport.engine.plan.StepType
import multisport.engine.plan.WorkoutStep
import multisport.infrastructure.outbound.Athlete
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.PlannedSessionRepository
import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.given
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.verifyNoMoreInteractions
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CreateWeekSessionsActionTest {
    private val athlete = Athlete(athleteId = 1, thresholds = Thresholds())
    private val athleteRepository = mock(AthleteRepository::class.java)
    private val plannedSessionRepository = mock(PlannedSessionRepository::class.java)
    // Wednesday 2026-12-02 in Warsaw
    private val clock = Clock.fixed(Instant.parse("2026-12-02T09:00:00Z"), ZoneId.of("Europe/Warsaw"))
    private val action = CreateWeekSessionsAction(athleteRepository, plannedSessionRepository, clock)
    private val nextMonday = LocalDate.of(2026, 12, 7)

    @Test
    fun `create fails for a day that is not a Monday`() {
        // when
        val exception = assertFailsWith<InvalidWeekException> {
            action.create(CreateWeekSessionsAction.Params(LocalDate.of(2026, 12, 8), emptyList()))
        }

        // then
        assertEquals("2026-12-08 is not a Monday.", exception.message)
        verifyNoInteractions(athleteRepository, plannedSessionRepository)
    }

    @Test
    fun `create fails for a week that is over`() {
        // when
        val exception = assertFailsWith<InvalidWeekException> {
            action.create(CreateWeekSessionsAction.Params(LocalDate.of(2026, 11, 23), emptyList()))
        }

        // then
        assertEquals("The week of 2026-11-23 is over. Plan this week or a later one.", exception.message)
        verifyNoInteractions(athleteRepository, plannedSessionRepository)
    }

    @Test
    fun `create fails for a session outside the week and a session with a bad shape`() {
        // given
        val sessions = listOf(
            PlannedSession(nextMonday.plusDays(7), SessionKind.EASY_RIDE, 3600),
            PlannedSession(nextMonday, SessionKind.EASY_RIDE, 3600, steps = listOf(WorkoutStep(StepType.INTERVAL))),
        )

        // when
        val exception = assertFailsWith<InvalidWeekException> {
            action.create(CreateWeekSessionsAction.Params(nextMonday, sessions))
        }

        // then
        assertEquals(
            "2026-12-14 is not in the week of 2026-12-07. " +
                "2026-12-07: easy ride: a interval step needs a duration or a distance, not both. " +
                "2026-12-07: easy ride: a interval step needs a target (type NONE for none).",
            exception.message,
        )
        verifyNoInteractions(athleteRepository, plannedSessionRepository)
    }

    @Test
    fun `create stores nothing for a week that breaks a rule`() {
        // given
        val sundayLift = PlannedSession(nextMonday.minusDays(1), SessionKind.STRENGTH_LEGS, 2700)
        given(athleteRepository.getAthlete()).willReturn(athlete)
        given(plannedSessionRepository.getSessions(athlete.athleteId, sundayLift.date, sundayLift.date)).willReturn(listOf(sundayLift))
        val sessions = listOf(PlannedSession(nextMonday, SessionKind.QUALITY_RIDE, 4500))

        // when
        val exception = assertFailsWith<WeekBreaksRulesException> {
            action.create(CreateWeekSessionsAction.Params(nextMonday, sessions))
        }

        // then
        assertEquals("The week breaks 1 rule.", exception.message)
        assertEquals(listOf("strength-then-hard", "key-long-ride"), exception.findings.map { it.rule })
        verify(plannedSessionRepository).getSessions(athlete.athleteId, sundayLift.date, sundayLift.date)
        verifyNoMoreInteractions(plannedSessionRepository)
    }
}
