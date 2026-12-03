package multisport.infrastructure.inbound

import jakarta.enterprise.context.ApplicationScoped
import jakarta.ws.rs.core.NewCookie
import multisport.application.Session
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@ApplicationScoped
class SessionCookie(
    private val clock: Clock,
    @ConfigProperty(name = "app.password") appPassword: String,
) {
    // The password is the signing key, so a new password ends every session.
    private val signingKey = SecretKeySpec(appPassword.toByteArray(), HMAC_ALGORITHM)

    fun create(session: Session): NewCookie {
        val expiresAtEpochSecond = session.expiresAt.epochSecond
        return NewCookie.Builder(NAME)
            .value("$expiresAtEpochSecond.${sign(expiresAtEpochSecond)}")
            .path("/")
            .maxAge(Duration.between(clock.instant(), session.expiresAt).seconds.toInt())
            .httpOnly(true)
            .secure(true)
            .sameSite(NewCookie.SameSite.STRICT)
            .build()
    }

    fun isValid(value: String?): Boolean {
        val expiresAtEpochSecond = value?.substringBefore('.')?.toLongOrNull() ?: return false
        val signature = value.substringAfter('.', "")
        return MessageDigest.isEqual(sign(expiresAtEpochSecond).toByteArray(), signature.toByteArray()) &&
            clock.instant().epochSecond < expiresAtEpochSecond
    }

    private fun sign(expiresAtEpochSecond: Long): String {
        val mac = Mac.getInstance(HMAC_ALGORITHM).apply { init(signingKey) }
        val signature = mac.doFinal(expiresAtEpochSecond.toString().toByteArray())
        return Base64.getUrlEncoder().withoutPadding().encodeToString(signature)
    }

    companion object {
        const val NAME = "multisport_session"
        private const val HMAC_ALGORITHM = "HmacSHA256"
    }
}
