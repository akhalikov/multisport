package multisport.infrastructure.inbound

import jakarta.ws.rs.core.Response.Status
import multisport.application.GarminSyncTooSoonException
import multisport.application.GateAlreadyConfirmedException
import multisport.application.GateNotFoundException
import multisport.application.InvalidDateRangeException
import multisport.application.InvalidTimeOffException
import multisport.application.InvalidWeekException
import multisport.application.TimeOffNotFoundException
import multisport.application.TimeOffOverlapException
import multisport.application.UseCaseException
import org.jboss.resteasy.reactive.RestResponse
import org.jboss.resteasy.reactive.server.ServerExceptionMapper

class UseCaseExceptionMapper {

    @ServerExceptionMapper
    fun toResponse(exception: UseCaseException): RestResponse<ErrorResponse> {
        val status = when (exception) {
            is GateNotFoundException -> Status.NOT_FOUND
            is GateAlreadyConfirmedException -> Status.CONFLICT
            is InvalidDateRangeException -> Status.BAD_REQUEST
            is InvalidWeekException -> Status.BAD_REQUEST
            is InvalidTimeOffException -> Status.BAD_REQUEST
            is TimeOffNotFoundException -> Status.NOT_FOUND
            is TimeOffOverlapException -> Status.CONFLICT
            is GarminSyncTooSoonException -> Status.TOO_MANY_REQUESTS
        }
        return RestResponse.status(status, ErrorResponse(exception.message))
    }
}
