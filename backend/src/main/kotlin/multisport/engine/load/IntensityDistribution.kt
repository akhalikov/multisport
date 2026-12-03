package multisport.engine.load

import multisport.engine.roundedTo
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

data class ZoneTime(val date: LocalDate, val secondsByZone: Map<Int, Double>)

enum class DistributionVerdict { ON_TARGET, SLIGHTLY_HOT, TOO_MUCH_INTENSITY, GREY_ZONE, NO_DATA }

data class WeekDistribution(
    val weekStart: LocalDate,
    val totalHours: Double,
    val lowShare: Double,
    val moderateShare: Double,
    val highShare: Double,
    val verdict: DistributionVerdict,
    val message: String,
)

object IntensityDistribution {
    private const val TARGET_LOW_SHARE = 0.80
    private const val SLIGHTLY_HOT_LOW_SHARE = 0.70
    private const val GREY_ZONE_MAX_SHARE = 0.20

    fun weekly(zoneTimes: List<ZoneTime>): List<WeekDistribution> =
        zoneTimes.groupBy { it.date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
            .toSortedMap()
            .map { (weekStart, weekZoneTimes) -> evaluate(weekStart, weekZoneTimes) }

    fun evaluate(weekStart: LocalDate, zoneTimes: List<ZoneTime>): WeekDistribution {
        fun secondsIn(zone: Int) = zoneTimes.sumOf { it.secondsByZone[zone] ?: 0.0 }
        val lowSeconds = secondsIn(1) + secondsIn(2)
        val moderateSeconds = secondsIn(3)
        val highSeconds = secondsIn(4) + secondsIn(5)
        val totalSeconds = lowSeconds + moderateSeconds + highSeconds
        if (totalSeconds <= 0) {
            return WeekDistribution(weekStart, 0.0, 0.0, 0.0, 0.0, DistributionVerdict.NO_DATA, "No heart-rate zone data this week.")
        }
        val lowShare = lowSeconds / totalSeconds
        val moderateShare = moderateSeconds / totalSeconds
        val highShare = highSeconds / totalSeconds
        val (verdict, message) = when {
            moderateShare > GREY_ZONE_MAX_SHARE -> DistributionVerdict.GREY_ZONE to
                "${percent(moderateShare)} of the time in Z3. That is the grey zone: tiring, but not productive. Make easy sessions easier."
            lowShare >= TARGET_LOW_SHARE -> DistributionVerdict.ON_TARGET to
                "${percent(lowShare)} easy / ${percent(highShare)} hard. On target."
            lowShare >= SLIGHTLY_HOT_LOW_SHARE -> DistributionVerdict.SLIGHTLY_HOT to
                "${percent(lowShare)} easy. A bit below 80% — check that easy days stay in Z1–Z2."
            else -> DistributionVerdict.TOO_MUCH_INTENSITY to
                "Only ${percent(lowShare)} easy. Too much intensity for a base you want to last."
        }
        return WeekDistribution(
            weekStart,
            (totalSeconds / 3600.0).roundedTo(1),
            lowShare.roundedTo(2),
            moderateShare.roundedTo(2),
            highShare.roundedTo(2),
            verdict,
            message,
        )
    }

    private fun percent(share: Double) = "${Math.round(share * 100)}%"
}
