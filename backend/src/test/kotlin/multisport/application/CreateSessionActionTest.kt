package multisport.application

import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CreateSessionActionTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-02T09:00:00Z"), ZoneOffset.UTC)
    private val action = CreateSessionAction(clock, "correct-password")

    @Test
    fun `create opens a session for 30 days when the password is right`() {
        // when
        val session = action.create(CreateSessionAction.Params("correct-password"))

        // then
        assertEquals(Session(Instant.parse("2027-01-01T09:00:00Z")), session)
    }

    @Test
    fun `create fails for a wrong password`() {
        // when
        val exception = assertFailsWith<InvalidPasswordException> {
            action.create(CreateSessionAction.Params("wrong-password"))
        }

        // then
        assertEquals("Wrong password.", exception.message)
    }

    @Test
    fun `create fails for a password that only starts like the right one`() {
        // when
        val exception = assertFailsWith<InvalidPasswordException> {
            action.create(CreateSessionAction.Params("correct-password-and-more"))
        }

        // then
        assertEquals("Wrong password.", exception.message)
    }
}
