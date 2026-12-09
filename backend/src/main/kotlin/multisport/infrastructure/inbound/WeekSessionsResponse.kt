package multisport.infrastructure.inbound

import multisport.engine.plan.WorkoutStep
import java.time.LocalDate

data class WeekSessionsResponse(
    val weekStart: LocalDate,
    val weekType: String?,
    val targetHours: Double?,
    val sportHours: SportHoursResponse?,
    val plannedHours: SportHoursResponse,
    val sessions: List<PlannedSessionResponse>,
    val findings: List<WeekFindingResponse>,
)

data class PlannedSessionResponse(
    val date: LocalDate,
    val kind: String,
    val sport: String?,
    val hard: Boolean,
    val durationS: Int,
    val runDistanceM: Int?,
    val qualityRun: Boolean,
    val title: String?,
    val description: String?,
    val steps: List<WorkoutStep>,
)

data class WeekFindingResponse(val severity: String, val rule: String, val date: LocalDate?, val message: String)

/** 409: the week breaks a rule. [findings] lists every finding, warnings too, so the coach can fix the week. */
data class WeekBreaksRulesResponse(val message: String, val findings: List<WeekFindingResponse>)
