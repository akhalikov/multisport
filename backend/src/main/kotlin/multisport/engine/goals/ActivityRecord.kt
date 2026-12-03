package multisport.engine.goals

import multisport.engine.Sport
import java.time.Duration
import java.time.LocalDateTime

data class ActivityRecord(
    val id: String,
    val sport: Sport,
    val start: LocalDateTime,
    val durationS: Double,
    val movingDurationS: Double? = null,
    val elapsedDurationS: Double? = null,
    val distanceM: Double? = null,
    val avgHr: Double? = null,
    val openWater: Boolean = false,
) {
    val end: LocalDateTime get() = start.plusSeconds((elapsedDurationS ?: durationS).toLong())

    val distanceKmText: String get() = "%.1f".format((distanceM ?: 0.0) / 1000.0)

    /** null when moving or elapsed time is missing, so stops cannot be checked. */
    fun isContinuous(minMovingRatio: Double): Boolean? {
        val moving = movingDurationS ?: return null
        val elapsed = elapsedDurationS ?: return null
        if (elapsed <= 0) return null
        return moving / elapsed >= minMovingRatio
    }

    fun isBrickRunAfter(ride: ActivityRecord): Boolean =
        !start.isBefore(ride.end) && Duration.between(ride.end, start) <= BRICK_TRANSITION

    fun evidence(activityName: String, minMovingRatio: Double): String {
        val distance = if (sport == Sport.SWIMMING) "${(distanceM ?: 0.0).toInt()} m" else "$distanceKmText km"
        val stops = when (isContinuous(minMovingRatio)) {
            true -> "no long stops in the data"
            null -> "stops cannot be checked from the data"
            false -> "has stops"
        }
        val heartRate = avgHr?.let { ", avg HR ${it.toInt()}" } ?: ""
        return "${start.toLocalDate()}: $distance $activityName$heartRate — $stops. Confirm if it was continuous."
    }

    companion object {
        val BRICK_TRANSITION: Duration = Duration.ofMinutes(20)
    }
}
