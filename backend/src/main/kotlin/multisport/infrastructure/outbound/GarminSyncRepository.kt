package multisport.infrastructure.outbound

import jakarta.enterprise.context.ApplicationScoped
import multisport.jooq.tables.references.GARMIN_SYNCS
import org.jooq.DSLContext
import org.jooq.impl.DSL
import java.time.Instant
import java.time.ZoneOffset

enum class GarminSyncFailure { KEY_REFUSED, TOO_MANY_REQUESTS, GARMIN_UNAVAILABLE, UNEXPECTED }

data class GarminSync(val startedAt: Instant, val finishedAt: Instant, val failure: GarminSyncFailure?)

@ApplicationScoped
class GarminSyncRepository(private val dsl: DSLContext) {

    fun create(garminSync: GarminSync) {
        dsl.insertInto(GARMIN_SYNCS)
            .set(GARMIN_SYNCS.STARTED_AT, garminSync.startedAt.atOffset(ZoneOffset.UTC))
            .set(GARMIN_SYNCS.FINISHED_AT, garminSync.finishedAt.atOffset(ZoneOffset.UTC))
            .set(GARMIN_SYNCS.FAILURE, garminSync.failure?.name)
            .execute()
    }

    fun getLastSync(): GarminSync? =
        dsl.selectFrom(GARMIN_SYNCS)
            .orderBy(GARMIN_SYNCS.SYNC_ID.desc())
            .limit(1)
            .fetchOne { record ->
                GarminSync(
                    startedAt = record.startedAt!!.toInstant(),
                    finishedAt = record.finishedAt!!.toInstant(),
                    failure = record.failure?.let(GarminSyncFailure::valueOf),
                )
            }

    fun getLastSuccessAt(): Instant? =
        dsl.select(DSL.max(GARMIN_SYNCS.FINISHED_AT))
            .from(GARMIN_SYNCS)
            .where(GARMIN_SYNCS.FAILURE.isNull())
            .fetchOne()
            ?.value1()
            ?.toInstant()
}
