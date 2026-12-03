package multisport.infrastructure.inbound

import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import multisport.application.SeasonPlansQuery

@Path("/api/season")
@Produces(MediaType.APPLICATION_JSON)
class SeasonResource(private val seasonPlansQuery: SeasonPlansQuery) {

    @GET
    fun get(): SeasonResponse = SeasonMapper.toResponse(seasonPlansQuery.get())
}
