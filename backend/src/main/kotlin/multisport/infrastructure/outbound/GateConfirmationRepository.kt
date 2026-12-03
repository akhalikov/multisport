package multisport.infrastructure.outbound

import jakarta.enterprise.context.ApplicationScoped
import multisport.jooq.tables.references.GATE_CONFIRMATIONS
import org.jooq.DSLContext
import java.time.LocalDate

@ApplicationScoped
class GateConfirmationRepository(private val dsl: DSLContext) {

    fun getConfirmations(athleteId: Short): Map<String, LocalDate> =
        dsl.select(GATE_CONFIRMATIONS.GATE_KEY, GATE_CONFIRMATIONS.CONFIRMED_ON)
            .from(GATE_CONFIRMATIONS)
            .where(GATE_CONFIRMATIONS.ATHLETE_ID.eq(athleteId))
            .fetch()
            .associate { record -> record[GATE_CONFIRMATIONS.GATE_KEY]!! to record[GATE_CONFIRMATIONS.CONFIRMED_ON]!! }

    // A read before the insert would let two requests that arrive together both pass.
    fun create(athleteId: Short, gateKey: String, confirmedOn: LocalDate): Boolean =
        dsl.insertInto(GATE_CONFIRMATIONS)
            .set(GATE_CONFIRMATIONS.ATHLETE_ID, athleteId)
            .set(GATE_CONFIRMATIONS.GATE_KEY, gateKey)
            .set(GATE_CONFIRMATIONS.CONFIRMED_ON, confirmedOn)
            .onConflictDoNothing()
            .execute() == 1
}
