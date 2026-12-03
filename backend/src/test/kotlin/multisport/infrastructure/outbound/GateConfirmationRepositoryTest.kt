package multisport.infrastructure.outbound

import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@QuarkusTest
class GateConfirmationRepositoryTest {

    @Inject
    lateinit var testDatabase: TestDatabase

    @Inject
    lateinit var athleteRepository: AthleteRepository

    @Inject
    lateinit var athleteTestRepository: AthleteTestRepository

    @Inject
    lateinit var gateConfirmationRepository: GateConfirmationRepository

    @BeforeEach
    fun resetDatabase() {
        testDatabase.clear()
        athleteTestRepository.create()
    }

    @Test
    fun `create writes nothing for a gate that is already confirmed`() {
        // given
        val athlete = athleteRepository.getAthlete()
        val firstConfirmedOn = LocalDate.of(2026, 12, 1)
        gateConfirmationRepository.create(athlete.athleteId, "S1", firstConfirmedOn)

        // when
        val isCreated = gateConfirmationRepository.create(athlete.athleteId, "S1", LocalDate.of(2026, 12, 2))

        // then
        assertFalse(isCreated)
        assertEquals(mapOf("S1" to firstConfirmedOn), gateConfirmationRepository.getConfirmations(athlete.athleteId))
    }
}
