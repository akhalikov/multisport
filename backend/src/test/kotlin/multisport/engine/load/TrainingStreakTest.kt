package multisport.engine.load

import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals

class TrainingStreakTest {
    private val monday = LocalDate.of(2026, 11, 30)
    private val wednesday = monday.plusDays(2)

    private fun dayInWeek(weeksAgo: Long) = monday.minusWeeks(weeksAgo).plusDays(3)

    private fun sickness(firstDay: LocalDate, lastDay: LocalDate?) = TimeOffPeriod(TimeOffType.SICKNESS, firstDay, lastDay)

    @Test
    fun `this week counts after its first activity and ends nothing before it`() {
        // given
        val lastTwoWeeks = setOf(dayInWeek(1), dayInWeek(2))

        // when
        val beforeFirstActivity = TrainingStreak.of(lastTwoWeeks, emptyList(), wednesday)
        val afterFirstActivity = TrainingStreak.of(lastTwoWeeks + monday, emptyList(), wednesday)

        // then
        assertEquals(TrainingStreak(weeks = 2, paused = false), beforeFirstActivity)
        assertEquals(TrainingStreak(weeks = 3, paused = false), afterFirstActivity)
    }

    @Test
    fun `a week runs from Monday to Sunday and several activities count once`() {
        // given
        val activityDates = setOf(monday, monday.minusDays(1), monday.minusDays(7), monday.minusDays(8))

        // when
        val streak = TrainingStreak.of(activityDates, emptyList(), monday)

        // then
        assertEquals(3, streak.weeks)
    }

    @Test
    fun `a missed week ends the streak`() {
        // given
        val activityDates = setOf(monday, dayInWeek(1), dayInWeek(3), dayInWeek(4))

        // when
        val streak = TrainingStreak.of(activityDates, emptyList(), wednesday)

        // then
        assertEquals(TrainingStreak(weeks = 2, paused = false), streak)
    }

    @Test
    fun `time off of any type bridges a week without adding it`() {
        // given
        val activityDates = setOf(monday, dayInWeek(2))

        // when
        val weeksByType = TimeOffType.entries.associateWith { type ->
            TrainingStreak.of(activityDates, listOf(TimeOffPeriod(type, dayInWeek(1), dayInWeek(1))), wednesday).weeks
        }

        // then
        assertEquals(TimeOffType.entries.associateWith { 2 }, weeksByType)
    }

    @Test
    fun `an open period pauses this week and an activity in it counts as usual`() {
        // given
        val timeOff = listOf(sickness(dayInWeek(2), null))
        val activityDates = setOf(dayInWeek(3), dayInWeek(4))

        // when
        val withoutActivity = TrainingStreak.of(activityDates, timeOff, wednesday)
        val withActivity = TrainingStreak.of(activityDates + monday, timeOff, wednesday)

        // then
        assertEquals(TrainingStreak(weeks = 2, paused = true), withoutActivity)
        assertEquals(TrainingStreak(weeks = 3, paused = false), withActivity)
    }

    @Test
    fun `time off later this week does not pause the streak yet`() {
        // given
        val timeOff = listOf(sickness(wednesday.plusDays(1), wednesday.plusDays(3)))

        // when
        val streak = TrainingStreak.of(setOf(dayInWeek(1)), timeOff, wednesday)

        // then
        assertEquals(TrainingStreak(weeks = 1, paused = false), streak)
    }

    @Test
    fun `there is no streak without activities`() {
        // when
        val streak = TrainingStreak.of(emptySet(), emptyList(), wednesday)

        // then
        assertEquals(TrainingStreak(weeks = 0, paused = false), streak)
    }
}
