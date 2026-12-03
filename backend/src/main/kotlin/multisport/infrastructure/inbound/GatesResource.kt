package multisport.infrastructure.inbound

import jakarta.ws.rs.GET
import jakarta.ws.rs.POST
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import multisport.application.CreateGateConfirmationAction
import multisport.application.GatesQuery
import org.jboss.resteasy.reactive.ResponseStatus

@Path("/api/gates")
@Produces(MediaType.APPLICATION_JSON)
class GatesResource(
    private val gatesQuery: GatesQuery,
    private val createGateConfirmationAction: CreateGateConfirmationAction,
) {

    @GET
    fun get(): GatesResponse = GatesMapper.toResponse(gatesQuery.get())

    @POST
    @Path("/{key}/confirmation")
    @ResponseStatus(201)
    fun createConfirmation(@PathParam("key") gateKey: String): GateConfirmationResponse =
        GateConfirmationMapper.toResponse(
            createGateConfirmationAction.create(CreateGateConfirmationAction.Params(gateKey)),
        )
}
