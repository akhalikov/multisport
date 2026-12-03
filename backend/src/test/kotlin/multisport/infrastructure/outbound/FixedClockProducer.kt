package multisport.infrastructure.outbound

import jakarta.annotation.Priority
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.inject.Alternative
import jakarta.enterprise.inject.Produces
import jakarta.inject.Singleton
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

@ApplicationScoped
class FixedClockProducer {

    @Produces
    @Singleton
    @Alternative
    @Priority(1)
    fun clock(): Clock = Clock.fixed(TODAY.atTime(10, 0).atZone(WARSAW).toInstant(), WARSAW)

    companion object {
        val TODAY: LocalDate = LocalDate.of(2026, 12, 2)
        private val WARSAW = ZoneId.of("Europe/Warsaw")
    }
}
