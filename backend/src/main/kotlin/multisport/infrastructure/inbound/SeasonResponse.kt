package multisport.infrastructure.inbound

import java.time.LocalDate

data class SeasonResponse(
    val weeks: List<SeasonWeekResponse>,
    val assumptions: List<String>,
    val findings: List<SeasonFindingResponse>,
    val goals: List<GoalResponse>,
)

data class SeasonWeekResponse(
    val index: Int,
    val weekStart: LocalDate,
    val block: String,
    val blockLabel: String,
    val phase: String,
    val type: String,
    val targetHours: Double,
    val sportHours: SportHoursResponse,
    val focus: String,
    val events: List<String>,
)

data class SportHoursResponse(val swim: Double, val bike: Double, val run: Double, val strength: Double, val total: Double)

data class GoalResponse(val key: String, val name: String, val date: LocalDate, val dateIsExact: Boolean, val priority: String)

data class SeasonFindingResponse(val severity: String, val rule: String, val date: LocalDate?, val message: String)
