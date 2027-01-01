package multisport.engine.plan

import multisport.engine.Sport
import multisport.engine.load.ReadinessVerdict

enum class Call { GO, GO_EASY, MOVE, NO_GO, NO_CALL, OFF }

data class SessionCall(val session: PlannedSession, val call: Call, val swap: PlannedSession?)

// Readiness wins over the plan; the swap is a proposal and the stored plan stays as the coach wrote it.
object DailyCall {
    private const val EASY_RIDE_MAX_S = 60 * 60
    private val EASY_HR = StepTarget(TargetType.HR_ZONE, 2)

    fun of(verdict: ReadinessVerdict, sessions: List<PlannedSession>): List<SessionCall> =
        sessions.map { session -> callFor(verdict, session) }

    private fun callFor(verdict: ReadinessVerdict, session: PlannedSession): SessionCall = when (verdict) {
        ReadinessVerdict.GO -> SessionCall(session, Call.GO, null)
        ReadinessVerdict.INSUFFICIENT_DATA -> SessionCall(session, Call.NO_CALL, null)
        ReadinessVerdict.TIME_OFF -> SessionCall(session, Call.OFF, null)
        ReadinessVerdict.REST ->
            if (session.kind == SessionKind.REST || session.kind == SessionKind.WALK) SessionCall(session, Call.GO, null)
            else SessionCall(session, Call.NO_GO, PlannedSession(session.date, SessionKind.REST, 0, title = "Rest, or an easy walk"))
        ReadinessVerdict.EASY -> when (session.kind) {
            SessionKind.QUALITY_RIDE, SessionKind.LONG_RIDE ->
                SessionCall(session, Call.GO_EASY, easyRide(session, minOf(session.durationS, EASY_RIDE_MAX_S)))
            SessionKind.BRICK -> SessionCall(session, Call.GO_EASY, easyRide(session, rideDurationS(session)))
            SessionKind.QUALITY_RUN, SessionKind.LONG_RUN -> SessionCall(session, Call.GO_EASY, easyRun(session))
            SessionKind.BENCHMARK -> SessionCall(session, Call.MOVE, null)
            else -> SessionCall(session, Call.GO, null)
        }
    }

    private fun easyRide(session: PlannedSession, durationS: Int) = PlannedSession(
        date = session.date,
        kind = SessionKind.EASY_RIDE,
        durationS = durationS,
        title = "Easy ride",
        steps = listOf(WorkoutStep(StepType.INTERVAL, durationS = durationS, target = EASY_HR)),
    )

    private fun easyRun(session: PlannedSession) = PlannedSession(
        date = session.date,
        kind = SessionKind.EASY_RUN,
        durationS = session.durationS,
        runDistanceM = session.runDistanceM,
        title = "Easy run",
        steps = listOf(WorkoutStep(StepType.INTERVAL, durationS = session.durationS, target = EASY_HR)),
    )

    // Without timed run steps the run part is unknown, so the whole brick becomes the ride.
    private fun rideDurationS(brick: PlannedSession): Int {
        val runStepsS = brick.steps.filter { it.sport == Sport.RUNNING }.sumOf { it.durationS ?: 0 }
        return (brick.durationS - runStepsS).coerceAtLeast(0)
    }
}
