package multisport.infrastructure.inbound

import jakarta.ws.rs.core.NewCookie
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class LoginStateCookieTest {
    private val loginStateCookie = LoginStateCookie()

    @Test
    fun `create returns a short-lived cookie that the browser sends back from Strava`() {
        // when
        val cookie = loginStateCookie.create()

        // then
        assertEquals("multisport_strava_state", cookie.name)
        assertEquals("/api/login/strava", cookie.path)
        assertEquals(600, cookie.maxAge)
        assertTrue(cookie.isHttpOnly)
        assertTrue(cookie.isSecure)
        assertEquals(NewCookie.SameSite.LAX, cookie.sameSite)
    }

    @Test
    fun `create makes a new long value each time`() {
        // when
        val values = List(2) { loginStateCookie.create().value }

        // then
        assertNotEquals(values[0], values[1])
        assertEquals(43, values[0].length)
    }

    @Test
    fun `delete ends the cookie on the same path`() {
        // when
        val cookie = loginStateCookie.delete()

        // then
        assertEquals("multisport_strava_state", cookie.name)
        assertEquals("/api/login/strava", cookie.path)
        assertEquals(0, cookie.maxAge)
    }
}
