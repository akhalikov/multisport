package multisport.infrastructure.inbound

import jakarta.ws.rs.core.Response
import multisport.application.AthleteNotAllowedException
import multisport.application.CreateSessionAction
import multisport.application.StravaLoginFailedException
import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.given
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import kotlin.test.assertEquals

class LoginCallbackTest {
    private val createSessionAction = mock(CreateSessionAction::class.java)
    private val loginResource = LoginResource(
        createSessionAction,
        mock(SessionCookie::class.java),
        LoginStateCookie(),
        appUrl = "https://app.test",
        stravaUrl = "https://strava.test",
        stravaClientId = "77",
    )

    @Test
    fun `callback refuses a state that is not the one of the cookie`() {
        // when
        val response = loginResource.callback(cookieState = "mine", state = "other", code = "code", error = null)

        // then
        assertLoginFailed("expired", response)
        verifyNoInteractions(createSessionAction)
    }

    @Test
    fun `callback refuses a request without the state cookie`() {
        // when
        val response = loginResource.callback(cookieState = null, state = "other", code = "code", error = null)

        // then
        assertLoginFailed("expired", response)
        verifyNoInteractions(createSessionAction)
    }

    @Test
    fun `callback refuses a request without any state`() {
        // when
        val response = loginResource.callback(cookieState = null, state = null, code = "code", error = null)

        // then
        assertLoginFailed("expired", response)
        verifyNoInteractions(createSessionAction)
    }

    @Test
    fun `callback says denied when the athlete did not approve`() {
        // when
        val response = loginResource.callback("mine", "mine", code = null, error = "access_denied")

        // then
        assertLoginFailed("denied", response)
        verifyNoInteractions(createSessionAction)
    }

    @Test
    fun `callback says failed for another Strava error`() {
        // when
        val response = loginResource.callback("mine", "mine", code = "code", error = "server_error")

        // then
        assertLoginFailed("failed", response)
        verifyNoInteractions(createSessionAction)
    }

    @Test
    fun `callback says failed without a code`() {
        // when
        val response = loginResource.callback("mine", "mine", code = null, error = null)

        // then
        assertLoginFailed("failed", response)
        verifyNoInteractions(createSessionAction)
    }

    @Test
    fun `callback says not allowed for another athlete`() {
        // given
        given(createSessionAction.create(CreateSessionAction.Params("code"))).willThrow(AthleteNotAllowedException())

        // when
        val response = loginResource.callback("mine", "mine", code = "code", error = null)

        // then
        assertLoginFailed("not-allowed", response)
    }

    @Test
    fun `callback says failed when Strava gives no athlete`() {
        // given
        given(createSessionAction.create(CreateSessionAction.Params("code"))).willThrow(StravaLoginFailedException())

        // when
        val response = loginResource.callback("mine", "mine", code = "code", error = null)

        // then
        assertLoginFailed("failed", response)
    }

    private fun assertLoginFailed(reason: String, response: Response) {
        assertEquals(303, response.status)
        assertEquals("https://app.test/?login=$reason", response.location.toString())
        assertEquals(setOf("multisport_strava_state"), response.cookies.keys)
        assertEquals(0, response.cookies.getValue("multisport_strava_state").maxAge)
    }
}
