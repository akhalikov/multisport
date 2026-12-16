package multisport.infrastructure.inbound

import multisport.application.ReadinessToday
import multisport.engine.plan.SessionCall

object TodayMapper {

    fun toResponse(readinessToday: ReadinessToday): TodayResponse {
        val readiness = readinessToday.readiness
        return TodayResponse(
            date = readiness.date,
            verdict = readiness.verdict.name,
            acwr = readiness.acwr,
            acuteTss = readiness.acuteTss,
            chronicWeeklyTss = readiness.chronicWeeklyTss,
            tsb = readiness.tsb,
            reasons = readiness.reasons,
            sessions = readinessToday.sessionCalls.map(::toSessionResponse),
        )
    }

    private fun toSessionResponse(sessionCall: SessionCall) = TodaySessionResponse(
        session = WeekSessionsMapper.toSessionResponse(sessionCall.session),
        call = sessionCall.call.name,
        swap = sessionCall.swap?.let(WeekSessionsMapper::toSessionResponse),
    )
}
