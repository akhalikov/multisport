package multisport.engine.load

import multisport.engine.Sport
import multisport.engine.roundedTo
import kotlin.math.pow

data class Thresholds(
    val ftpWatts: Int? = null,
    val lthrBikeBpm: Int? = null,
    val lthrRunBpm: Int? = null,
    val restingHrBpm: Int? = null,
    val runThresholdPaceSPerKm: Double? = null,
    val swimCssSPer100m: Double? = null,
) {
    fun lthrFor(sport: Sport): Int? =
        if (sport == Sport.CYCLING) lthrBikeBpm ?: lthrRunBpm else lthrRunBpm ?: lthrBikeBpm
}

data class ActivityLoadInput(
    val sport: Sport,
    val durationS: Double,
    val movingDurationS: Double? = null,
    val distanceM: Double? = null,
    val avgHr: Double? = null,
    val normalizedPowerW: Double? = null,
    val avgPowerW: Double? = null,
)

enum class TssMethod { POWER, PACE, HEART_RATE, ESTIMATE }

data class Tss(val value: Double, val intensityFactor: Double, val method: TssMethod)

// Non-endurance sports always use ESTIMATE: Garmin under-scores leg lifting (weekly-plan.md, Oct 7–8 2026).
object TssCalculator {
    private const val MIN_INTENSITY_FACTOR = 0.30
    private const val MAX_INTENSITY_FACTOR = 1.50

    private val ESTIMATED_INTENSITY_FACTOR = mapOf(
        Sport.CYCLING to 0.70,
        Sport.RUNNING to 0.75,
        Sport.SWIMMING to 0.70,
        Sport.STRENGTH to 0.65,
        Sport.CLIMBING to 0.60,
        Sport.WALKING_HIKING to 0.50,
        Sport.WINTER_SPORTS to 0.60,
        Sport.SURFING to 0.60,
        Sport.OTHER to 0.60,
    )

    private val ENDURANCE_SPORTS = setOf(Sport.CYCLING, Sport.RUNNING, Sport.SWIMMING)

    fun compute(activity: ActivityLoadInput, thresholds: Thresholds): Tss {
        val seconds = activity.movingDurationS?.takeIf { it > 0 } ?: activity.durationS
        // Mobility (yoga, breathwork) is recovery, not training load — decided Dec 2, 2026.
        if (seconds <= 0 || activity.sport == Sport.MOBILITY) return Tss(0.0, 0.0, TssMethod.ESTIMATE)
        val hours = seconds / 3600.0

        val (rawIntensityFactor, method) = intensityFactor(activity, thresholds, seconds)
        val intensityFactor = rawIntensityFactor.coerceIn(MIN_INTENSITY_FACTOR, MAX_INTENSITY_FACTOR)
        // Swim TSS is cubic in IF: water resistance grows faster than speed.
        val exponent = if (activity.sport == Sport.SWIMMING && method == TssMethod.PACE) 3.0 else 2.0
        return Tss((hours * intensityFactor.pow(exponent) * 100.0).roundedTo(1), intensityFactor.roundedTo(3), method)
    }

    private fun intensityFactor(activity: ActivityLoadInput, thresholds: Thresholds, seconds: Double): Pair<Double, TssMethod> {
        val estimate = ESTIMATED_INTENSITY_FACTOR.getValue(activity.sport) to TssMethod.ESTIMATE
        if (activity.sport !in ENDURANCE_SPORTS) return estimate

        val power = activity.normalizedPowerW ?: activity.avgPowerW
        val ftpWatts = thresholds.ftpWatts
        if (activity.sport == Sport.CYCLING && ftpWatts != null && ftpWatts > 0 && power != null && power > 0) {
            return power / ftpWatts to TssMethod.POWER
        }

        val distanceM = activity.distanceM
        if (distanceM != null && distanceM > 0) {
            val runThresholdPace = thresholds.runThresholdPaceSPerKm
            if (activity.sport == Sport.RUNNING && runThresholdPace != null) {
                return runThresholdPace / (seconds / (distanceM / 1000.0)) to TssMethod.PACE
            }
            val swimCss = thresholds.swimCssSPer100m
            if (activity.sport == Sport.SWIMMING && swimCss != null) {
                return swimCss / (seconds / (distanceM / 100.0)) to TssMethod.PACE
            }
        }

        val lthr = thresholds.lthrFor(activity.sport)
        val avgHr = activity.avgHr
        if (avgHr != null && avgHr > 0 && lthr != null && lthr > 0) {
            val restingHr = thresholds.restingHrBpm
            // Heart-rate reserve: a plain avgHr / LTHR over-scores easy sessions, because HR never drops to zero.
            val ratio = if (restingHr != null && restingHr in 1 until lthr) {
                (avgHr - restingHr) / (lthr - restingHr)
            } else {
                avgHr / lthr
            }
            return ratio to TssMethod.HEART_RATE
        }

        return estimate
    }
}
