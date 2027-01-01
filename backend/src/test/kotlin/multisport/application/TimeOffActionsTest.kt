package multisport.application

import multisport.engine.load.Thresholds
import multisport.engine.load.TimeOffPeriod
import multisport.engine.load.TimeOffType
import multisport.infrastructure.outbound.Athlete
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.StoredTimeOffPeriod
import multisport.infrastructure.outbound.TimeOffRepository
import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.given
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.verifyNoMoreInteractions
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TimeOffActionsTest {
    private val athlete = Athlete(athleteId = 1, name = "Test Athlete", thresholds = Thresholds())
    private val athleteRepository = mock(AthleteRepository::class.java)
    private val timeOffRepository = mock(TimeOffRepository::class.java)
    private val today = LocalDate.of(2026, 12, 2)
    private val clock = Clock.fixed(Instant.parse("2026-12-02T09:00:00Z"), ZoneId.of("Europe/Warsaw"))
    private val createAction = CreateTimeOffAction(athleteRepository, timeOffRepository, clock)
    private val updateAction = UpdateTimeOffAction(athleteRepository, timeOffRepository, clock)
    private val deleteAction = DeleteTimeOffAction(athleteRepository, timeOffRepository)
    private val storedTravel = StoredTimeOffPeriod(3, TimeOffPeriod(TimeOffType.TRAVEL, today.minusDays(9), today.minusDays(5)))

    @Test
    fun `create fails when the last day is before the first day`() {
        // given
        val period = TimeOffPeriod(TimeOffType.SICKNESS, today, today.minusDays(1))

        // when
        val exception = assertFailsWith<InvalidTimeOffException> { createAction.create(CreateTimeOffAction.Params(period)) }

        // then
        assertEquals("The last day (2026-12-01) is before the first day (2026-12-02).", exception.message)
        verifyNoInteractions(athleteRepository, timeOffRepository)
    }

    @Test
    fun `create fails for a future period without a last day`() {
        // given
        val period = TimeOffPeriod(TimeOffType.TRAVEL, today.plusDays(1))

        // when
        val exception = assertFailsWith<InvalidTimeOffException> { createAction.create(CreateTimeOffAction.Params(period)) }

        // then
        assertEquals("A period that starts in the future needs a last day.", exception.message)
        verifyNoInteractions(athleteRepository, timeOffRepository)
    }

    @Test
    fun `create stores nothing for an overlap of the same type`() {
        // given
        given(athleteRepository.getAthlete()).willReturn(athlete)
        given(timeOffRepository.getPeriods(athlete.athleteId)).willReturn(listOf(storedTravel))
        val period = TimeOffPeriod(TimeOffType.TRAVEL, today.minusDays(5))

        // when
        assertFailsWith<TimeOffOverlapException> { createAction.create(CreateTimeOffAction.Params(period)) }

        // then
        verify(timeOffRepository).getPeriods(athlete.athleteId)
        verifyNoMoreInteractions(timeOffRepository)
    }

    @Test
    fun `create allows an overlap of two types`() {
        // given
        val period = TimeOffPeriod(TimeOffType.SICKNESS, today.minusDays(6), today.minusDays(5))
        given(athleteRepository.getAthlete()).willReturn(athlete)
        given(timeOffRepository.getPeriods(athlete.athleteId)).willReturn(listOf(storedTravel))

        // when
        createAction.create(CreateTimeOffAction.Params(period))

        // then
        verify(timeOffRepository).create(athlete.athleteId, period)
    }

    @Test
    fun `update does not count the period as an overlap with itself`() {
        // given
        val longerTravel = storedTravel.period.copy(lastDay = today)
        given(athleteRepository.getAthlete()).willReturn(athlete)
        given(timeOffRepository.getPeriods(athlete.athleteId)).willReturn(listOf(storedTravel))

        // when
        val updatedPeriod = updateAction.update(UpdateTimeOffAction.Params(storedTravel.periodId, longerTravel))

        // then
        assertEquals(StoredTimeOffPeriod(3, longerTravel), updatedPeriod)
        verify(timeOffRepository).update(athlete.athleteId, updatedPeriod)
    }

    @Test
    fun `update stores nothing for wrong dates, an unknown period or an overlap of the same type`() {
        // given
        val otherTravel = StoredTimeOffPeriod(4, TimeOffPeriod(TimeOffType.TRAVEL, today.minusDays(2), today))
        given(athleteRepository.getAthlete()).willReturn(athlete)
        given(timeOffRepository.getPeriods(athlete.athleteId)).willReturn(listOf(otherTravel, storedTravel))

        // when
        assertFailsWith<InvalidTimeOffException> {
            updateAction.update(UpdateTimeOffAction.Params(3, storedTravel.period.copy(lastDay = today.minusDays(10))))
        }
        assertFailsWith<TimeOffNotFoundException> { updateAction.update(UpdateTimeOffAction.Params(9, storedTravel.period)) }
        assertFailsWith<TimeOffOverlapException> {
            updateAction.update(UpdateTimeOffAction.Params(3, storedTravel.period.copy(lastDay = today)))
        }

        // then
        verify(timeOffRepository, times(2)).getPeriods(athlete.athleteId)
        verifyNoMoreInteractions(timeOffRepository)
    }

    @Test
    fun `delete fails for an unknown period`() {
        // given
        given(athleteRepository.getAthlete()).willReturn(athlete)
        given(timeOffRepository.delete(athlete.athleteId, 9)).willReturn(false)

        // then
        assertFailsWith<TimeOffNotFoundException> { deleteAction.delete(DeleteTimeOffAction.Params(9)) }
    }
}
