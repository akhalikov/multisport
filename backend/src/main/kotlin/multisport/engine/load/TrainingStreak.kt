package multisport.engine.load

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

data class TrainingStreak(val weeks: Int, val paused: Boolean) {

    companion object {
        fun of(activityDates: Set<LocalDate>, timeOff: List<TimeOffPeriod>, today: LocalDate): TrainingStreak {
            val currentWeekStart = monday(today)
            val activeWeekStarts = activityDates.mapTo(mutableSetOf(), ::monday)
            val firstActiveWeekStart = activeWeekStarts.minOrNull() ?: currentWeekStart

            fun isPaused(weekStart: LocalDate) = weekStart !in activeWeekStarts &&
                (0L..6L).map(weekStart::plusDays).any { day -> !day.isAfter(today) && timeOff.any { day in it } }

            val weeks = generateSequence(currentWeekStart) { it.minusWeeks(1) }
                .takeWhile { !it.isBefore(firstActiveWeekStart) }
                .takeWhile { it == currentWeekStart || it in activeWeekStarts || isPaused(it) }
                .count { it in activeWeekStarts }
            return TrainingStreak(weeks, isPaused(currentWeekStart))
        }

        private fun monday(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
}
