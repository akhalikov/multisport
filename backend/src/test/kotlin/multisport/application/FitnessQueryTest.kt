package multisport.application

import multisport.engine.load.Thresholds
import multisport.infrastructure.outbound.ActivityRepository
import multisport.infrastructure.outbound.Athlete
import multisport.infrastructure.outbound.AthleteRepository
import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.given
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FitnessQueryTest {
    private val athlete = Athlete(athleteId = 1, name = "Test Athlete", thresholds = Thresholds())
    private val athleteRepository = mock(AthleteRepository::class.java)
    private val activityRepository = mock(ActivityRepository::class.java)
    private val dailyTss = mock(DailyTss::class.java)
    private val clock = Clock.fixed(Instant.parse("2026-12-02T09:00:00Z"), ZoneId.of("Europe/Warsaw"))
    private val query = FitnessQuery(athleteRepository, activityRepository, dailyTss, clock)

    @Test
    fun `get fails when from is after to`() {
        // when
        val exception = assertFailsWith<InvalidDateRangeException> {
            query.get(FitnessQuery.Params(from = LocalDate.of(2026, 12, 2), to = LocalDate.of(2026, 12, 1)))
        }

        // then
        assertEquals("from (2026-12-02) is after to (2026-12-01).", exception.message)
        verifyNoInteractions(athleteRepository, activityRepository, dailyTss)
    }

    @Test
    fun `get covers the last 90 days when no range is given`() {
        // given
        given(athleteRepository.getAthlete()).willReturn(athlete)

        // when
        val fitness = query.get(FitnessQuery.Params(from = null, to = null))

        // then
        assertEquals(LocalDate.of(2026, 9, 3), fitness.from)
        assertEquals(LocalDate.of(2026, 12, 2), fitness.to)
        assertEquals(91, fitness.days.size)
    }
}
