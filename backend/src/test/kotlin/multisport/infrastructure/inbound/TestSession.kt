package multisport.infrastructure.inbound

import io.restassured.RestAssured
import io.restassured.specification.RequestSpecification
import jakarta.enterprise.context.ApplicationScoped
import multisport.application.Session
import java.time.Clock
import java.time.Duration

@ApplicationScoped
class TestSession(clock: Clock, sessionCookie: SessionCookie) {
    private val cookie = sessionCookie.create(Session(clock.instant().plus(Duration.ofDays(30))))

    fun given(): RequestSpecification = RestAssured.given().cookie(cookie.name, cookie.value)
}
