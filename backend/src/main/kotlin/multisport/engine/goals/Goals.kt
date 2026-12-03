package multisport.engine.goals

import multisport.engine.Sport
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth

/** A gets a full taper; B is trained through, with a lighter race week only. */
enum class GoalPriority { A, B }

data class Goal(
    val key: String,
    val name: String,
    val date: LocalDate,
    val dateIsExact: Boolean,
    val priority: GoalPriority,
)

data class GateMatch(val activityIds: List<String>, val evidence: String)

sealed interface GateCriterion {
    /** [activities] must be sorted by start time. */
    fun findMatch(activities: List<ActivityRecord>): GateMatch?

    data class ContinuousSwim(val meters: Int, val openWater: Boolean = false) : GateCriterion {
        override fun findMatch(activities: List<ActivityRecord>): GateMatch? = activities.firstOrNull { swim ->
            swim.sport == Sport.SWIMMING && (!openWater || swim.openWater) &&
                (swim.distanceM ?: 0.0) >= meters && swim.isContinuous(SWIM_CONTINUITY) != false
        }?.let { swim -> GateMatch(listOf(swim.id), swim.evidence("swim", SWIM_CONTINUITY)) }
    }

    data class ContinuousRun(val meters: Int, val maxAvgHr: Int? = null) : GateCriterion {
        override fun findMatch(activities: List<ActivityRecord>): GateMatch? = activities.firstOrNull { run ->
            run.sport == Sport.RUNNING && (run.distanceM ?: 0.0) >= meters * GPS_TOLERANCE &&
                run.isContinuous(RUN_CONTINUITY) != false &&
                (maxAvgHr == null || (run.avgHr != null && run.avgHr <= maxAvgHr))
        }?.let { run -> GateMatch(listOf(run.id), run.evidence("run", RUN_CONTINUITY)) }
    }

    data class Brick(val bikeKm: Double, val runKm: Double) : GateCriterion {
        override fun findMatch(activities: List<ActivityRecord>): GateMatch? =
            activities.withIndex().firstNotNullOfOrNull { (rideIndex, ride) ->
                if (ride.sport != Sport.CYCLING || (ride.distanceM ?: 0.0) < bikeKm * 1000 * GPS_TOLERANCE) {
                    return@firstNotNullOfOrNull null
                }
                val run = activities.drop(rideIndex + 1).firstOrNull { run ->
                    run.sport == Sport.RUNNING && run.isBrickRunAfter(ride) &&
                        (run.distanceM ?: 0.0) >= runKm * 1000 * GPS_TOLERANCE
                } ?: return@firstNotNullOfOrNull null
                val transitionMinutes = Duration.between(ride.end, run.start).toMinutes()
                GateMatch(
                    listOf(ride.id, run.id),
                    "${ride.start.toLocalDate()}: ${ride.distanceKmText} km ride, then ${run.distanceKmText} km run $transitionMinutes min later.",
                )
            }
    }

    /** Not detectable from activity data: the athlete confirms it. */
    data class RaceFinish(val description: String) : GateCriterion {
        override fun findMatch(activities: List<ActivityRecord>): GateMatch? = null
    }

    companion object {
        const val SWIM_CONTINUITY = 0.90
        const val RUN_CONTINUITY = 0.95
        const val GPS_TOLERANCE = 0.98
    }
}

data class Gate(
    val key: String,
    val title: String,
    val criterion: GateCriterion,
    val targetFrom: YearMonth,
    val targetTo: YearMonth,
)

enum class GoNoGoDecision { GO, PENDING, DEFER }

data class GoNoGoResult(val rule: GoNoGoRule, val decision: GoNoGoDecision, val missing: List<String>, val message: String)

data class GoNoGoRule(
    val goalKey: String,
    val decideBy: LocalDate,
    val requiredGates: List<String>,
    val deferTo: String,
) {
    /** Only PASSED counts: a CANDIDATE is not confirmed yet. */
    fun evaluate(statuses: List<GateStatus>, today: LocalDate): GoNoGoResult {
        val statusesByKey = statuses.associateBy { it.gate.key }
        val missing = requiredGates.filter { statusesByKey[it]?.state != GateState.PASSED }
        return when {
            missing.isEmpty() -> GoNoGoResult(this, GoNoGoDecision.GO, missing,
                "All required gates passed (${requiredGates.joinToString()}). Enter the race.")
            today.isAfter(decideBy) -> GoNoGoResult(this, GoNoGoDecision.DEFER, missing,
                "Decision date $decideBy has passed with ${missing.joinToString()} still open. Defer to $deferTo.")
            else -> GoNoGoResult(this, GoNoGoDecision.PENDING, missing,
                "Still needed by $decideBy: ${missing.joinToString()}.")
        }
    }
}

data class GoalStack(
    val goals: List<Goal>,
    val gates: List<Gate>,
    val goNoGo: List<GoNoGoRule>,
    val condition: PhaseAConstraints?,
) {
    fun goal(key: String): Goal = goals.first { it.key == key }
    val ordered: List<Goal> get() = goals.sortedBy { it.date }
}
