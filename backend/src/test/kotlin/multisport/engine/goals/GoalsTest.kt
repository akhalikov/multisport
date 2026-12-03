package multisport.engine.goals

import multisport.engine.Sport
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GateDetectorTest {
    private val gates = ArturGoalStack.GATES
    private val early2027 = LocalDate.of(2027, 3, 1)

    private fun statusesByKey(
        activities: List<ActivityRecord>,
        confirmedOn: Map<String, LocalDate> = emptyMap(),
        today: LocalDate = early2027,
    ) = GateDetector.evaluate(gates, activities, confirmedOn, today).associateBy { it.gate.key }

    private fun poolSwim(meters: Double, movingS: Double, elapsedS: Double) =
        ActivityRecord("swim-$meters", Sport.SWIMMING, LocalDateTime.of(2027, 2, 15, 20, 15), elapsedS, movingS, elapsedS, meters)

    private val ride30Km = ActivityRecord("ride", Sport.CYCLING, LocalDateTime.of(2027, 9, 11, 9, 0), 4000.0, 3900.0, 4000.0, 30_500.0)

    private fun runAfterRide(minutesAfter: Long) =
        ActivityRecord("run", Sport.RUNNING, ride30Km.end.plusMinutes(minutesAfter), 1800.0, 1800.0, 1800.0, 5_050.0)

    private fun tenKmRun(avgHr: Double) =
        ActivityRecord("run-10k", Sport.RUNNING, LocalDateTime.of(2027, 10, 3, 8, 0), 3900.0, 3880.0, 3900.0, 10_020.0, avgHr = avgHr)

    @Test
    fun `a continuous 1,000 m pool swim is a candidate for S1 and S2, not S3 or S4`() {
        // given
        val swim = poolSwim(1000.0, movingS = 1500.0, elapsedS = 1560.0)

        // when
        val statuses = statusesByKey(listOf(swim))

        // then
        assertEquals(GateState.CANDIDATE, statuses.getValue("S1").state)
        assertEquals(GateState.CANDIDATE, statuses.getValue("S2").state)
        assertEquals(GateState.OPEN, statuses.getValue("S3").state)
        assertEquals(GateState.OPEN, statuses.getValue("S4").state)
        assertTrue(statuses.getValue("S1").evidence!!.contains("Confirm"))
    }

    @Test
    fun `a swim with long stops is not a candidate`() {
        // given
        val swim = poolSwim(500.0, movingS = 600.0, elapsedS = 900.0)

        // when
        val statuses = statusesByKey(listOf(swim))

        // then
        assertEquals(GateState.OPEN, statuses.getValue("S1").state)
    }

    @Test
    fun `a run within 20 minutes of the ride makes a brick candidate`() {
        // given
        val run = runAfterRide(minutesAfter = 6)

        // when
        val statuses = statusesByKey(listOf(ride30Km, run))

        // then
        assertEquals(GateState.CANDIDATE, statuses.getValue("B1").state)
        assertEquals(listOf("ride", "run"), statuses.getValue("B1").activityIds)
    }

    @Test
    fun `a run 45 minutes after the ride is not a brick`() {
        // given
        val run = runAfterRide(minutesAfter = 45)

        // when
        val statuses = statusesByKey(listOf(ride30Km, run))

        // then
        assertEquals(GateState.OPEN, statuses.getValue("B1").state)
    }

    @Test
    fun `R1 rejects a 10 km run above easy heart rate`() {
        // when
        val statuses = statusesByKey(listOf(tenKmRun(avgHr = 151.0)))

        // then
        assertEquals(GateState.OPEN, statuses.getValue("R1").state)
    }

    @Test
    fun `R1 accepts a 10 km run at easy heart rate`() {
        // when
        val statuses = statusesByKey(listOf(tenKmRun(avgHr = 138.0)))

        // then
        assertEquals(GateState.CANDIDATE, statuses.getValue("R1").state)
    }

    @Test
    fun `a confirmed gate is PASSED and never behind schedule`() {
        // given
        val confirmedOn = mapOf("S1" to LocalDate.of(2027, 2, 20))

        // when
        val statuses = statusesByKey(emptyList(), confirmedOn, today = LocalDate.of(2027, 4, 2))

        // then
        assertEquals(GateState.PASSED, statuses.getValue("S1").state)
        assertEquals(false, statuses.getValue("S1").behindSchedule)
    }

    @Test
    fun `an open gate past its target window is behind schedule`() {
        // when
        val statuses = statusesByKey(emptyList(), today = LocalDate.of(2027, 4, 2))

        // then
        assertEquals(true, statuses.getValue("S1").behindSchedule)
        assertEquals(false, statuses.getValue("S2").behindSchedule)
    }
}

