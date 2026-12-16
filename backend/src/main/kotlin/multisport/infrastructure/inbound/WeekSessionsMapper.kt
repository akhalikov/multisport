package multisport.infrastructure.inbound

import multisport.engine.plan.Finding
import multisport.engine.plan.PlannedSession
import multisport.engine.plan.PlannedWeek
import multisport.engine.plan.SportHours

object WeekSessionsMapper {

    fun toResponse(plannedWeek: PlannedWeek) = WeekSessionsResponse(
        weekStart = plannedWeek.weekStart,
        weekType = plannedWeek.seasonWeek?.type?.name,
        targetHours = plannedWeek.seasonWeek?.targetHours,
        sportHours = plannedWeek.seasonWeek?.sportHours?.let(::toSportHoursResponse),
        plannedHours = toSportHoursResponse(plannedWeek.plannedHours),
        sessions = plannedWeek.sessions.map(::toSessionResponse),
        findings = plannedWeek.findings.map(::toFindingResponse),
    )

    fun toFindingResponse(finding: Finding) = WeekFindingResponse(
        severity = finding.severity.name,
        rule = finding.rule,
        date = finding.date,
        message = finding.message,
    )

    private fun toSportHoursResponse(sportHours: SportHours) = SportHoursResponse(
        swim = sportHours.swim,
        bike = sportHours.bike,
        run = sportHours.run,
        strength = sportHours.strength,
        total = sportHours.total,
    )

    private fun toSessionResponse(session: PlannedSession) = PlannedSessionResponse(
        date = session.date,
        kind = session.kind.name,
        sport = session.sport?.name,
        hard = session.kind.hard,
        durationS = session.durationS,
        runDistanceM = session.runDistanceM,
        qualityRun = session.qualityRun,
        title = session.title,
        description = session.description,
        steps = session.steps,
    )
}
