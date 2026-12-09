package multisport.infrastructure.inbound

import multisport.engine.Sport
import multisport.engine.plan.SessionKind
import multisport.engine.plan.WorkoutStep
import java.time.LocalDate

data class WeekSessionsRequest(val sessions: List<SessionRequest>)

data class SessionRequest(
    val date: LocalDate,
    val kind: SessionKind,
    val sport: Sport?,
    val durationS: Int,
    val runDistanceM: Int? = null,
    val qualityRun: Boolean = false,
    val title: String? = null,
    val description: String? = null,
    val steps: List<WorkoutStep> = emptyList(),
)
