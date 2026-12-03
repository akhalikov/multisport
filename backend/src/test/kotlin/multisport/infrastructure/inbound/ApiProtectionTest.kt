package multisport.infrastructure.inbound

import io.quarkus.test.junit.QuarkusTest
import io.restassured.RestAssured.given
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

@QuarkusTest
class ApiProtectionTest {

    @Test
    fun `get answers 401 to an api request without a session cookie`() {
        // when
        val response = given().get("/api/today")

        // then
        assertEquals(401, response.statusCode)
        assertEquals("Not logged in.", response.jsonPath().getString("message"))
    }

    @Test
    fun `get leaves the health check open`() {
        // when
        val response = given().get("/q/health")

        // then
        assertEquals(200, response.statusCode)
    }
}
