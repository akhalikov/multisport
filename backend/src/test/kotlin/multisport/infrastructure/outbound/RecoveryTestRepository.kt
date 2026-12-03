package multisport.infrastructure.outbound

import jakarta.enterprise.context.ApplicationScoped
import multisport.jooq.tables.references.DAILY_RECOVERY
import org.jooq.DSLContext
import org.jooq.JSONB
import java.time.LocalDate

@ApplicationScoped
class RecoveryTestRepository(private val dsl: DSLContext) {

    fun create(athleteId: Short, date: LocalDate, hrvStatus: String? = null, restingHr: Int? = null) {
        dsl.insertInto(DAILY_RECOVERY)
            .set(DAILY_RECOVERY.ATHLETE_ID, athleteId)
            .set(DAILY_RECOVERY.DATE, date)
            .set(DAILY_RECOVERY.HRV_STATUS, hrvStatus)
            .set(DAILY_RECOVERY.RESTING_HR, restingHr?.toShort())
            .set(DAILY_RECOVERY.SOURCE_RAW, JSONB.valueOf("{}"))
            .execute()
    }
}
