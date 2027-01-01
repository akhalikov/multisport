package multisport.infrastructure.inbound

import jakarta.ws.rs.container.ContainerRequestContext
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response.Status
import org.jboss.resteasy.reactive.RestResponse
import org.jboss.resteasy.reactive.server.ServerRequestFilter

class SessionFilter(private val sessionCookie: SessionCookie) {

    @ServerRequestFilter(preMatching = true)
    fun filter(requestContext: ContainerRequestContext): RestResponse<ErrorResponse>? {
        if (!isProtected(requestContext.uriInfo.path)) return null
        if (sessionCookie.isValid(requestContext.cookies[SessionCookie.NAME]?.value)) return null
        return RestResponse.ResponseBuilder.create(Status.UNAUTHORIZED, ErrorResponse("Not logged in."))
            .type(MediaType.APPLICATION_JSON_TYPE)
            .build()
    }

    // Every path under /api is closed unless it is listed here, so a new resource is protected by default.
    private fun isProtected(path: String): Boolean =
        (path == "/api" || path.startsWith("/api/")) && path !in OPEN_PATHS

    private companion object {
        val OPEN_PATHS = setOf(LoginResource.PATH, LoginResource.CALLBACK_PATH)
    }
}
