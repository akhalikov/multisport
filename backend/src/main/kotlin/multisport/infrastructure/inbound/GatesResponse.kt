package multisport.infrastructure.inbound

import java.time.LocalDate
import java.time.YearMonth

data class GatesResponse(
    val gates: List<GateResponse>,
    val goNoGo: GoNoGoResponse,
    val condition: ConditionResponse,
)

data class GateResponse(
    val key: String,
    val title: String,
    val state: String,
    val evidence: String?,
    val activityIds: List<String>,
    val behindSchedule: Boolean,
    val targetFrom: YearMonth,
    val targetTo: YearMonth,
)

data class GoNoGoResponse(
    val goalKey: String,
    val decideBy: LocalDate,
    val requiredGates: List<String>,
    val decision: String,
    val missing: List<String>,
    val message: String,
)

data class ConditionResponse(val until: LocalDate, val breaches: List<ConditionBreachResponse>)

data class ConditionBreachResponse(val weekStart: LocalDate, val activityId: String?, val message: String)
