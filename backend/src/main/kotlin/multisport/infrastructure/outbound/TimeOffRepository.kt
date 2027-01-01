package multisport.infrastructure.outbound

import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.load.TimeOffPeriod
import multisport.engine.load.TimeOffType
import multisport.jooq.tables.references.TIME_OFF_PERIODS
import org.jooq.DSLContext
import org.jooq.impl.DSL

data class StoredTimeOffPeriod(val periodId: Long, val period: TimeOffPeriod)

@ApplicationScoped
class TimeOffRepository(private val dsl: DSLContext) {

    fun getPeriods(athleteId: Short): List<StoredTimeOffPeriod> =
        dsl.selectFrom(TIME_OFF_PERIODS)
            .where(TIME_OFF_PERIODS.ATHLETE_ID.eq(athleteId))
            .orderBy(TIME_OFF_PERIODS.FIRST_DAY.desc(), TIME_OFF_PERIODS.PERIOD_ID.desc())
            .fetch()
            .map { record ->
                StoredTimeOffPeriod(
                    periodId = record.periodId!!,
                    period = TimeOffPeriod(
                        type = TimeOffType.valueOf(record.type!!),
                        firstDay = record.firstDay!!,
                        lastDay = record.lastDay,
                        note = record.note,
                    ),
                )
            }

    fun create(athleteId: Short, period: TimeOffPeriod): StoredTimeOffPeriod {
        val periodId = dsl.insertInto(TIME_OFF_PERIODS)
            .set(TIME_OFF_PERIODS.ATHLETE_ID, athleteId)
            .set(TIME_OFF_PERIODS.TYPE, period.type.name)
            .set(TIME_OFF_PERIODS.FIRST_DAY, period.firstDay)
            .set(TIME_OFF_PERIODS.LAST_DAY, period.lastDay)
            .set(TIME_OFF_PERIODS.NOTE, period.note)
            .returningResult(TIME_OFF_PERIODS.PERIOD_ID)
            .fetchSingle()
            .value1()!!
        return StoredTimeOffPeriod(periodId, period)
    }

    fun update(athleteId: Short, storedPeriod: StoredTimeOffPeriod) {
        val period = storedPeriod.period
        dsl.update(TIME_OFF_PERIODS)
            .set(TIME_OFF_PERIODS.TYPE, period.type.name)
            .set(TIME_OFF_PERIODS.FIRST_DAY, period.firstDay)
            .set(TIME_OFF_PERIODS.LAST_DAY, period.lastDay)
            .set(TIME_OFF_PERIODS.NOTE, period.note)
            .set(TIME_OFF_PERIODS.UPDATED_AT, DSL.currentOffsetDateTime())
            .where(TIME_OFF_PERIODS.ATHLETE_ID.eq(athleteId))
            .and(TIME_OFF_PERIODS.PERIOD_ID.eq(storedPeriod.periodId))
            .execute()
    }

    fun delete(athleteId: Short, periodId: Long): Boolean =
        dsl.deleteFrom(TIME_OFF_PERIODS)
            .where(TIME_OFF_PERIODS.ATHLETE_ID.eq(athleteId))
            .and(TIME_OFF_PERIODS.PERIOD_ID.eq(periodId))
            .execute() == 1
}
