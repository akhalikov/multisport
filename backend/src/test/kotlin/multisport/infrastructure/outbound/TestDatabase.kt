package multisport.infrastructure.outbound

import jakarta.enterprise.context.ApplicationScoped
import multisport.jooq.tables.references.ACTIVITIES
import multisport.jooq.tables.references.ATHLETES
import multisport.jooq.tables.references.DAILY_RECOVERY
import multisport.jooq.tables.references.GARMIN_SYNCS
import multisport.jooq.tables.references.GATE_CONFIRMATIONS
import multisport.jooq.tables.references.PLANNED_SESSIONS
import multisport.jooq.tables.references.TIME_OFF_PERIODS
import org.jooq.DSLContext

@ApplicationScoped
class TestDatabase(private val dsl: DSLContext) {

    // HR zones and splits go with their activity (ON DELETE CASCADE).
    fun clear() {
        dsl.deleteFrom(GARMIN_SYNCS).execute()
        dsl.deleteFrom(PLANNED_SESSIONS).execute()
        dsl.deleteFrom(TIME_OFF_PERIODS).execute()
        dsl.deleteFrom(GATE_CONFIRMATIONS).execute()
        dsl.deleteFrom(DAILY_RECOVERY).execute()
        dsl.deleteFrom(ACTIVITIES).execute()
        dsl.deleteFrom(ATHLETES).execute()
    }
}
