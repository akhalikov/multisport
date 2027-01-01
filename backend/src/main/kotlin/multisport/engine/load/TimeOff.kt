package multisport.engine.load

import java.time.LocalDate

enum class TimeOffType(val allowsTraining: Boolean = false) {
    SICKNESS,
    INJURY,
    TRAVEL(allowsTraining = true),
    FAMILY,
    OTHER,
}

data class TimeOffPeriod(
    val type: TimeOffType,
    val firstDay: LocalDate,
    val lastDay: LocalDate? = null,
    val note: String? = null,
) {
    operator fun contains(day: LocalDate): Boolean =
        !day.isBefore(firstDay) && (lastDay == null || !day.isAfter(lastDay))

    fun overlaps(other: TimeOffPeriod): Boolean = firstDay in other || other.firstDay in this

    fun dateProblem(today: LocalDate): String? = when {
        lastDay != null && lastDay.isBefore(firstDay) -> "The last day ($lastDay) is before the first day ($firstDay)."
        lastDay == null && firstDay.isAfter(today) -> "A period that starts in the future needs a last day."
        else -> null
    }
}

data class EasyReturn(val dayBack: Int, val easyDays: Int, val daysOff: Int)

object TimeOff {
    private const val MIN_BREAK_DAYS = 3
    private const val MAX_EASY_DAYS = 7

    fun periodsWithoutTraining(periods: List<TimeOffPeriod>, day: LocalDate): List<TimeOffPeriod> =
        periods.filter { !it.type.allowsTraining && day in it }

    fun easyReturn(periods: List<TimeOffPeriod>, today: LocalDate): EasyReturn? {
        fun isOff(day: LocalDate) = periodsWithoutTraining(periods, day).isNotEmpty()

        return (1..MAX_EASY_DAYS).firstNotNullOfOrNull { dayBack ->
            val lastDayOff = today.minusDays(dayBack.toLong())
            if (!isOff(lastDayOff) || isOff(lastDayOff.plusDays(1))) return@firstNotNullOfOrNull null
            val daysOff = generateSequence(lastDayOff) { it.minusDays(1) }.takeWhile(::isOff).count()
            val easyDays = minOf(daysOff, MAX_EASY_DAYS)
            EasyReturn(dayBack, easyDays, daysOff).takeIf { daysOff >= MIN_BREAK_DAYS && dayBack <= easyDays }
        }
    }
}
