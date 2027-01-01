package multisport.infrastructure.outbound

import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.load.Thresholds
import multisport.jooq.tables.references.ATHLETES
import org.jooq.DSLContext

/** [thresholds] has no resting heart rate: it comes from the recovery data. */
data class Athlete(val athleteId: Short, val name: String, val thresholds: Thresholds)

@ApplicationScoped
class AthleteRepository(private val dsl: DSLContext) {

    // There is no login yet, so the API serves the only athlete.
    fun getAthlete(): Athlete {
        val record = dsl.selectFrom(ATHLETES).orderBy(ATHLETES.ATHLETE_ID).limit(1).fetchOne()
            ?: error("The athletes table is empty.")
        return Athlete(
            athleteId = record.athleteId!!,
            name = record.name!!,
            thresholds = Thresholds(
                ftpWatts = record.ftpWatts?.toInt(),
                lthrBikeBpm = record.lthrBikeBpm?.toInt(),
                lthrRunBpm = record.lthrRunBpm?.toInt(),
            ),
        )
    }
}