class GoNoGoRuleTest {
    private val rule = ArturGoalStack.GO_NO_GO
    private val raceDistanceSwim =
        ActivityRecord("swim", Sport.SWIMMING, LocalDateTime.of(2027, 12, 5, 20, 0), 3100.0, 3000.0, 3100.0, 2000.0)
    private val candidatesOnly = GateDetector.evaluate(ArturGoalStack.GATES, listOf(raceDistanceSwim), emptyMap(), LocalDate.of(2027, 12, 6))

    @Test
    fun `before the decision date a candidate does not count and it is PENDING`() {
        // given
        assertEquals(GateState.CANDIDATE, candidatesOnly.first { it.gate.key == "S3" }.state)

        // when
        val result = rule.evaluate(candidatesOnly, LocalDate.of(2028, 3, 1))

        // then
        assertEquals(GoNoGoDecision.PENDING, result.decision)
        assertEquals(listOf("S3", "R3", "B2"), result.missing)
    }

    @Test
    fun `after the decision date with gates open it is DEFER`() {
        // when
        val result = rule.evaluate(candidatesOnly, LocalDate.of(2028, 4, 1))

        // then
        assertEquals(GoNoGoDecision.DEFER, result.decision)
    }

    @Test
    fun `all required gates confirmed is GO`() {
        // given
        val confirmedOn = mapOf("S3" to LocalDate.of(2027, 12, 10), "R3" to LocalDate.of(2028, 3, 20), "B2" to LocalDate.of(2027, 12, 18))
        val statuses = GateDetector.evaluate(ArturGoalStack.GATES, emptyList(), confirmedOn, LocalDate.of(2028, 3, 25))

        // when
        val result = rule.evaluate(statuses, LocalDate.of(2028, 3, 25))

        // then
        assertEquals(GoNoGoDecision.GO, result.decision)
    }
}

class PhaseAConstraintsTest {
    private val condition = ArturGoalStack.CONDITION

    private fun run(id: String, day: Int, km: Double, avgHr: Double) =
        ActivityRecord(id, Sport.RUNNING, LocalDateTime.of(2026, 11, day, 7, 0), km * 360, km * 360, km * 360, km * 1000, avgHr = avgHr)

    private fun ride(day: Int) =
        ActivityRecord("ride-$day", Sport.CYCLING, LocalDateTime.of(2026, 11, day, 9, 0), 7200.0, 7000.0, 7200.0, 50_000.0)

    private fun brickRun(day: Int, km: Double, avgHr: Double) =
        run("brick-$day", day, km, avgHr).copy(start = ride(day).end.plusMinutes(6))

    @Test
    fun `two easy 8 km runs are fine`() {
        // given
        val week = listOf(run("wed", 4, 8.0, 135.0), run("sat", 7, 7.9, 138.0))

        // when
        val breaches = condition.audit(week)

        // then
        assertEquals(emptyList(), breaches)
    }

    @Test
    fun `a third run, a long run and a hard run without a ride are all flagged`() {
        // given
        val week = listOf(run("a", 2, 8.0, 135.0), run("b", 4, 10.0, 136.0), run("c", 7, 6.0, 152.0))

        // when
        val breaches = condition.audit(week)

        // then
        assertEquals(3, breaches.size)
        assertTrue(breaches.any { it.message.contains("3 runs") })
        assertTrue(breaches.any { it.activityId == "b" && it.message.contains("10.0 km") })
        assertTrue(breaches.any { it.activityId == "c" && it.message.contains("off the bike") })
    }

    @Test
    fun `a quality run off the bike is allowed`() {
        // given
        val week = listOf(run("wed", 4, 7.0, 136.0), ride(7), brickRun(7, 7.5, 156.0))

        // when
        val breaches = condition.audit(week)

        // then
        assertEquals(emptyList(), breaches)
    }

    @Test
    fun `two hard runs in a week are flagged, even both off the bike`() {
        // given
        val week = listOf(ride(4), brickRun(4, 6.0, 150.0), ride(7), brickRun(7, 7.5, 158.0))

        // when
        val breaches = condition.audit(week)

        // then
        assertEquals(1, breaches.size, "$breaches")
        assertTrue(breaches.single().message.contains("2 runs above HR 140"))
    }

    @Test
    fun `nothing is checked after the Tatra Loop`() {
        // given
        val longHardRun = ActivityRecord("x", Sport.RUNNING, LocalDateTime.of(2027, 8, 3, 7, 0), 5000.0, 5000.0, 5000.0, 15_000.0, avgHr = 150.0)

        // when
        val breaches = condition.audit(listOf(longHardRun))

        // then
        assertEquals(emptyList(), breaches)
    }
}
