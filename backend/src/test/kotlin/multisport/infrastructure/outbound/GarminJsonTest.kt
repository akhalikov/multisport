package multisport.infrastructure.outbound

import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Test
import java.time.OffsetDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GarminJsonTest {
    private val expectedTime = OffsetDateTime.parse("2026-11-30T22:30:00Z")

    @Test
    fun `utcTime reads each of Garmin's time formats`() {
        // given
        val node = ObjectMapper().readTree(
            """
            {
              "text": "2026-11-30 22:30:00", "iso": "2026-11-30T22:30:00.0", "isoWithZone": "2026-11-30T22:30:00Z",
              "milliseconds": 1796077800000, "millisecondsText": "1796077800000", "empty": null
            }
            """.trimIndent(),
        )

        // when
        val times = listOf("text", "iso", "isoWithZone", "milliseconds", "millisecondsText").map(node::utcTime)

        // then
        assertEquals(List(5) { expectedTime }, times)
        assertNull(node.utcTime("empty"))
        assertNull(node.utcTime("missing"))
    }
}
