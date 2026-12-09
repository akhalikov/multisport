package multisport.infrastructure.inbound

import jakarta.ws.rs.Consumes
import jakarta.ws.rs.GET
import jakarta.ws.rs.POST
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import multisport.application.CreateWeekSessionsAction
import multisport.application.WeekSessionsQuery
import multisport.engine.plan.PlannedSession
import java.time.LocalDate

@Path("/api/weeks/{monday}/sessions")
@Produces(MediaType.APPLICATION_JSON)
class WeekSessionsResource(
    private val weekSessionsQuery: WeekSessionsQuery,
    private val createWeekSessionsAction: CreateWeekSessionsAction,
) {

    @GET
    fun get(@PathParam("monday") monday: LocalDate): WeekSessionsResponse =
        WeekSessionsMapper.toResponse(weekSessionsQuery.get(WeekSessionsQuery.Params(monday)))

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    fun create(@PathParam("monday") monday: LocalDate, request: WeekSessionsRequest): WeekSessionsResponse =
        WeekSessionsMapper.toResponse(
            createWeekSessionsAction.create(
                CreateWeekSessionsAction.Params(
                    weekStart = monday,
                    sessions = request.sessions.map { session ->
                        PlannedSession(
                            date = session.date,
                            kind = session.kind,
                            durationS = session.durationS,
                            runDistanceM = session.runDistanceM,
                            title = session.title,
                            qualityRun = session.qualityRun,
                            sport = session.sport,
                            description = session.description,
                            steps = session.steps,
                        )
                    },
                ),
            ),
        )
}
