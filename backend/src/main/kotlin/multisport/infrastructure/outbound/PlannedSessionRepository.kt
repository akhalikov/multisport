package multisport.infrastructure.outbound

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.Sport
import multisport.engine.plan.PlannedSession
import multisport.engine.plan.SessionKind
import multisport.engine.plan.WorkoutStep
import multisport.jooq.tables.records.PlannedSessionsRecord
import multisport.jooq.tables.references.PLANNED_SESSIONS
import org.jooq.DSLContext
import org.jooq.JSONB
import java.time.LocalDate

@ApplicationScoped
class PlannedSessionRepository(private val dsl: DSLContext, private val objectMapper: ObjectMapper) {

    fun getSessions(athleteId: Short, from: LocalDate, to: LocalDate): List<PlannedSession> =
        dsl.selectFrom(PLANNED_SESSIONS)
            .where(PLANNED_SESSIONS.ATHLETE_ID.eq(athleteId))
            .and(PLANNED_SESSIONS.DATE.between(from, to))
            .orderBy(PLANNED_SESSIONS.DATE, PLANNED_SESSIONS.POSITION)
            .fetch()
            .map(::toPlannedSession)

    /** Replaces every session from [weekStart] to the Sunday after it with [sessions]. */
    fun updateWeek(athleteId: Short, weekStart: LocalDate, sessions: List<PlannedSession>) {
        dsl.deleteFrom(PLANNED_SESSIONS)
            .where(PLANNED_SESSIONS.ATHLETE_ID.eq(athleteId))
            .and(PLANNED_SESSIONS.DATE.between(weekStart, weekStart.plusDays(6)))
            .execute()
        for ((date, sessionsOnDate) in sessions.groupBy { it.date }) {
            sessionsOnDate.forEachIndexed { index, session ->
                dsl.insertInto(PLANNED_SESSIONS)
                    .set(PLANNED_SESSIONS.ATHLETE_ID, athleteId)
                    .set(PLANNED_SESSIONS.DATE, date)
                    .set(PLANNED_SESSIONS.POSITION, (index + 1).toShort())
                    .set(PLANNED_SESSIONS.KIND, session.kind.name)
                    .set(PLANNED_SESSIONS.SPORT, session.sport?.name)
                    .set(PLANNED_SESSIONS.DURATION_S, session.durationS)
                    .set(PLANNED_SESSIONS.RUN_DISTANCE_M, session.runDistanceM)
                    .set(PLANNED_SESSIONS.QUALITY_RUN, session.qualityRun)
                    .set(PLANNED_SESSIONS.TITLE, session.title)
                    .set(PLANNED_SESSIONS.DESCRIPTION, session.description)
                    .set(PLANNED_SESSIONS.STEPS, JSONB.valueOf(objectMapper.writeValueAsString(session.steps)))
                    .execute()
            }
        }
    }

    private fun toPlannedSession(record: PlannedSessionsRecord) = PlannedSession(
        date = record.date!!,
        kind = SessionKind.valueOf(record.kind!!),
        durationS = record.durationS!!,
        runDistanceM = record.runDistanceM,
        title = record.title,
        qualityRun = record.qualityRun!!,
        sport = record.sport?.let(Sport::valueOf),
        description = record.description,
        steps = objectMapper.readValue(record.steps!!.data(), STEP_LIST),
    )

    private companion object {
        val STEP_LIST = object : TypeReference<List<WorkoutStep>>() {}
    }
}
