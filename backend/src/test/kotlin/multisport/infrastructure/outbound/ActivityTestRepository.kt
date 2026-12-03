package multisport.infrastructure.outbound

import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.Sport
import multisport.jooq.tables.references.ACTIVITIES
import multisport.jooq.tables.references.ACTIVITY_HR_ZONES
import multisport.jooq.tables.references.SPORTS
import org.jooq.DSLContext
import org.jooq.JSONB
import org.jooq.impl.DSL
import java.time.LocalDateTime
import java.time.ZoneId

// Production has no activity write path: the Garmin ingest is the Python pipeline.
@ApplicationScoped
class ActivityTestRepository(private val dsl: DSLContext) {

    fun create(
        athleteId: Short,
        sourceActivityId: String,
        sport: Sport,
        start: LocalDateTime,
        durationS: Double,
        movingDurationS: Double? = null,
        elapsedDurationS: Double? = null,
        distanceM: Double? = null,
        avgHr: Double? = null,
        normalizedPowerW: Double? = null,
        secondsByZone: Map<Int, Double> = emptyMap(),
    ) {
        val activityId = dsl.insertInto(ACTIVITIES)
            .set(ACTIVITIES.SOURCE_ACTIVITY_ID, sourceActivityId)
            .set(ACTIVITIES.ATHLETE_ID, athleteId)
            .set(ACTIVITIES.SPORT_ID, DSL.select(SPORTS.SPORT_ID).from(SPORTS).where(SPORTS.SPORT_KEY.eq(sport.name.lowercase())))
            .set(ACTIVITIES.START_TIME_GMT, start.atZone(WARSAW).toOffsetDateTime())
            .set(ACTIVITIES.START_TIME_LOCAL, start)
            .set(ACTIVITIES.DURATION_S, durationS)
            .set(ACTIVITIES.MOVING_DURATION_S, movingDurationS)
            .set(ACTIVITIES.ELAPSED_DURATION_S, elapsedDurationS)
            .set(ACTIVITIES.DISTANCE_M, distanceM)
            .set(ACTIVITIES.AVG_HR, avgHr?.toFloat())
            .set(ACTIVITIES.SOURCE_RAW, sourceRaw(normalizedPowerW))
            .returning(ACTIVITIES.ACTIVITY_ID)
            .fetchOne()!!
            .activityId!!
        secondsByZone.forEach { (zone, seconds) ->
            dsl.insertInto(ACTIVITY_HR_ZONES)
                .set(ACTIVITY_HR_ZONES.ACTIVITY_ID, activityId)
                .set(ACTIVITY_HR_ZONES.ZONE, zone.toShort())
                .set(ACTIVITY_HR_ZONES.SECONDS, seconds.toFloat())
                .execute()
        }
    }

    private fun sourceRaw(normalizedPowerW: Double?): JSONB =
        JSONB.valueOf(if (normalizedPowerW == null) "{}" else """{"normPower": $normalizedPowerW}""")

    private companion object {
        val WARSAW: ZoneId = ZoneId.of("Europe/Warsaw")
    }
}
