package multisport.infrastructure.inbound

import io.quarkus.test.junit.QuarkusMock
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import multisport.application.RunningGarminSync
import multisport.infrastructure.outbound.AthleteTestRepository
import multisport.infrastructure.outbound.FakeGarmin
import multisport.infrastructure.outbound.GarminClient
import multisport.infrastructure.outbound.GarminSync
import multisport.infrastructure.outbound.GarminSyncFailure
import multisport.infrastructure.outbound.GarminSyncRepository
import multisport.infrastructure.outbound.TestDatabase
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@QuarkusTest
class GarminSyncResourceTest {

    @Inject
    lateinit var testDatabase: TestDatabase

    @Inject
    lateinit var garminSyncRepository: GarminSyncRepository

    @Inject
    lateinit var athleteTestRepository: AthleteTestRepository

    @Inject
    lateinit var runningGarminSync: RunningGarminSync

    @Inject
    lateinit var testSession: TestSession

    @BeforeEach
    fun resetDatabase() = testDatabase.clear()

    @Test
    fun `get returns the last sync, its failure and the last success`() {
        // given
        val successAt = Instant.parse("2026-12-01T20:31:00Z")
        val failureAt = Instant.parse("2026-12-02T06:30:05Z")
        garminSyncRepository.create(GarminSync(successAt.minusSeconds(60), successAt, null))
        garminSyncRepository.create(GarminSync(failureAt.minusSeconds(5), failureAt, GarminSyncFailure.KEY_REFUSED))

        // when
        val response = testSession.given().get("/api/garmin-sync")

        // then
        assertEquals(200, response.statusCode)
        val json = response.jsonPath()
        assertEquals(true, json.getBoolean("enabled"))
        assertEquals(false, json.getBoolean("running"))
        assertEquals("2026-12-02T06:30:05Z", json.getString("lastSyncAt"))
        assertEquals("KEY_REFUSED", json.getString("lastFailure"))
        assertEquals("2026-12-01T20:31:00Z", json.getString("lastSuccessAt"))
    }

    @Test
    fun `create starts a sync that ends in the background`() {
        // given
        athleteTestRepository.create()
        FakeGarmin().use { fakeGarmin ->
            QuarkusMock.installMockForType(fakeGarmin.client(), GarminClient::class.java)

            // when
            val response = testSession.given().post("/api/garmin-sync")

            // then
            assertEquals(204, response.statusCode)
            waitForEnd()
            assertNull(assertNotNull(garminSyncRepository.getLastSync()).failure)
        }
    }

    private fun waitForEnd() {
        val deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos()
        while (runningGarminSync.isRunning) {
            check(System.nanoTime() < deadline) { "The sync did not end." }
            Thread.sleep(10)
        }
    }
}
