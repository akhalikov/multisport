package multisport.infrastructure.outbound

import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.Sport
import multisport.engine.goals.ActivityRecord
import multisport.engine.load.ActivityLoadInput
import multisport.engine.load.DatedActivityLoad
import multisport.engine.load.ZoneTime
import multisport.jooq.tables.references.ACTIVITIES
import multisport.jooq.tables.references.ACTIVITY_HR_ZONES
import multisport.jooq.tables.references.SPORTS
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType
import java.time.LocalDate
import java.time.LocalDateTime

@ApplicationScoped
class ActivityRepository(private val dsl: DSLContext) {

    fun getDatedActivityLoads(athleteId: Short): List<DatedActivityLoad> =
        getActivityRows(athleteId).map { row ->
            DatedActivityLoad(
                date = row.start.toLocalDate(),
                activity = ActivityLoadInput(
                    sport = row.sport,
                    durationS = row.durationS,
                    movingDurationS = row.movingDurationS,
                    distanceM = row.distanceM,
                    avgHr = row.avgHr,
                    normalizedPowerW = row.normalizedPowerW,
                    avgPowerW = row.avgPowerW,
                ),
            )
        }

    fun getActivityRecords(athleteId: Short): List<ActivityRecord> =
        getActivityRows(athleteId).map { row ->
            ActivityRecord(
                id = row.sourceActivityId,
                sport = row.sport,
                start = row.start,
                durationS = row.durationS,
                movingDurationS = row.movingDurationS,
                elapsedDurationS = row.elapsedDurationS,
                distanceM = row.distanceM,
                avgHr = row.avgHr,
                openWater = row.sourceTypeKey == OPEN_WATER_SWIMMING,
            )
        }

    fun getActivityDates(athleteId: Short): Set<LocalDate> =
        dsl.select(ACTIVITIES.START_TIME_LOCAL)
            .from(ACTIVITIES)
            .where(ACTIVITIES.ATHLETE_ID.eq(athleteId))
            .and(ACTIVITIES.START_TIME_LOCAL.isNotNull())
            .fetch { record -> record[ACTIVITIES.START_TIME_LOCAL]!!.toLocalDate() }
            .toSet()

    fun getZoneTimes(athleteId: Short, from: LocalDate, to: LocalDate): List<ZoneTime> =
        dsl.select(ACTIVITIES.ACTIVITY_ID, ACTIVITIES.START_TIME_LOCAL, ACTIVITY_HR_ZONES.ZONE, ACTIVITY_HR_ZONES.SECONDS)
            .from(ACTIVITIES)
            .join(ACTIVITY_HR_ZONES).on(ACTIVITY_HR_ZONES.ACTIVITY_ID.eq(ACTIVITIES.ACTIVITY_ID))
            .where(ACTIVITIES.ATHLETE_ID.eq(athleteId))
            .and(ACTIVITIES.START_TIME_LOCAL.ge(from.atStartOfDay()))
            .and(ACTIVITIES.START_TIME_LOCAL.lt(to.plusDays(1).atStartOfDay()))
            .fetch()
            .groupBy { record -> record[ACTIVITIES.ACTIVITY_ID] }
            .values
            .map { zoneRecords ->
                ZoneTime(
                    date = zoneRecords.first()[ACTIVITIES.START_TIME_LOCAL]!!.toLocalDate(),
                    secondsByZone = zoneRecords.associate { record ->
                        record[ACTIVITY_HR_ZONES.ZONE]!!.toInt() to (record[ACTIVITY_HR_ZONES.SECONDS] ?: 0f).toDouble()
                    },
                )
            }

    // Never selects source_raw whole: it is large, and carries more than the engine needs.
    private fun getActivityRows(athleteId: Short): List<ActivityRow> =
        dsl.select(
            ACTIVITIES.SOURCE_ACTIVITY_ID,
            ACTIVITIES.SOURCE_TYPE_KEY,
            SPORTS.SPORT_KEY,
            ACTIVITIES.START_TIME_LOCAL,
            ACTIVITIES.DURATION_S,
            ACTIVITIES.MOVING_DURATION_S,
            ACTIVITIES.ELAPSED_DURATION_S,
            ACTIVITIES.DISTANCE_M,
            ACTIVITIES.AVG_HR,
            NORMALIZED_POWER_W,
            AVG_POWER_W,
        )
            .from(ACTIVITIES)
            .join(SPORTS).on(SPORTS.SPORT_ID.eq(ACTIVITIES.SPORT_ID))
            .where(ACTIVITIES.ATHLETE_ID.eq(athleteId))
            .and(ACTIVITIES.START_TIME_LOCAL.isNotNull())
            .and(ACTIVITIES.DURATION_S.isNotNull())
            .orderBy(ACTIVITIES.START_TIME_LOCAL)
            .fetch { record ->
                ActivityRow(
                    sourceActivityId = record[ACTIVITIES.SOURCE_ACTIVITY_ID]!!,
                    sourceTypeKey = record[ACTIVITIES.SOURCE_TYPE_KEY],
                    sport = Sport.valueOf(record[SPORTS.SPORT_KEY]!!.uppercase()),
                    start = record[ACTIVITIES.START_TIME_LOCAL]!!,
                    durationS = record[ACTIVITIES.DURATION_S]!!,
                    movingDurationS = record[ACTIVITIES.MOVING_DURATION_S],
                    elapsedDurationS = record[ACTIVITIES.ELAPSED_DURATION_S],
                    distanceM = record[ACTIVITIES.DISTANCE_M],
                    avgHr = record[ACTIVITIES.AVG_HR]?.toDouble(),
                    normalizedPowerW = record[NORMALIZED_POWER_W],
                    avgPowerW = record[AVG_POWER_W],
                )
            }

    private class ActivityRow(
        val sourceActivityId: String,
        val sourceTypeKey: String?,
        val sport: Sport,
        val start: LocalDateTime,
        val durationS: Double,
        val movingDurationS: Double?,
        val elapsedDurationS: Double?,
        val distanceM: Double?,
        val avgHr: Double?,
        val normalizedPowerW: Double?,
        val avgPowerW: Double?,
    )

    private companion object {
        const val OPEN_WATER_SWIMMING = "open_water_swimming"

        // Power is not a column: Garmin's summary keeps it in the raw payload.
        val NORMALIZED_POWER_W: Field<Double?> =
            DSL.jsonbGetAttributeAsText(ACTIVITIES.SOURCE_RAW, "normPower").cast(SQLDataType.DOUBLE)
        val AVG_POWER_W: Field<Double?> =
            DSL.jsonbGetAttributeAsText(ACTIVITIES.SOURCE_RAW, "avgPower").cast(SQLDataType.DOUBLE)
    }
}
