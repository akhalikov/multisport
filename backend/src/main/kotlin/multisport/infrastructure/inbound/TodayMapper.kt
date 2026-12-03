package multisport.infrastructure.inbound

import multisport.engine.load.Readiness

object TodayMapper {

    fun toResponse(readiness: Readiness) = TodayResponse(
        date = readiness.date,
        verdict = readiness.verdict.name,
        acwr = readiness.acwr,
        acuteTss = readiness.acuteTss,
        chronicWeeklyTss = readiness.chronicWeeklyTss,
        tsb = readiness.tsb,
        reasons = readiness.reasons,
    )
}
