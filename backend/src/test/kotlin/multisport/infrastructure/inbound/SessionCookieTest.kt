package multisport.infrastructure.inbound

import jakarta.ws.rs.core.NewCookie
import multisport.application.Session
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SessionCookieTest {
    private val now = Instant.parse("2026-12-02T09:00:00Z")
    private val session = Session(now.plus(Duration.ofDays(30)))
    private val sessionCookie = SessionCookie(Clock.fixed(now, ZoneOffset.UTC), "correct-password")

    @Test
    fun `create returns a secure cookie that lasts as long as the session`() {
        // when
        val cookie = sessionCookie.create(session)

        // then
        assertEquals("multisport_session", cookie.name)
        assertEquals("/", cookie.path)
        assertEquals(2_592_000, cookie.maxAge)
        assertTrue(cookie.isHttpOnly)
        assertTrue(cookie.isSecure)
        assertEquals(NewCookie.SameSite.STRICT, cookie.sameSite)
    }

    @Test
    fun `isValid accepts the cookie that create returned`() {
        // given
        val cookie = sessionCookie.create(session)

        // when
        val valid = sessionCookie.isValid(cookie.value)

        // then
        assertTrue(valid)
    }

    @Test
    fun `isValid rejects a missing cookie`() {
        // when
        val valid = sessionCookie.isValid(null)

        // then
        assertFalse(valid)
    }

    @Test
    fun `isValid rejects an empty cookie`() {
        // when
        val valid = sessionCookie.isValid("")

        // then
        assertFalse(valid)
    }

    @Test
    fun `isValid rejects a cookie without a dot`() {
        // when
        val valid = sessionCookie.isValid("not-a-cookie")

        // then
        assertFalse(valid)
    }

    @Test
    fun `isValid rejects a cookie without an end date`() {
        // given
        val signature = sessionCookie.create(session).value.substringAfter('.')

        // when
        val valid = sessionCookie.isValid(".$signature")

        // then
        assertFalse(valid)
    }

    @Test
    fun `isValid rejects a cookie without a signature`() {
        // when
        val valid = sessionCookie.isValid("${session.expiresAt.epochSecond}.")

        // then
        assertFalse(valid)
    }

    @Test
    fun `isValid rejects a cookie whose end date was changed after signing`() {
        // given
        val signature = sessionCookie.create(session).value.substringAfter('.')
        val laterEndDate = session.expiresAt.epochSecond + 1

        // when
        val valid = sessionCookie.isValid("$laterEndDate.$signature")

        // then
        assertFalse(valid)
    }

    @Test
    fun `isValid rejects a cookie that another password signed`() {
        // given
        val cookieOfOtherPassword = SessionCookie(Clock.fixed(now, ZoneOffset.UTC), "other-password").create(session)

        // when
        val valid = sessionCookie.isValid(cookieOfOtherPassword.value)

        // then
        assertFalse(valid)
    }

    @Test
    fun `isValid rejects a cookie when its session has ended`() {
        // given
        val cookie = sessionCookie.create(session)
        val clockAtSessionEnd = Clock.fixed(session.expiresAt, ZoneOffset.UTC)

        // when
        val valid = SessionCookie(clockAtSessionEnd, "correct-password").isValid(cookie.value)

        // then
        assertFalse(valid)
    }

    @Test
    fun `isValid accepts a cookie until the second its session ends`() {
        // given
        val cookie = sessionCookie.create(session)
        val clockOneSecondBeforeSessionEnd = Clock.fixed(session.expiresAt.minusSeconds(1), ZoneOffset.UTC)

        // when
        val valid = SessionCookie(clockOneSecondBeforeSessionEnd, "correct-password").isValid(cookie.value)

        // then
        assertTrue(valid)
    }
}
