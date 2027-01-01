package multisport.infrastructure.outbound

import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StravaClientTest {

    @Test
    fun `getAthleteId sends the code and returns the athlete of the answer`() {
        // given
        val fakeStrava = FakeStrava(200, """{"access_token": "invented", "athlete": {"id": 9007199254740993}}""")
        fakeStrava.start()

        // when
        val athleteId = stravaClient(fakeStrava.url).getAthleteId("a&b")

        // then
        fakeStrava.stop()
        assertEquals(9007199254740993, athleteId)
        assertEquals(
            "client_id=77&client_secret=test-secret&code=a%26b&grant_type=authorization_code",
            fakeStrava.tokenRequestBody,
        )
    }

    @Test
    fun `getAthleteId returns null when Strava refuses the code`() {
        // when
        val athleteId = athleteIdFrom(400, """{"message": "Bad Request", "athlete": {"id": 1001}}""")

        // then
        assertNull(athleteId)
    }

    @Test
    fun `getAthleteId returns null when the answer has no athlete`() {
        // when
        val athleteId = athleteIdFrom(200, """{"access_token": "invented"}""")

        // then
        assertNull(athleteId)
    }

    @Test
    fun `getAthleteId returns null when the athlete id is not a number`() {
        // when
        val athleteId = athleteIdFrom(200, """{"athlete": {"id": null}}""")

        // then
        assertNull(athleteId)
    }

    @Test
    fun `getAthleteId returns null when the answer is not JSON`() {
        // when
        val athleteId = athleteIdFrom(200, "<html>")

        // then
        assertNull(athleteId)
    }

    @Test
    fun `getAthleteId returns null when Strava is down`() {
        // given
        val fakeStrava = FakeStrava(200, "")
        fakeStrava.start()
        fakeStrava.stop()

        // when
        val athleteId = stravaClient(fakeStrava.url).getAthleteId("code")

        // then
        assertNull(athleteId)
    }

    private fun athleteIdFrom(status: Int, body: String): Long? {
        val fakeStrava = FakeStrava(status, body)
        fakeStrava.start()
        return stravaClient(fakeStrava.url).getAthleteId("code").also { fakeStrava.stop() }
    }

    private fun stravaClient(stravaUrl: String) = StravaClient(ObjectMapper(), stravaUrl, "77", "test-secret")
}
