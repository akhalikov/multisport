package multisport.infrastructure.inbound

import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.QueryParam
import jakarta.ws.rs.core.MediaType
import multisport.application.ReadinessQuery

@Path("/api/today")
@Produces(MediaType.APPLICATION_JSON)
class TodayResource(private val readinessQuery: ReadinessQuery) {

    @GET
    fun get(@QueryParam("legsSore") legsSore: Boolean?): TodayResponse =
        TodayMapper.toResponse(readinessQuery.get(ReadinessQuery.Params(legsSore)))
}
