package multisport.infrastructure.inbound

import jakarta.enterprise.context.ApplicationScoped
import jakarta.ws.rs.core.NewCookie
import java.security.SecureRandom
import java.util.Base64

@ApplicationScoped
class LoginStateCookie {
    private val secureRandom = SecureRandom()

    fun create(): NewCookie {
        val state = ByteArray(STATE_BYTES).also(secureRandom::nextBytes)
        return cookie(Base64.getUrlEncoder().withoutPadding().encodeToString(state), LIFETIME_SECONDS)
    }

    fun delete(): NewCookie = cookie("", 0)

    private fun cookie(value: String, maxAgeSeconds: Int): NewCookie =
        NewCookie.Builder(NAME)
            .value(value)
            .path(LoginResource.PATH)
            .maxAge(maxAgeSeconds)
            .httpOnly(true)
            .secure(true)
            // Not Strict: the browser comes back from strava.com and would leave a Strict cookie out.
            .sameSite(NewCookie.SameSite.LAX)
            .build()

    companion object {
        const val NAME = "multisport_strava_state"
        private const val STATE_BYTES = 32
        private const val LIFETIME_SECONDS = 600
    }
}
