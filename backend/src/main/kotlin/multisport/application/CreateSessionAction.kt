package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.time.Instant

data class Session(val expiresAt: Instant)

@ApplicationScoped
class CreateSessionAction(
    private val clock: Clock,
    @ConfigProperty(name = "app.password") appPassword: String,
) {
    // Both sides are hashed to the same length, so the comparison time does not depend on the input.
    private val appPasswordDigest = sha256(appPassword)

    data class Params(val password: String)

    fun create(params: Params): Session {
        if (!isAppPassword(params.password)) throw InvalidPasswordException()
        return Session(clock.instant().plus(Duration.ofDays(SESSION_LIFETIME_DAYS)))
    }

    private fun isAppPassword(password: String): Boolean = MessageDigest.isEqual(sha256(password), appPasswordDigest)

    private fun sha256(text: String): ByteArray = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())

    private companion object {
        const val SESSION_LIFETIME_DAYS = 30L
    }
}
