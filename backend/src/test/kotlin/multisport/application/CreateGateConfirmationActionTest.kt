package multisport.application

import multisport.engine.load.Thresholds
import multisport.infrastructure.outbound.Athlete
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.GateConfirmationRepository
import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.given
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.verifyNoMoreInteractions
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CreateGateConfirmationActionTest {
    private val athlete = Athlete(athleteId = 1, name = "Test Athlete", thresholds = Thresholds())
    private val athleteRepository = mock(AthleteRepository::class.java)
    private val gateConfirmationRepository = mock(GateConfirmationRepository::class.java)
    private val clock = Clock.fixed(Instant.parse("2026-12-02T09:00:00Z"), ZoneId.of("Europe/Warsaw"))
    private val action = CreateGateConfirmationAction(athleteRepository, gateConfirmationRepository, clock)

    @Test
    fun `create fails for an unknown gate`() {
        // when
        val exception = assertFailsWith<GateNotFoundException> {
            action.create(CreateGateConfirmationAction.Params("X9"))
        }

        // then
        assertEquals("Unknown gate: X9.", exception.message)
        verifyNoInteractions(athleteRepository, gateConfirmationRepository)
    }

    @Test
    fun `create fails for a gate that is already confirmed`() {
        // given
        given(athleteRepository.getAthlete()).willReturn(athlete)
        given(gateConfirmationRepository.create(athlete.athleteId, "S1", LocalDate.of(2026, 12, 2))).willReturn(false)

        // when
        val exception = assertFailsWith<GateAlreadyConfirmedException> {
            action.create(CreateGateConfirmationAction.Params("S1"))
        }

        // then
        assertEquals("Gate S1 is already confirmed.", exception.message)
        verify(gateConfirmationRepository).create(athlete.athleteId, "S1", LocalDate.of(2026, 12, 2))
        verifyNoMoreInteractions(gateConfirmationRepository)
    }
}
