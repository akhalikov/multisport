package multisport.engine.plan

import multisport.engine.Sport

enum class StepType { WARMUP, INTERVAL, RECOVERY, REST, COOLDOWN, REPEAT }

enum class TargetType { NONE, HR_ZONE, POWER_ZONE, PACE_ZONE }

/** A zone, never watts or bpm: the watch maps a zone to the athlete's own numbers. */
data class StepTarget(val type: TargetType, val zone: Int? = null)

/**
 * One step of a structured workout, in the shape of a Garmin workout step.
 * A step ends after [durationS] or [distanceM]; a REPEAT runs its [steps] [count] times.
 */
data class WorkoutStep(
    val type: StepType,
    val durationS: Int? = null,
    val distanceM: Int? = null,
    val target: StepTarget? = null,
    val count: Int? = null,
    val steps: List<WorkoutStep> = emptyList(),
    /** Only inside a BRICK, to mark the run part. */
    val sport: Sport? = null,
    val note: String? = null,
) {
    fun problems(isTopLevel: Boolean, isInBrick: Boolean): List<String> = buildList {
        if (sport != null && !isInBrick) add("a step has a sport outside a brick.")
        if (type == StepType.REPEAT) {
            if (!isTopLevel) add("a repeat inside a repeat.")
            if (count == null || count < 1) add("a repeat needs a count of at least 1.")
            if (steps.isEmpty()) add("a repeat needs steps.")
            if (durationS != null || distanceM != null || target != null) add("a repeat has no duration, distance or target of its own.")
            steps.forEach { addAll(it.problems(isTopLevel = false, isInBrick = isInBrick)) }
            return@buildList
        }
        if (count != null || steps.isNotEmpty()) add("only a repeat has a count and steps.")
        if ((durationS == null) == (distanceM == null)) add("a ${type.name.lowercase()} step needs a duration or a distance, not both.")
        if ((durationS ?: 1) <= 0 || (distanceM ?: 1) <= 0) add("a ${type.name.lowercase()} step needs a positive duration or distance.")
        when {
            target == null -> add("a ${type.name.lowercase()} step needs a target (type NONE for none).")
            target.type == TargetType.NONE && target.zone != null -> add("a step with no target has no zone.")
            target.type != TargetType.NONE && (target.zone == null || target.zone !in 1..5) -> add("a ${target.type.name.lowercase()} target needs a zone from 1 to 5.")
        }
    }
}
