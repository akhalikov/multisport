package multisport.infrastructure.inbound

import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import multisport.application.AthletesQuery

@Path("/api/athlete")
@Produces(MediaType.APPLICATION_JSON)
class AthleteResource(private val athletesQuery: AthletesQuery) {

    @GET
    fun get(): AthleteResponse = AthleteMapper.toResponse(athletesQuery.get())
}
