package multisport.infrastructure.inbound

import jakarta.ws.rs.core.Response.Status
import multisport.application.GateAlreadyConfirmedException
import multisport.application.GateNotFoundException
import multisport.application.InvalidDateRangeException
import multisport.application.InvalidPasswordException
import multisport.application.InvalidWeekException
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
            is InvalidPasswordException -> Status.UNAUTHORIZED
            is InvalidWeekException -> Status.BAD_REQUEST
        }
        return RestResponse.status(status, ErrorResponse(exception.message))
    }
}
