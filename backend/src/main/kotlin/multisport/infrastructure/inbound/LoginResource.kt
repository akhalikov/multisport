package multisport.infrastructure.inbound

import jakarta.ws.rs.Consumes
import jakarta.ws.rs.POST
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import multisport.application.CreateSessionAction

@Path(LoginResource.PATH)
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
class LoginResource(
    private val createSessionAction: CreateSessionAction,
    private val sessionCookie: SessionCookie,
) {

    @POST
    fun create(request: LoginRequest): Response {
        val session = createSessionAction.create(CreateSessionAction.Params(request.password))
        return Response.noContent().cookie(sessionCookie.create(session)).build()
    }

    companion object {
        const val PATH = "/api/login"
    }
}
