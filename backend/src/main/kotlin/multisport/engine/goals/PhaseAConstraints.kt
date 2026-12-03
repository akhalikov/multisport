package multisport.engine.goals

import multisport.engine.Sport
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

data class ConditionBreach(val weekStart: LocalDate, val activityId: String?, val message: String)

/** "The condition" (goals.md): until [until], triathlon work must not take load from the A-goal. */
data class PhaseAConstraints(
    val until: LocalDate,
    val maxSwimsPerWeek: Int,
    val maxRunsPerWeek: Int,
    val maxRunKm: Double,
    val maxQualityRunsPerWeek: Int,
    val qualityRunOnlyOffBike: Boolean,
    val maxEasyRunAvgHr: Int,
) {
    /** Done activities only. Summary data has no run-type flag, so avg HR above the easy limit stands in for "quality". */
    fun audit(activities: List<ActivityRecord>): List<ConditionBreach> {
        val activitiesInScope = activities.filter { !it.start.toLocalDate().isAfter(until) }
        val rides = activitiesInScope.filter { it.sport == Sport.CYCLING }
        val activitiesByWeek = activitiesInScope.groupBy { it.start.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
        val breaches = mutableListOf<ConditionBreach>()
        for ((weekStart, weekActivities) in activitiesByWeek.toSortedMap()) {
            val runs = weekActivities.filter { it.sport == Sport.RUNNING }.sortedBy { it.start }
            val swims = weekActivities.filter { it.sport == Sport.SWIMMING }
            if (runs.size > maxRunsPerWeek) {
                breaches += ConditionBreach(weekStart, null, "${runs.size} runs this week (limit $maxRunsPerWeek).")
            }
            if (swims.size > maxSwimsPerWeek) {
                breaches += ConditionBreach(weekStart, null, "${swims.size} swims this week (limit $maxSwimsPerWeek).")
            }
            val hardRuns = mutableListOf<ActivityRecord>()
            for (run in runs) {
                val runDate = run.start.toLocalDate()
                val runKm = (run.distanceM ?: 0.0) / 1000.0
                if (runKm > maxRunKm + GPS_SLACK_KM) {
                    breaches += ConditionBreach(weekStart, run.id, "Run on $runDate was ${"%.1f".format(runKm)} km (limit $maxRunKm km).")
                }
                val avgHr = run.avgHr
                if (avgHr == null || avgHr <= maxEasyRunAvgHr) continue
                hardRuns += run
                if (qualityRunOnlyOffBike && rides.none { run.isBrickRunAfter(it) }) {
                    breaches += ConditionBreach(weekStart, run.id,
                        "Run on $runDate averaged HR ${avgHr.toInt()} with no ride before it (easy limit $maxEasyRunAvgHr). " +
                            "The quality run belongs off the bike — was this meant to be easy?")
                }
            }
            if (hardRuns.size > maxQualityRunsPerWeek) {
                breaches += ConditionBreach(weekStart, null,
                    "${hardRuns.size} runs above HR $maxEasyRunAvgHr this week (${hardRuns.joinToString { it.start.toLocalDate().toString() }}). " +
                        "The limit is $maxQualityRunsPerWeek quality run.")
            }
        }
        return breaches
    }

    private companion object {
        const val GPS_SLACK_KM = 0.2
    }
}
