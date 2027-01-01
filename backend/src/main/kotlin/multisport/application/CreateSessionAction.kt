package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import multisport.infrastructure.outbound.StravaClient
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.time.Clock
import java.time.Duration
import java.time.Instant

data class Session(val expiresAt: Instant)

@ApplicationScoped
class CreateSessionAction(
    private val clock: Clock,
    private val stravaClient: StravaClient,
    @param:ConfigProperty(name = "strava.athlete-id") private val allowedAthleteId: Long,
) {
    data class Params(val code: String)

    fun create(params: Params): Session {
        val athleteId = stravaClient.getAthleteId(params.code) ?: throw StravaLoginFailedException()
        if (athleteId != allowedAthleteId) throw AthleteNotAllowedException()
        return Session(clock.instant().plus(Duration.ofDays(SESSION_LIFETIME_DAYS)))
    }

    private companion object {
        const val SESSION_LIFETIME_DAYS = 30L
    }
}
