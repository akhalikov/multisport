package multisport.infrastructure.outbound

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

class GarminClientTest {
    private val fakeGarmin = FakeGarmin()
    private val date = LocalDate.of(2026, 12, 1)

    @AfterEach
    fun closeFakeGarmin() = fakeGarmin.close()

    @Test
    fun `createAccessToken swaps the key for the token`() {
        // when
        val accessToken = fakeGarmin.client().createAccessToken()

        // then
        assertEquals("test-token", accessToken)
        assertEquals(listOf("ApiKey test-key"), fakeGarmin.authorizations)
        assertEquals(listOf("POST /personalapitoken-service/personal-api/personal-api-key/token"), fakeGarmin.requests)
    }

    @Test
    fun `getActivities sends the token and removes coordinates at every level`() {
        // given
        fakeGarmin.addActivity(date, FakeGarmin.activity(101, date))

        // when
        val activities = fakeGarmin.client().getActivities("test-token", date, offset = 0)

        // then
        assertEquals(listOf("Bearer test-token"), fakeGarmin.authorizations)
        assertFalse(activities.single().toString().contains("itude"))
        assertEquals(1, activities.single().path("nested").path(0).path("kept").asInt())
    }

    @Test
    fun `getDateToHrv returns nothing when Garmin has no data`() {
        // when
        val dateToHrv = fakeGarmin.client().getDateToHrv("test-token", date, date)

        // then
        assertEquals(emptyMap(), dateToHrv)
    }

    @Test
    fun `getDailyStats returns null when Garmin has no data`() {
        // when
        val stats = fakeGarmin.client().getDailyStats("test-token", date)

        // then
        assertNull(stats)
    }

    @Test
    fun `createAccessToken fails with KEY_REFUSED on a 401`() {
        assertEquals(GarminSyncFailure.KEY_REFUSED, failureOf(FakeAnswer(401)))
    }

    @Test
    fun `createAccessToken fails with TOO_MANY_REQUESTS on a 429`() {
        assertEquals(GarminSyncFailure.TOO_MANY_REQUESTS, failureOf(FakeAnswer(429)))
    }

    @Test
    fun `createAccessToken fails with GARMIN_UNAVAILABLE on a 403, which can mean a blocked server`() {
        assertEquals(GarminSyncFailure.GARMIN_UNAVAILABLE, failureOf(FakeAnswer(403)))
    }

    @Test
    fun `getActivities fails with GARMIN_UNAVAILABLE when the answer is not JSON`() {
        // given
        fakeGarmin.failOn("/activities", FakeAnswer(200, "<html>"))

        // when
        val result = runCatching { fakeGarmin.client().getActivities("test-token", null, offset = 0) }

        // then
        assertEquals(GarminSyncFailure.GARMIN_UNAVAILABLE, assertFailsWith<GarminException> { result.getOrThrow() }.failure)
    }

    @Test
    fun `createAccessToken fails with GARMIN_UNAVAILABLE when Garmin is down`() {
        // given
        val client = fakeGarmin.client()
        fakeGarmin.close()

        // when
        val result = runCatching { client.createAccessToken() }

        // then
        assertEquals(GarminSyncFailure.GARMIN_UNAVAILABLE, assertFailsWith<GarminException> { result.getOrThrow() }.failure)
    }

    private fun failureOf(answer: FakeAnswer): GarminSyncFailure {
        fakeGarmin.failOn("/token", answer)
        return assertFailsWith<GarminException> { fakeGarmin.client().createAccessToken() }.failure
    }
}
