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
)
