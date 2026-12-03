package multisport.infrastructure.inbound

import java.time.LocalDate

data class FitnessResponse(
    val from: LocalDate,
    val to: LocalDate,
    val days: List<FitnessDayResponse>,
    val weeks: List<IntensityWeekResponse>,
)

data class FitnessDayResponse(val date: LocalDate, val tss: Double, val ctl: Double, val atl: Double, val tsb: Double)

data class IntensityWeekResponse(
    val weekStart: LocalDate,
    val totalHours: Double,
    val lowShare: Double,
    val moderateShare: Double,
    val highShare: Double,
    val verdict: String,
    val message: String,
)
