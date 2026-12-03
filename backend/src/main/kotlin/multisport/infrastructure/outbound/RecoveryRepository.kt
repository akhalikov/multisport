package multisport.infrastructure.outbound

import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.load.RecoveryDay
import multisport.jooq.tables.references.DAILY_RECOVERY
import org.jooq.DSLContext
import kotlin.math.roundToInt

@ApplicationScoped
class RecoveryRepository(private val dsl: DSLContext) {

    fun getRecoveryDays(athleteId: Short): List<RecoveryDay> =
        dsl.select(
            DAILY_RECOVERY.DATE,
            DAILY_RECOVERY.HRV_OVERNIGHT_MS,
            DAILY_RECOVERY.HRV_STATUS,
            DAILY_RECOVERY.RESTING_HR,
            DAILY_RECOVERY.SLEEP_SECONDS,
        )
            .from(DAILY_RECOVERY)
            .where(DAILY_RECOVERY.ATHLETE_ID.eq(athleteId))
            .orderBy(DAILY_RECOVERY.DATE)
            .fetch { record ->
                RecoveryDay(
                    date = record[DAILY_RECOVERY.DATE]!!,
                    hrvOvernightMs = record[DAILY_RECOVERY.HRV_OVERNIGHT_MS]?.toDouble(),
                    hrvStatus = record[DAILY_RECOVERY.HRV_STATUS],
                    restingHr = record[DAILY_RECOVERY.RESTING_HR]?.toInt(),
                    sleepSeconds = record[DAILY_RECOVERY.SLEEP_SECONDS],
                )
            }

    fun getRestingHr(athleteId: Short): Int? =
        dsl.select(DAILY_RECOVERY.RESTING_HR)
            .from(DAILY_RECOVERY)
            .where(DAILY_RECOVERY.ATHLETE_ID.eq(athleteId))
            .and(DAILY_RECOVERY.RESTING_HR.isNotNull())
            .orderBy(DAILY_RECOVERY.DATE.desc())
            .limit(RESTING_HR_NIGHTS)
            .fetch(DAILY_RECOVERY.RESTING_HR)
            .filterNotNull()
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.roundToInt()

    private companion object {
        const val RESTING_HR_NIGHTS = 7
    }
}
