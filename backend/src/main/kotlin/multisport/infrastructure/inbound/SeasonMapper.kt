package multisport.infrastructure.inbound

import multisport.application.ValidatedSeasonPlan
import multisport.engine.goals.Goal
import multisport.engine.plan.Finding
import multisport.engine.plan.PlanWeek

object SeasonMapper {

    fun toResponse(validatedSeasonPlan: ValidatedSeasonPlan) = SeasonResponse(
        weeks = validatedSeasonPlan.plan.weeks.map(::toWeekResponse),
        assumptions = validatedSeasonPlan.plan.assumptions,
        findings = validatedSeasonPlan.findings.map(::toFindingResponse),
        goals = validatedSeasonPlan.goals.map(::toGoalResponse),
    )

    private fun toWeekResponse(week: PlanWeek) = SeasonWeekResponse(
        index = week.index,
        weekStart = week.weekStart,
        block = week.block.name,
        blockLabel = week.block.label,
        phase = week.block.phase.toString(),
        type = week.type.name,
        targetHours = week.targetHours,
        sportHours = SportHoursResponse(
            swim = week.sportHours.swim,
            bike = week.sportHours.bike,
            run = week.sportHours.run,
            strength = week.sportHours.strength,
            total = week.sportHours.total,
        ),
        focus = week.focus,
        events = week.events,
    )

    private fun toGoalResponse(goal: Goal) = GoalResponse(
        key = goal.key,
        name = goal.name,
        date = goal.date,
        dateIsExact = goal.dateIsExact,
        priority = goal.priority.name,
    )

    private fun toFindingResponse(finding: Finding) = SeasonFindingResponse(
        severity = finding.severity.name,
        rule = finding.rule,
        date = finding.date,
        message = finding.message,
    )
}
