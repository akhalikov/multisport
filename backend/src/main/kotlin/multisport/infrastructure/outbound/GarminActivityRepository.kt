package multisport.infrastructure.outbound

import com.fasterxml.jackson.databind.JsonNode
import jakarta.enterprise.context.ApplicationScoped
import multisport.jooq.tables.references.ACTIVITIES
import multisport.jooq.tables.references.ACTIVITY_HR_ZONES
import multisport.jooq.tables.references.ACTIVITY_SPLITS
import multisport.jooq.tables.references.SPORTS
import multisport.jooq.tables.references.SPORT_MAPPINGS
import org.jooq.DSLContext
import org.jooq.JSONB
import org.jooq.impl.DSL
import java.time.LocalDate

@ApplicationScoped
class GarminActivityRepository(private val dsl: DSLContext) {

    fun getNewestDate(athleteId: Short): LocalDate? =
        dsl.select(DSL.max(ACTIVITIES.START_TIME_LOCAL))
            .from(ACTIVITIES)
            .where(ACTIVITIES.ATHLETE_ID.eq(athleteId))
            .and(ACTIVITIES.SOURCE.eq(SOURCE))
            .fetchOne()
            ?.value1()
            ?.toLocalDate()

    fun createOrUpdate(athleteId: Short, activity: JsonNode) {
        val typeKey = activity.path("activityType").text("typeKey")
        val columns = mapOf(
            ACTIVITIES.ATHLETE_ID to athleteId,
            ACTIVITIES.SPORT_ID to sportIdOf(typeKey),
            ACTIVITIES.SOURCE_TYPE_KEY to typeKey,
            ACTIVITIES.NAME to activity.text("activityName"),
            ACTIVITIES.START_TIME_GMT to activity.utcTime("startTimeGMT"),
            ACTIVITIES.START_TIME_LOCAL to activity.localTime("startTimeLocal"),
            ACTIVITIES.END_TIME_GMT to activity.utcTime("endTimeGMT"),
            ACTIVITIES.DURATION_S to activity.double("duration"),
            ACTIVITIES.MOVING_DURATION_S to activity.double("movingDuration"),
            ACTIVITIES.ELAPSED_DURATION_S to activity.double("elapsedDuration"),
            ACTIVITIES.DISTANCE_M to activity.double("distance"),
            ACTIVITIES.AVG_SPEED_MPS to activity.double("averageSpeed"),
            ACTIVITIES.MAX_SPEED_MPS to activity.double("maxSpeed"),
            ACTIVITIES.ELEVATION_GAIN_M to activity.double("elevationGain"),
            ACTIVITIES.ELEVATION_LOSS_M to activity.double("elevationLoss"),
            ACTIVITIES.AVG_HR to activity.float("averageHR"),
            ACTIVITIES.MAX_HR to activity.float("maxHR"),
            ACTIVITIES.CALORIES to activity.float("calories"),
            ACTIVITIES.AEROBIC_TE to activity.float("aerobicTrainingEffect"),
            ACTIVITIES.ANAEROBIC_TE to activity.float("anaerobicTrainingEffect"),
            ACTIVITIES.TE_LABEL to activity.text("trainingEffectLabel"),
            ACTIVITIES.TRAINING_LOAD to activity.float("activityTrainingLoad"),
            ACTIVITIES.LOCATION_NAME to activity.text("locationName"),
            ACTIVITIES.SOURCE_RAW to JSONB.valueOf(activity.toString()),
            ACTIVITIES.INGESTED_AT to DSL.currentOffsetDateTime(),
        )
        val activityId = dsl.insertInto(ACTIVITIES)
            .set(ACTIVITIES.SOURCE, SOURCE)
            .set(ACTIVITIES.SOURCE_ACTIVITY_ID, activity.path("activityId").asText())
            .set(columns)
            .onConflict(ACTIVITIES.SOURCE, ACTIVITIES.SOURCE_ACTIVITY_ID)
            .doUpdate()
            .set(columns)
            .returning(ACTIVITIES.ACTIVITY_ID)
            .fetchOne()!!
            .activityId!!
        createOrUpdateHrZones(activityId, activity)
        createOrUpdateSplits(activityId, activity)
    }

    private fun sportIdOf(typeKey: String?) = DSL.coalesce(
        DSL.field(DSL.select(SPORT_MAPPINGS.SPORT_ID).from(SPORT_MAPPINGS).where(SPORT_MAPPINGS.GARMIN_TYPE_KEY.eq(typeKey))),
        DSL.field(DSL.select(SPORTS.SPORT_ID).from(SPORTS).where(SPORTS.SPORT_KEY.eq("other"))),
    )

    private fun createOrUpdateHrZones(activityId: Long, activity: JsonNode) {
        for (zone in 1..5) {
            val seconds = activity.float("hrTimeInZone_$zone") ?: continue
            dsl.insertInto(ACTIVITY_HR_ZONES)
                .set(ACTIVITY_HR_ZONES.ACTIVITY_ID, activityId)
                .set(ACTIVITY_HR_ZONES.ZONE, zone.toShort())
                .set(ACTIVITY_HR_ZONES.SECONDS, seconds)
                .onConflict(ACTIVITY_HR_ZONES.ACTIVITY_ID, ACTIVITY_HR_ZONES.ZONE)
                .doUpdate()
                .set(ACTIVITY_HR_ZONES.SECONDS, seconds)
                .execute()
        }
    }

    private fun createOrUpdateSplits(activityId: Long, activity: JsonNode) {
        for (split in activity.path("splitSummaries")) {
            val splitType = split.text("splitType") ?: continue
            val columns = mapOf(
                ACTIVITY_SPLITS.NO_OF_SPLITS to split.int("noOfSplits"),
                ACTIVITY_SPLITS.DISTANCE_M to split.float("distance"),
                ACTIVITY_SPLITS.DURATION_S to split.float("duration"),
                ACTIVITY_SPLITS.AVERAGE_SPEED_MPS to split.float("averageSpeed"),
                ACTIVITY_SPLITS.MAX_SPEED_MPS to split.float("maxSpeed"),
                ACTIVITY_SPLITS.TOTAL_ASCENT_M to split.float("totalAscent"),
                ACTIVITY_SPLITS.ELEVATION_LOSS_M to split.float("elevationLoss"),
                ACTIVITY_SPLITS.NUM_CLIMB_SENDS to split.int("numClimbSends"),
                ACTIVITY_SPLITS.NUM_FALLS to split.int("numFalls"),
            )
            dsl.insertInto(ACTIVITY_SPLITS)
                .set(ACTIVITY_SPLITS.ACTIVITY_ID, activityId)
                .set(ACTIVITY_SPLITS.SPLIT_TYPE, splitType)
                .set(columns)
                .onConflict(ACTIVITY_SPLITS.ACTIVITY_ID, ACTIVITY_SPLITS.SPLIT_TYPE)
                .doUpdate()
                .set(columns)
                .execute()
        }
    }

    private companion object {
        const val SOURCE = "garmin"
    }
}
