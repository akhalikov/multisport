package multisport.engine.goals

import java.time.LocalDate

enum class GateState { OPEN, CANDIDATE, PASSED }

data class GateStatus(
    val gate: Gate,
    val state: GateState,
    val evidence: String?,
    val activityIds: List<String>,
    val behindSchedule: Boolean,
)

// Summary data cannot prove "continuous", so detection only proposes a CANDIDATE; the athlete confirms.
object GateDetector {
    fun evaluate(
        gates: List<Gate>,
        activities: List<ActivityRecord>,
        confirmedOn: Map<String, LocalDate>,
        today: LocalDate,
    ): List<GateStatus> {
        val activitiesByStart = activities.sortedBy { it.start }
        return gates.map { gate ->
            val confirmedDate = confirmedOn[gate.key]
            if (confirmedDate != null) {
                return@map GateStatus(gate, GateState.PASSED, "Confirmed on $confirmedDate.", emptyList(), behindSchedule = false)
            }
            val behindSchedule = today.isAfter(gate.targetTo.atEndOfMonth())
            val match = gate.criterion.findMatch(activitiesByStart)
            if (match != null) {
                GateStatus(gate, GateState.CANDIDATE, match.evidence, match.activityIds, behindSchedule)
            } else {
                GateStatus(gate, GateState.OPEN, null, emptyList(), behindSchedule)
            }
        }
    }
}
