package multisport.infrastructure.inbound

import java.time.LocalDate

data class TodayResponse(
    val date: LocalDate,
    val verdict: String,
    val acwr: Double?,
    val acuteTss: Double?,
    val chronicWeeklyTss: Double?,
    val tsb: Double?,
    val reasons: List<String>,
    val sessions: List<TodaySessionResponse>,
)

data class TodaySessionResponse(val session: PlannedSessionResponse, val call: String, val swap: PlannedSessionResponse?)
