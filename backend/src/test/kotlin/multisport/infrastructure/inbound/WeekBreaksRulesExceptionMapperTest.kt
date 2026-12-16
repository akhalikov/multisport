package multisport.infrastructure.inbound

import multisport.application.WeekBreaksRulesException
import multisport.engine.plan.Finding
import multisport.engine.plan.Severity
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals

class WeekBreaksRulesExceptionMapperTest {

    @Test
    fun `a week that breaks a rule gives 409 with the findings`() {
        // given
        val monday = LocalDate.of(2026, 12, 7)
        val exception = WeekBreaksRulesException(
            listOf(
                Finding(Severity.ERROR, "rest-day", monday, "No full rest day this week. One is non-negotiable."),
                Finding(Severity.WARNING, "key-long-ride", monday, "No long ride (or brick) this week."),
            ),
        )

        // when
        val response = WeekBreaksRulesExceptionMapper().toResponse(exception)

        // then
        assertEquals(409, response.status)
        assertEquals(
            WeekBreaksRulesResponse(
                "The week breaks 1 rule.",
                listOf(
                    WeekFindingResponse("ERROR", "rest-day", monday, "No full rest day this week. One is non-negotiable."),
                    WeekFindingResponse("WARNING", "key-long-ride", monday, "No long ride (or brick) this week."),
                ),
            ),
            response.entity,
        )
    }
}
