package multisport.infrastructure.outbound

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.MissingNode
import jakarta.enterprise.context.ApplicationScoped
import multisport.jooq.tables.references.DAILY_RECOVERY
import org.jooq.DSLContext
import org.jooq.JSONB
import org.jooq.impl.DSL
import java.time.LocalDate

data class GarminRecoveryDay(val date: LocalDate, val sleep: JsonNode?, val hrv: JsonNode?, val stats: JsonNode?)

@ApplicationScoped
class GarminRecoveryRepository(private val dsl: DSLContext, private val objectMapper: ObjectMapper) {

    fun getNewestDate(athleteId: Short): LocalDate? =
        dsl.select(DSL.max(DAILY_RECOVERY.DATE))
            .from(DAILY_RECOVERY)
            .where(DAILY_RECOVERY.ATHLETE_ID.eq(athleteId))
            .fetchOne()
            ?.value1()

    fun createOrUpdate(athleteId: Short, day: GarminRecoveryDay) {
        val sleep = day.sleep ?: MissingNode.getInstance()
        val hrv = day.hrv ?: MissingNode.getInstance()
        val stats = day.stats ?: MissingNode.getInstance()
        val hasData = sleep.int("sleepTimeSeconds") != null || hrv.int("lastNightAvg") != null || stats.int("restingHeartRate") != null
        if (!hasData) return

        val columns = mapOf(
            DAILY_RECOVERY.SLEEP_START to sleep.utcTime("sleepStartTimestampGMT"),
            DAILY_RECOVERY.SLEEP_END to sleep.utcTime("sleepEndTimestampGMT"),
            DAILY_RECOVERY.SLEEP_SECONDS to sleep.int("sleepTimeSeconds"),
            DAILY_RECOVERY.SLEEP_SCORE to sleep.path("sleepScores").path("overall").short("value"),
            DAILY_RECOVERY.DEEP_SECONDS to sleep.int("deepSleepSeconds"),
            DAILY_RECOVERY.REM_SECONDS to sleep.int("remSleepSeconds"),
            DAILY_RECOVERY.LIGHT_SECONDS to sleep.int("lightSleepSeconds"),
            DAILY_RECOVERY.AWAKE_SECONDS to sleep.int("awakeSleepSeconds"),
            DAILY_RECOVERY.HRV_OVERNIGHT_MS to hrv.float("lastNightAvg"),
            DAILY_RECOVERY.HRV_STATUS to hrv.text("status"),
            DAILY_RECOVERY.HRV_WEEKLY_AVG_MS to hrv.float("weeklyAvg"),
            DAILY_RECOVERY.RESTING_HR to stats.short("restingHeartRate"),
            DAILY_RECOVERY.BODY_BATTERY_WAKE to stats.short("bodyBatteryAtWakeTime"),
            DAILY_RECOVERY.BODY_BATTERY_HIGH to stats.short("bodyBatteryHighestValue"),
            DAILY_RECOVERY.BODY_BATTERY_LOW to stats.short("bodyBatteryLowestValue"),
            DAILY_RECOVERY.STRESS_AVG to stats.short("averageStressLevel"),
            DAILY_RECOVERY.SOURCE_RAW to JSONB.valueOf(
                objectMapper.writeValueAsString(mapOf("sleep" to day.sleep, "hrv" to day.hrv, "stats" to day.stats)),
            ),
            DAILY_RECOVERY.INGESTED_AT to DSL.currentOffsetDateTime(),
        )
        dsl.insertInto(DAILY_RECOVERY)
            .set(DAILY_RECOVERY.ATHLETE_ID, athleteId)
            .set(DAILY_RECOVERY.DATE, day.date)
            .set(columns)
            .onConflict(DAILY_RECOVERY.ATHLETE_ID, DAILY_RECOVERY.DATE)
            .doUpdate()
            .set(columns)
            .execute()
    }
}
