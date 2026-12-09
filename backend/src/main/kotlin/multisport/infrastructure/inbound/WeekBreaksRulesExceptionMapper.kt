package multisport.infrastructure.inbound

import jakarta.ws.rs.core.Response.Status
import multisport.application.WeekBreaksRulesException
import org.jboss.resteasy.reactive.RestResponse
import org.jboss.resteasy.reactive.server.ServerExceptionMapper

class WeekBreaksRulesExceptionMapper {

    @ServerExceptionMapper
    fun toResponse(exception: WeekBreaksRulesException): RestResponse<WeekBreaksRulesResponse> =
        RestResponse.status(
            Status.CONFLICT,
            WeekBreaksRulesResponse(exception.message!!, exception.findings.map(WeekSessionsMapper::toFindingResponse)),
        )
}
