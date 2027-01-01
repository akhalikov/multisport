package multisport.infrastructure.inbound

import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.junit.jupiter.api.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

@QuarkusTest
class SessionResourceTest {

    @Inject
    lateinit var testSession: TestSession

    @Test
    fun `delete removes the session cookie`() {
        // when
        val response = testSession.given().delete("/api/session")

        // then
        assertEquals(204, response.statusCode)
        val setSessionCookie = response.headers.getValues("Set-Cookie").single()
        assertContains(setSessionCookie, "multisport_session=;")
        assertContains(setSessionCookie, "Path=/")
        assertContains(setSessionCookie, "Max-Age=0")
        assertContains(setSessionCookie, "Secure")
        assertContains(setSessionCookie, "HttpOnly")
        assertContains(setSessionCookie, "SameSite=Strict")
    }
}
