package multisport.infrastructure.inbound

import multisport.application.Fitness
import multisport.engine.load.PmcDay
import multisport.engine.load.WeekDistribution

object FitnessMapper {

    fun toResponse(fitness: Fitness) = FitnessResponse(
        from = fitness.from,
        to = fitness.to,
        days = fitness.days.map(::toDayResponse),
        weeks = fitness.weeks.map(::toWeekResponse),
    )

    private fun toDayResponse(day: PmcDay) = FitnessDayResponse(
        date = day.date,
        tss = day.tss,
        ctl = day.ctl,
        atl = day.atl,
        tsb = day.tsb,
    )

    private fun toWeekResponse(week: WeekDistribution) = IntensityWeekResponse(
        weekStart = week.weekStart,
        totalHours = week.totalHours,
        lowShare = week.lowShare,
        moderateShare = week.moderateShare,
        highShare = week.highShare,
        verdict = week.verdict.name,
        message = week.message,
    )
}
