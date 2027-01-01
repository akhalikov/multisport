package multisport.infrastructure.inbound

import jakarta.ws.rs.CookieParam
import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.QueryParam
import jakarta.ws.rs.core.Response
import jakarta.ws.rs.core.UriBuilder
import multisport.application.AthleteNotAllowedException
import multisport.application.CreateSessionAction
import multisport.application.LoginException
import multisport.application.StravaLoginFailedException
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.net.URI

@Path(LoginResource.PATH)
class LoginResource(
    private val createSessionAction: CreateSessionAction,
    private val sessionCookie: SessionCookie,
    private val loginStateCookie: LoginStateCookie,
    // Not taken from the request: Railway's proxy and the Vite dev server both change its host.
    @param:ConfigProperty(name = "app.url") private val appUrl: String,
    @param:ConfigProperty(name = "strava.url") private val stravaUrl: String,
    @param:ConfigProperty(name = "strava.client-id") private val stravaClientId: String,
) {

    @GET
    fun start(): Response {
        val stateCookie = loginStateCookie.create()
        val authorizeUrl = UriBuilder.fromUri("$stravaUrl/oauth/authorize")
            .queryParam("client_id", stravaClientId)
            .queryParam("redirect_uri", "$appUrl$CALLBACK_PATH")
            .queryParam("response_type", "code")
            .queryParam("scope", "read")
            .queryParam("state", stateCookie.value)
            .build()
        return Response.seeOther(authorizeUrl).cookie(stateCookie).build()
    }

    @GET
    @Path("/callback")
    fun callback(
        @CookieParam(LoginStateCookie.NAME) cookieState: String?,
        @QueryParam("state") state: String?,
        @QueryParam("code") code: String?,
        @QueryParam("error") error: String?,
    ): Response {
        if (cookieState.isNullOrEmpty() || cookieState != state) return loginFailed("expired")
        if (error == "access_denied") return loginFailed("denied")
        if (error != null || code == null) return loginFailed("failed")
        return try {
            val session = createSessionAction.create(CreateSessionAction.Params(code))
            Response.seeOther(URI("$appUrl/")).cookie(sessionCookie.create(session), loginStateCookie.delete()).build()
        } catch (exception: LoginException) {
            loginFailed(
                when (exception) {
                    is AthleteNotAllowedException -> "not-allowed"
                    is StravaLoginFailedException -> "failed"
                },
            )
        }
    }

    private fun loginFailed(reason: String): Response =
        Response.seeOther(URI("$appUrl/?login=$reason")).cookie(loginStateCookie.delete()).build()

    companion object {
        const val PATH = "/api/login/strava"
        const val CALLBACK_PATH = "$PATH/callback"
    }
}
