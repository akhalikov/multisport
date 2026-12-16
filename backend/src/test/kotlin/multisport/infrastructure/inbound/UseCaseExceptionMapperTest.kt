package multisport.infrastructure.inbound

import multisport.application.GateAlreadyConfirmedException
import multisport.application.GateNotFoundException
import multisport.application.InvalidDateRangeException
import multisport.application.InvalidPasswordException
import multisport.application.InvalidWeekException
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals

class UseCaseExceptionMapperTest {
    private val mapper = UseCaseExceptionMapper()

    @Test
    fun `an unknown gate gives 404`() {
        // given
        val exception = GateNotFoundException("X9")

        // when
        val response = mapper.toResponse(exception)

        // then
        assertEquals(404, response.status)
        assertEquals(ErrorResponse("Unknown gate: X9."), response.entity)
    }

    @Test
    fun `a gate that is already confirmed gives 409`() {
        // given
        val exception = GateAlreadyConfirmedException("S1")

        // when
        val response = mapper.toResponse(exception)

        // then
        assertEquals(409, response.status)
        assertEquals(ErrorResponse("Gate S1 is already confirmed."), response.entity)
    }

    @Test
    fun `a range that ends before it starts gives 400`() {
        // given
        val exception = InvalidDateRangeException(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1))

        // when
        val response = mapper.toResponse(exception)

        // then
        assertEquals(400, response.status)
        assertEquals(ErrorResponse("from (2026-12-02) is after to (2026-12-01)."), response.entity)
    }

    @Test
    fun `a wrong password gives 401`() {
        // given
        val exception = InvalidPasswordException()

        // when
        val response = mapper.toResponse(exception)

        // then
        assertEquals(401, response.status)
        assertEquals(ErrorResponse("Wrong password."), response.entity)
    }

    @Test
    fun `an invalid week gives 400`() {
        // given
        val exception = InvalidWeekException("2026-12-08 is not a Monday.")

        // when
        val response = mapper.toResponse(exception)

        // then
        assertEquals(400, response.status)
        assertEquals(ErrorResponse("2026-12-08 is not a Monday."), response.entity)
    }
}
