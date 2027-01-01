package multisport.infrastructure.inbound

import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import multisport.application.GarminSyncsQuery

@Path("/api/garmin-sync")
@Produces(MediaType.APPLICATION_JSON)
class GarminSyncResource(private val garminSyncsQuery: GarminSyncsQuery) {

    @GET
    fun get(): GarminSyncResponse = GarminSyncMapper.toResponse(garminSyncsQuery.get())
}
