package multisport.application

import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.PlannedSessionRepository
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class WeekSessionsQueryTest {
    private val athleteRepository = mock(AthleteRepository::class.java)
    private val plannedSessionRepository = mock(PlannedSessionRepository::class.java)
    private val query = WeekSessionsQuery(athleteRepository, plannedSessionRepository)

    @Test
    fun `get fails for a day that is not a Monday`() {
        // when
        val exception = assertFailsWith<InvalidWeekException> {
            query.get(WeekSessionsQuery.Params(LocalDate.of(2026, 12, 9)))
        }

        // then
        assertEquals("2026-12-09 is not a Monday.", exception.message)
        verifyNoInteractions(athleteRepository, plannedSessionRepository)
    }
}
