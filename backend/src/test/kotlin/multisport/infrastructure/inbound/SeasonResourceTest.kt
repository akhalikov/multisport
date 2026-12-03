package multisport.infrastructure.inbound

import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import multisport.engine.plan.ArturSeason
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@QuarkusTest
class SeasonResourceTest {

    @Inject
    lateinit var testSession: TestSession

    @Test
    fun `get returns the weeks from the current week, numbered from the start of block A1`() {
        // given
        val weekOfSeasonPlan = ArturSeason.plan(ArturSeason.blocks().first().from).weeks
            .first { it.weekStart == LocalDate.of(2026, 11, 30) }

        // when
        val response = testSession.given().get("/api/season")

        // then
        assertEquals(200, response.statusCode)
        val json = response.jsonPath()
        assertEquals(10, json.getInt("weeks[0].index"))
        assertEquals("2026-11-30", json.getString("weeks[0].weekStart"))
        assertEquals("A2_WINTER_BUILD", json.getString("weeks[0].block"))
        assertEquals("Winter build", json.getString("weeks[0].blockLabel"))
        assertEquals("A", json.getString("weeks[0].phase"))
        assertEquals("LOAD", json.getString("weeks[0].type"))
        assertEquals(weekOfSeasonPlan.targetHours, json.getDouble("weeks[0].targetHours"))
        assertTrue(json.getList<String>("assumptions").isNotEmpty())
    }
}
