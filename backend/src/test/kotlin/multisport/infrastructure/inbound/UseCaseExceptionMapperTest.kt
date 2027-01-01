package multisport.infrastructure.inbound

import multisport.application.GateAlreadyConfirmedException
import multisport.application.GateNotFoundException
import multisport.application.InvalidDateRangeException
import multisport.application.InvalidTimeOffException
import multisport.application.InvalidWeekException
import multisport.application.TimeOffNotFoundException
import multisport.application.TimeOffOverlapException
import multisport.engine.load.TimeOffPeriod
import multisport.engine.load.TimeOffType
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
    fun `an invalid week gives 400`() {
        // given
        val exception = InvalidWeekException("2026-12-08 is not a Monday.")

        // when
        val response = mapper.toResponse(exception)

        // then
        assertEquals(400, response.status)
        assertEquals(ErrorResponse("2026-12-08 is not a Monday."), response.entity)
    }

    @Test
    fun `time off with wrong dates gives 400, an unknown one 404 and an overlap 409`() {
        // given
        val exceptions = listOf(
            InvalidTimeOffException("A period that starts in the future needs a last day."),
            TimeOffNotFoundException(7),
            TimeOffOverlapException(TimeOffPeriod(TimeOffType.TRAVEL, LocalDate.of(2026, 12, 1), note = "Secret.")),
        )

        // when
        val responses = exceptions.map(mapper::toResponse)

        // then
        assertEquals(listOf(400, 404, 409), responses.map { it.status })
        assertEquals(
            listOf(
                ErrorResponse("A period that starts in the future needs a last day."),
                ErrorResponse("Unknown time off: 7."),
                ErrorResponse("These days overlap with another travel period that starts on 2026-12-01."),
            ),
            responses.map { it.entity },
        )
    }
}
