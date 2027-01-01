package multisport.engine.load

import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TimeOffTest {
    private val today = LocalDate.of(2026, 11, 20)
    private val steadyLoad = (1L..56L).associate { today.minusDays(it) to 60.0 }

    private fun daysOff(type: TimeOffType, firstDaysAgo: Long, lastDaysAgo: Long?) =
        TimeOffPeriod(type, today.minusDays(firstDaysAgo), lastDaysAgo?.let(today::minusDays))

    @Test
    fun `every type except travel is TIME_OFF, and travel keeps the usual verdict`() {
        // when
        val verdicts = TimeOffType.entries.associateWith { type ->
            ReadinessCalculator.compute(today, steadyLoad, emptyList(), timeOff = listOf(daysOff(type, 3, 0))).verdict
        }

        // then
        assertEquals(
            mapOf(
                TimeOffType.SICKNESS to ReadinessVerdict.TIME_OFF,
                TimeOffType.INJURY to ReadinessVerdict.TIME_OFF,
                TimeOffType.TRAVEL to ReadinessVerdict.GO,
                TimeOffType.FAMILY to ReadinessVerdict.TIME_OFF,
                TimeOffType.OTHER to ReadinessVerdict.TIME_OFF,
            ),
            verdicts,
        )
    }

    @Test
    fun `sickness during travel wins over sore legs and a load spike, and is the only reason`() {
        // given
        val loadSpike = steadyLoad + (1L..7L).associate { today.minusDays(it) to 140.0 }
        val timeOff = listOf(daysOff(TimeOffType.TRAVEL, 5, 0), daysOff(TimeOffType.SICKNESS, 1, null))

        // when
        val readiness = ReadinessCalculator.compute(today, loadSpike, emptyList(), legsSore = true, timeOff = timeOff)

        // then
        assertEquals(ReadinessVerdict.TIME_OFF, readiness.verdict)
        assertEquals(listOf("Time off: sickness since 2026-11-19."), readiness.reasons)
    }

    @Test
    fun `time off wins when there is no data at all`() {
        // when
        val readiness = ReadinessCalculator.compute(today, emptyMap(), emptyList(), timeOff = listOf(daysOff(TimeOffType.OTHER, 0, null)))

        // then
        assertEquals(ReadinessVerdict.TIME_OFF, readiness.verdict)
    }

    @Test
    fun `the first day back after a long break is EASY and not called fresh`() {
        // given
        val loadBeforeBreak = steadyLoad.filterKeys { it.isBefore(today.minusDays(9)) }

        // when
        val readiness = ReadinessCalculator.compute(
            today, loadBeforeBreak, emptyList(), timeOff = listOf(daysOff(TimeOffType.SICKNESS, 9, 1)),
        )

        // then
        assertEquals(ReadinessVerdict.EASY, readiness.verdict)
        assertEquals("Day 1 of 7 back after 9 days off. Keep it easy.", readiness.reasons.first())
        assertTrue(readiness.reasons.none { "Fresh" in it })
    }

    @Test
    fun `a load spike still says REST in the easy days`() {
        // given
        val loadSpike = steadyLoad + (1L..7L).associate { today.minusDays(it) to 140.0 }

        // when
        val readiness = ReadinessCalculator.compute(today, loadSpike, emptyList(), timeOff = listOf(daysOff(TimeOffType.INJURY, 9, 2)))

        // then
        assertEquals(ReadinessVerdict.REST, readiness.verdict)
    }

    @Test
    fun `the easy days last as long as the break, at most seven, and start at three days off`() {
        // when
        val afterTwoDays = TimeOff.easyReturn(listOf(daysOff(TimeOffType.SICKNESS, 2, 1)), today)
        val afterThreeDays = TimeOff.easyReturn(listOf(daysOff(TimeOffType.SICKNESS, 5, 3)), today)
        val dayFourAfterThreeDays = TimeOff.easyReturn(listOf(daysOff(TimeOffType.SICKNESS, 6, 4)), today)
        val daySevenAfterNineDays = TimeOff.easyReturn(listOf(daysOff(TimeOffType.SICKNESS, 15, 7)), today)
        val dayEightAfterNineDays = TimeOff.easyReturn(listOf(daysOff(TimeOffType.SICKNESS, 16, 8)), today)

        // then
        assertNull(afterTwoDays)
        assertEquals(EasyReturn(dayBack = 3, easyDays = 3, daysOff = 3), afterThreeDays)
        assertNull(dayFourAfterThreeDays)
        assertEquals(EasyReturn(dayBack = 7, easyDays = 7, daysOff = 9), daySevenAfterNineDays)
        assertNull(dayEightAfterNineDays)
    }

    @Test
    fun `two breaks in a row count as one and travel counts as none`() {
        // given
        val sicknessThenFamily = listOf(daysOff(TimeOffType.SICKNESS, 4, 3), daysOff(TimeOffType.FAMILY, 2, 1))
        val travel = listOf(daysOff(TimeOffType.TRAVEL, 9, 1))

        // when
        val afterTwoBreaks = TimeOff.easyReturn(sicknessThenFamily, today)
        val afterTravel = TimeOff.easyReturn(travel, today)

        // then
        assertEquals(EasyReturn(dayBack = 1, easyDays = 4, daysOff = 4), afterTwoBreaks)
        assertNull(afterTravel)
    }

    @Test
    fun `one day off does not end the easy days after a long break`() {
        // given
        val timeOff = listOf(daysOff(TimeOffType.SICKNESS, 13, 4), daysOff(TimeOffType.FAMILY, 1, 1))

        // when
        val easyReturn = TimeOff.easyReturn(timeOff, today)

        // then
        assertEquals(EasyReturn(dayBack = 4, easyDays = 7, daysOff = 10), easyReturn)
    }

    @Test
    fun `periods overlap when they share a day, and an open one has no end`() {
        // given
        val closed = daysOff(TimeOffType.TRAVEL, 9, 5)

        // then
        assertTrue(closed.overlaps(daysOff(TimeOffType.TRAVEL, 5, 2)))
        assertTrue(daysOff(TimeOffType.TRAVEL, 20, null).overlaps(closed))
        assertFalse(closed.overlaps(daysOff(TimeOffType.TRAVEL, 4, null)))
    }
}
