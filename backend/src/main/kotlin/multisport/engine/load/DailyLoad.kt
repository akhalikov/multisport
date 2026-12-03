package multisport.engine.load

import java.time.LocalDate

data class DatedActivityLoad(val date: LocalDate, val activity: ActivityLoadInput)

object DailyLoad {
    fun tssByDate(activities: List<DatedActivityLoad>, thresholds: Thresholds): Map<LocalDate, Double> =
        activities
            .groupBy({ it.date }, { TssCalculator.compute(it.activity, thresholds).value })
            .mapValues { (_, tssValues) -> tssValues.sum() }
            // Readiness takes the first key as the start of the training history, and yoga is not training.
            .filterValues { it > 0.0 }
}
