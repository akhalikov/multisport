package multisport.infrastructure.inbound

import io.quarkus.test.junit.QuarkusTest
import io.restassured.RestAssured.given
import io.restassured.http.ContentType
import jakarta.inject.Inject
import org.eclipse.microprofile.config.inject.ConfigProperty
import org.junit.jupiter.api.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@QuarkusTest
class LoginResourceTest {

    @Inject
    lateinit var sessionCookie: SessionCookie

    @Inject
    @ConfigProperty(name = "app.password")
    lateinit var appPassword: String

    @Test
    fun `create sets a session cookie when the password is right`() {
        // when
        val response = given().contentType(ContentType.JSON).body(mapOf("password" to appPassword)).post("/api/login")

        // then
        assertEquals(204, response.statusCode)
        assertTrue(sessionCookie.isValid(response.cookie("multisport_session")))
        val setCookie = response.header("Set-Cookie")
        assertContains(setCookie, "Path=/")
        assertContains(setCookie, "Max-Age=2592000")
        assertContains(setCookie, "Secure")
        assertContains(setCookie, "HttpOnly")
        assertContains(setCookie, "SameSite=Strict")
    }
}
