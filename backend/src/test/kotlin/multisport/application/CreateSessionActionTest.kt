package multisport.application

import multisport.infrastructure.outbound.StravaClient
import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.given
import org.mockito.Mockito.mock
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CreateSessionActionTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-02T09:00:00Z"), ZoneOffset.UTC)
    private val stravaClient = mock(StravaClient::class.java)
    private val action = CreateSessionAction(clock, stravaClient, allowedAthleteId = 1001)

    @Test
    fun `create opens a session for 30 days for the allowed athlete`() {
        // given
        given(stravaClient.getAthleteId("code")).willReturn(1001)

        // when
        val session = action.create(CreateSessionAction.Params("code"))

        // then
        assertEquals(Session(Instant.parse("2027-01-01T09:00:00Z")), session)
    }

    @Test
    fun `create fails for another athlete`() {
        // given
        given(stravaClient.getAthleteId("code")).willReturn(1002)

        // when
        val result = runCatching { action.create(CreateSessionAction.Params("code")) }

        // then
        assertFailsWith<AthleteNotAllowedException> { result.getOrThrow() }
    }

    @Test
    fun `create fails when Strava gives no athlete`() {
        // given
        given(stravaClient.getAthleteId("code")).willReturn(null)

        // when
        val result = runCatching { action.create(CreateSessionAction.Params("code")) }

        // then
        assertFailsWith<StravaLoginFailedException> { result.getOrThrow() }
    }
}
