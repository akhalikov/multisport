package multisport.infrastructure.inbound

import io.quarkus.test.common.QuarkusTestResource
import io.quarkus.test.junit.QuarkusTest
import io.restassured.RestAssured.given
import jakarta.inject.Inject
import multisport.infrastructure.outbound.FakeStrava
import org.junit.jupiter.api.Test
import java.net.URI
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@QuarkusTest
@QuarkusTestResource(FakeStrava::class)
class LoginResourceTest {

    @Inject
    lateinit var sessionCookie: SessionCookie

    @Test
    fun `start sends the browser to Strava with the state of the cookie`() {
        // when
        val response = given().redirects().follow(false).get("/api/login/strava")

        // then
        assertEquals(303, response.statusCode)
        val location = URI(response.header("Location"))
        assertEquals("/oauth/authorize", location.path)
        assertEquals(
            "client_id=77&redirect_uri=https://app.test/api/login/strava/callback&response_type=code&scope=read" +
                "&state=${response.cookie("multisport_strava_state")}",
            location.query,
        )
    }

    @Test
    fun `callback sets a session cookie for the allowed athlete`() {
        // when
        val response = given().redirects().follow(false)
            .cookie("multisport_strava_state", "state-value")
            .get("/api/login/strava/callback?state=state-value&code=code&scope=read")

        // then
        assertEquals(303, response.statusCode)
        assertEquals("https://app.test/", response.header("Location"))
        assertTrue(sessionCookie.isValid(response.cookie("multisport_session")))
        val setSessionCookie = response.headers.getValues("Set-Cookie").single { it.startsWith("multisport_session=") }
        assertContains(setSessionCookie, "Path=/")
        assertContains(setSessionCookie, "Max-Age=2592000")
        assertContains(setSessionCookie, "Secure")
        assertContains(setSessionCookie, "HttpOnly")
        assertContains(setSessionCookie, "SameSite=Strict")
    }
}
