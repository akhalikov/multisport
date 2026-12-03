package multisport.infrastructure.inbound

import multisport.application.GatesOverview
import multisport.engine.goals.ConditionBreach
import multisport.engine.goals.GateStatus
import multisport.engine.goals.GoNoGoResult

object GatesMapper {

    fun toResponse(gatesOverview: GatesOverview) = GatesResponse(
        gates = gatesOverview.statuses.map(::toGateResponse),
        goNoGo = toGoNoGoResponse(gatesOverview.goNoGo),
        condition = ConditionResponse(
            until = gatesOverview.condition.until,
            breaches = gatesOverview.conditionBreaches.map(::toConditionBreachResponse),
        ),
    )

    private fun toGateResponse(status: GateStatus) = GateResponse(
        key = status.gate.key,
        title = status.gate.title,
        state = status.state.name,
        evidence = status.evidence,
        activityIds = status.activityIds,
        behindSchedule = status.behindSchedule,
        targetFrom = status.gate.targetFrom,
        targetTo = status.gate.targetTo,
    )

    private fun toGoNoGoResponse(goNoGo: GoNoGoResult) = GoNoGoResponse(
        goalKey = goNoGo.rule.goalKey,
        decideBy = goNoGo.rule.decideBy,
        requiredGates = goNoGo.rule.requiredGates,
        decision = goNoGo.decision.name,
        missing = goNoGo.missing,
        message = goNoGo.message,
    )

    private fun toConditionBreachResponse(breach: ConditionBreach) = ConditionBreachResponse(
        weekStart = breach.weekStart,
        activityId = breach.activityId,
        message = breach.message,
    )
}
