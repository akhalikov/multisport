package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.load.IntensityDistribution
import multisport.engine.load.Pmc
import multisport.engine.load.PmcDay
import multisport.engine.load.WeekDistribution
import multisport.engine.plan.SeasonPlanner
import multisport.infrastructure.outbound.ActivityRepository
import multisport.infrastructure.outbound.AthleteRepository
import java.time.Clock
import java.time.LocalDate

data class Fitness(val from: LocalDate, val to: LocalDate, val days: List<PmcDay>, val weeks: List<WeekDistribution>)

@ApplicationScoped
class FitnessQuery(
    private val athleteRepository: AthleteRepository,
    private val activityRepository: ActivityRepository,
    private val dailyTss: DailyTss,
    private val clock: Clock,
) {

    data class Params(val from: LocalDate?, val to: LocalDate?)

    fun get(params: Params): Fitness {
        val to = params.to ?: LocalDate.now(clock)
        val from = params.from ?: to.minusDays(DEFAULT_RANGE_DAYS)
        if (from.isAfter(to)) throw InvalidDateRangeException(from, to)

        val athlete = athleteRepository.getAthlete()
        val dailyTssByDate = dailyTss.get(athlete)
        // Fitness and fatigue build up from the first training day, so the first returned day is already warm.
        val seriesStart = minOf(from, dailyTssByDate.keys.minOrNull() ?: from)
        return Fitness(
            from = from,
            to = to,
            days = Pmc.series(dailyTssByDate, seriesStart, to).filter { !it.date.isBefore(from) },
            weeks = IntensityDistribution.weekly(
                activityRepository.getZoneTimes(athlete.athleteId, SeasonPlanner.monday(from), to),
            ),
        )
    }

    private companion object {
        const val DEFAULT_RANGE_DAYS = 90L
    }
}
