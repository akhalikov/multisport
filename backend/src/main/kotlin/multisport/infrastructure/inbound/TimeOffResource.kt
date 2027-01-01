package multisport.infrastructure.inbound

import jakarta.ws.rs.Consumes
import jakarta.ws.rs.DELETE
import jakarta.ws.rs.GET
import jakarta.ws.rs.POST
import jakarta.ws.rs.PUT
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import multisport.application.CreateTimeOffAction
import multisport.application.DeleteTimeOffAction
import multisport.application.TimeOffPeriodsQuery
import multisport.application.UpdateTimeOffAction
import multisport.engine.load.TimeOffPeriod
import org.jboss.resteasy.reactive.ResponseStatus

@Path("/api/time-off")
@Produces(MediaType.APPLICATION_JSON)
class TimeOffResource(
    private val timeOffPeriodsQuery: TimeOffPeriodsQuery,
    private val createTimeOffAction: CreateTimeOffAction,
    private val updateTimeOffAction: UpdateTimeOffAction,
    private val deleteTimeOffAction: DeleteTimeOffAction,
) {

    @GET
    fun get(): List<TimeOffResponse> = timeOffPeriodsQuery.get().map(TimeOffMapper::toResponse)

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @ResponseStatus(201)
    fun create(request: TimeOffRequest): TimeOffResponse =
        TimeOffMapper.toResponse(
            createTimeOffAction.create(
                CreateTimeOffAction.Params(
                    TimeOffPeriod(request.type, request.firstDay, request.lastDay, request.note),
                ),
            ),
        )

    @PUT
    @Path("/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    fun update(@PathParam("id") periodId: Long, request: TimeOffRequest): TimeOffResponse =
        TimeOffMapper.toResponse(
            updateTimeOffAction.update(
                UpdateTimeOffAction.Params(
                    periodId = periodId,
                    period = TimeOffPeriod(request.type, request.firstDay, request.lastDay, request.note),
                ),
            ),
        )

    @DELETE
    @Path("/{id}")
    fun delete(@PathParam("id") periodId: Long) = deleteTimeOffAction.delete(DeleteTimeOffAction.Params(periodId))
}
