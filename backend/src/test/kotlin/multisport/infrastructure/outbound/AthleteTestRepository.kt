package multisport.infrastructure.outbound

import jakarta.enterprise.context.ApplicationScoped
import multisport.jooq.tables.references.ATHLETES
import org.jooq.DSLContext

// Production has no athlete write path: the real row is inserted by hand, once per database (ADR 0012).
@ApplicationScoped
class AthleteTestRepository(private val dsl: DSLContext) {

    fun create() {
        dsl.insertInto(ATHLETES)
            .set(ATHLETES.NAME, "Test Athlete")
            .set(ATHLETES.GARMIN_DISPLAY_NAME, "test-athlete-display-name")
            .set(ATHLETES.FTP_WATTS, 250.toShort())
            .set(ATHLETES.LTHR_BIKE_BPM, 160.toShort())
            .set(ATHLETES.LTHR_RUN_BPM, 170.toShort())
            .execute()
    }
}
