package multisport.infrastructure.inbound

import jakarta.ws.rs.DELETE
import jakarta.ws.rs.Path
import jakarta.ws.rs.core.Response

@Path("/api/session")
class SessionResource(private val sessionCookie: SessionCookie) {

    @DELETE
    fun delete(): Response = Response.noContent().cookie(sessionCookie.delete()).build()
}
