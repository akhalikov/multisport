package multisport.infrastructure.inbound

import io.restassured.RestAssured
import io.restassured.specification.RequestSpecification
import jakarta.enterprise.context.ApplicationScoped
import multisport.application.CreateSessionAction
import org.eclipse.microprofile.config.inject.ConfigProperty

@ApplicationScoped
class TestSession(
    createSessionAction: CreateSessionAction,
    sessionCookie: SessionCookie,
    @ConfigProperty(name = "app.password") appPassword: String,
) {
    private val cookie = sessionCookie.create(createSessionAction.create(CreateSessionAction.Params(appPassword)))

    fun given(): RequestSpecification = RestAssured.given().cookie(cookie.name, cookie.value)
}
