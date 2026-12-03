package multisport.infrastructure.inbound

import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.QueryParam
import jakarta.ws.rs.core.MediaType
import multisport.application.FitnessQuery
import java.time.LocalDate

@Path("/api/fitness")
@Produces(MediaType.APPLICATION_JSON)
class FitnessResource(private val fitnessQuery: FitnessQuery) {

    @GET
    fun get(@QueryParam("from") from: LocalDate?, @QueryParam("to") to: LocalDate?): FitnessResponse =
        FitnessMapper.toResponse(fitnessQuery.get(FitnessQuery.Params(from, to)))
}
