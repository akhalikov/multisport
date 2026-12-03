package multisport.engine.load

import multisport.engine.Sport
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DailyLoadTest {
    private val thresholds = Thresholds(ftpWatts = 200)
    private val day = LocalDate.of(2026, 12, 1)

    private fun ride(date: LocalDate, durationS: Double) =
        DatedActivityLoad(date, ActivityLoadInput(Sport.CYCLING, durationS, normalizedPowerW = 200.0))

    @Test
    fun `two rides on one day add up`() {
        // given
        val activities = listOf(ride(day, 3600.0), ride(day, 1800.0))

        // when
        val tssByDate = DailyLoad.tssByDate(activities, thresholds)

        // then
        assertEquals(mapOf(day to 150.0), tssByDate)
    }

    @Test
    fun `each day keeps its own total`() {
        // given
        val nextDay = day.plusDays(1)
        val activities = listOf(ride(day, 3600.0), ride(nextDay, 1800.0))

        // when
        val tssByDate = DailyLoad.tssByDate(activities, thresholds)

        // then
        assertEquals(mapOf(day to 100.0, nextDay to 50.0), tssByDate)
    }

    @Test
    fun `a day with only mobility is not a training day`() {
        // given
        val yoga = DatedActivityLoad(day, ActivityLoadInput(Sport.MOBILITY, 3600.0))

        // when
        val tssByDate = DailyLoad.tssByDate(listOf(yoga), thresholds)

        // then
        assertTrue(tssByDate.isEmpty())
    }
}
