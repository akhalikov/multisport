package multisport.engine.load

import multisport.engine.Sport
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TssTest {
    private val thresholds = Thresholds(
        ftpWatts = 205,
        lthrBikeBpm = 163,
        lthrRunBpm = 165,
        restingHrBpm = 48,
        runThresholdPaceSPerKm = 300.0,
        swimCssSPer100m = 120.0,
    )

    @Test
    fun `one hour at FTP is 100 TSS`() {
        // given
        val ride = ActivityLoadInput(Sport.CYCLING, 3600.0, normalizedPowerW = 205.0)

        // when
        val tss = TssCalculator.compute(ride, thresholds)

        // then
        assertEquals(100.0, tss.value)
        assertEquals(TssMethod.POWER, tss.method)
    }

    @Test
    fun `run at threshold pace for an hour is 100 TSS`() {
        // given
        val run = ActivityLoadInput(Sport.RUNNING, 3600.0, distanceM = 12_000.0)

        // when
        val tss = TssCalculator.compute(run, thresholds)

        // then
        assertEquals(100.0, tss.value)
        assertEquals(TssMethod.PACE, tss.method)
    }

    @Test
    fun `swim TSS is cubic in intensity`() {
        // given
        val swim = ActivityLoadInput(Sport.SWIMMING, 2880.0, distanceM = 2000.0)

        // when
        val tss = TssCalculator.compute(swim, thresholds)

        // then
        assertEquals(46.3, tss.value)
    }

    @Test
    fun `heart rate uses reserve when resting HR is known`() {
        // given
        val ride = ActivityLoadInput(Sport.CYCLING, 7200.0, avgHr = 125.0)

        // when
        val tss = TssCalculator.compute(ride, thresholds.copy(ftpWatts = null))

        // then
        assertEquals(TssMethod.HEART_RATE, tss.method)
        assertEquals(89.7, tss.value)
    }

    @Test
    fun `strength ignores heart rate and uses the estimate`() {
        // given
        val lift = ActivityLoadInput(Sport.STRENGTH, 2400.0, avgHr = 150.0)

        // when
        val tss = TssCalculator.compute(lift, thresholds)

        // then
        assertEquals(TssMethod.ESTIMATE, tss.method)
        assertEquals(28.2, tss.value)
    }

    @Test
    fun `mobility is zero TSS however long it lasts`() {
        // given
        val yoga = ActivityLoadInput(Sport.MOBILITY, 5400.0, avgHr = 95.0)

        // when
        val tss = TssCalculator.compute(yoga, thresholds)

        // then
        assertEquals(0.0, tss.value)
    }

    @Test
    fun `zero duration is zero TSS`() {
        // given
        val empty = ActivityLoadInput(Sport.RUNNING, 0.0)

        // when
        val tss = TssCalculator.compute(empty, thresholds)

        // then
        assertEquals(0.0, tss.value)
    }
}

class PmcTest {
    @Test
    fun `steady 100 TSS a day drives CTL toward 100 and TSB is yesterday's balance`() {
        // given
        val start = LocalDate.of(2026, 1, 1)
        val dailyTss = (0L until 200L).associate { start.plusDays(it) to 100.0 }

        // when
        val series = Pmc.series(dailyTss, start, start.plusDays(199))

        // then
        assertTrue(series.last().ctl > 98.0, "CTL ${series.last().ctl}")
        assertTrue(series.last().atl > 99.9)
        assertEquals(0.0, series.first().tsb)
        assertEquals(series[9].ctl - series[9].atl, series[10].tsb, 0.11)
    }
}

class ReadinessTest {
    private val today = LocalDate.of(2026, 11, 20)

    private fun steadyLoad(tssPerDay: Double = 60.0) = (1L..56L).associate { today.minusDays(it) to tssPerDay }

    @Test
    fun `normal load and a quiet night is GO`() {
        // given
        val dailyTss = steadyLoad()

        // when
        val readiness = ReadinessCalculator.compute(today, dailyTss, emptyList())

        // then
        assertEquals(ReadinessVerdict.GO, readiness.verdict)
        assertEquals(1.0, readiness.acwr)
    }

    @Test
    fun `a load spike says REST`() {
        // given
        val dailyTss = steadyLoad().toMutableMap()
        (1L..7L).forEach { dailyTss[today.minusDays(it)] = 140.0 }

        // when
        val readiness = ReadinessCalculator.compute(today, dailyTss, emptyList())

        // then
        assertEquals(ReadinessVerdict.REST, readiness.verdict)
    }

    @Test
    fun `sore legs override a green device check`() {
        // given
        val dailyTss = steadyLoad()

        // when
        val readiness = ReadinessCalculator.compute(today, dailyTss, emptyList(), legsSore = true)

        // then
        assertEquals(ReadinessVerdict.EASY, readiness.verdict)
        assertTrue(readiness.reasons.first().contains("Body check"))
    }

    @Test
    fun `three low HRV nights say EASY and give the drop order`() {
        // given
        val nights = (0L..9L).map { daysAgo ->
            val date = today.minusDays(daysAgo)
            if (daysAgo <= 2) {
                RecoveryDay(date, hrvOvernightMs = 30.0, hrvStatus = "LOW", restingHr = 50, sleepSeconds = 7 * 3600)
            } else {
                RecoveryDay(date, hrvOvernightMs = 41.0, hrvStatus = "BALANCED", restingHr = 50, sleepSeconds = 7 * 3600)
            }
        }

        // when
        val readiness = ReadinessCalculator.compute(today, steadyLoad(), nights)

        // then
        assertEquals(ReadinessVerdict.EASY, readiness.verdict)
        assertTrue(readiness.reasons.any { it.contains("3 days running") && it.contains("mid-week run first") })
    }

    @Test
    fun `no data at all is INSUFFICIENT_DATA`() {
        // when
        val readiness = ReadinessCalculator.compute(today, emptyMap(), emptyList())

        // then
        assertEquals(ReadinessVerdict.INSUFFICIENT_DATA, readiness.verdict)
    }
}

class IntensityDistributionTest {
    private val monday = LocalDate.of(2026, 11, 2)

    @Test
    fun `80-20 week is on target`() {
        // given
        val zoneTime = ZoneTime(monday, mapOf(1 to 3600.0, 2 to 25_200.0, 3 to 900.0, 4 to 5400.0, 5 to 900.0))

        // when
        val distribution = IntensityDistribution.evaluate(monday, listOf(zoneTime))

        // then
        assertEquals(DistributionVerdict.ON_TARGET, distribution.verdict)
        assertEquals(0.8, distribution.lowShare)
    }

    @Test
    fun `lots of Z3 is the grey zone`() {
        // given
        val zoneTime = ZoneTime(monday, mapOf(2 to 6000.0, 3 to 3000.0, 4 to 1000.0))

        // when
        val distribution = IntensityDistribution.evaluate(monday, listOf(zoneTime))

        // then
        assertEquals(DistributionVerdict.GREY_ZONE, distribution.verdict)
    }

    @Test
    fun `weeks are grouped from Monday`() {
        // given
        val sunday = ZoneTime(monday.plusDays(6), mapOf(2 to 100.0))
        val nextMonday = ZoneTime(monday.plusDays(7), mapOf(2 to 100.0))

        // when
        val weeks = IntensityDistribution.weekly(listOf(sunday, nextMonday))

        // then
        assertEquals(listOf(monday, monday.plusDays(7)), weeks.map { it.weekStart })
    }
}
