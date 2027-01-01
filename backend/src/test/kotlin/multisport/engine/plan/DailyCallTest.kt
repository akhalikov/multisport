package multisport.engine.plan

import multisport.engine.Sport
import multisport.engine.load.ReadinessVerdict
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DailyCallTest {
    private val today = LocalDate.of(2026, 12, 16)
    private val easyHr = StepTarget(TargetType.HR_ZONE, 2)
    private val qualityRide = PlannedSession(today, SessionKind.QUALITY_RIDE, 90 * 60, title = "Sweet spot")

    @Test
    fun `go keeps every session`() {
        // when
        val calls = DailyCall.of(ReadinessVerdict.GO, listOf(qualityRide))

        // then
        assertEquals(listOf(SessionCall(qualityRide, Call.GO, null)), calls)
    }

    @Test
    fun `easy turns a hard ride into an easy ride of at most an hour`() {
        // when
        val calls = DailyCall.of(ReadinessVerdict.EASY, listOf(qualityRide))

        // then
        val easyRide = PlannedSession(today, SessionKind.EASY_RIDE, 3600, title = "Easy ride", steps = listOf(WorkoutStep(StepType.INTERVAL, durationS = 3600, target = easyHr)))
        assertEquals(listOf(SessionCall(qualityRide, Call.GO_EASY, easyRide)), calls)
    }

    @Test
    fun `easy turns a quality run into an easy run of the same distance`() {
        // given
        val qualityRun = PlannedSession(today, SessionKind.QUALITY_RUN, 40 * 60, runDistanceM = 7000)

        // when
        val call = DailyCall.of(ReadinessVerdict.EASY, listOf(qualityRun)).single()

        // then
        assertEquals(Call.GO_EASY, call.call)
        assertEquals(SessionKind.EASY_RUN, call.swap?.kind)
        assertEquals(7000, call.swap?.runDistanceM)
        assertEquals(40 * 60, call.swap?.durationS)
    }

    @Test
    fun `easy turns a brick into its ride part`() {
        // given
        val brick = PlannedSession(
            today, SessionKind.BRICK, 120 * 60, runDistanceM = 5000,
            steps = listOf(
                WorkoutStep(StepType.INTERVAL, durationS = 95 * 60, target = easyHr),
                WorkoutStep(StepType.INTERVAL, durationS = 25 * 60, target = easyHr, sport = Sport.RUNNING),
            ),
        )

        // when
        val call = DailyCall.of(ReadinessVerdict.EASY, listOf(brick)).single()

        // then
        assertEquals(Call.GO_EASY, call.call)
        assertEquals(SessionKind.EASY_RIDE, call.swap?.kind)
        assertEquals(95 * 60, call.swap?.durationS)
    }

    @Test
    fun `easy moves a benchmark and keeps easy sessions`() {
        // given
        val benchmark = PlannedSession(today, SessionKind.BENCHMARK, 3600, sport = Sport.CYCLING)
        val swim = PlannedSession(today, SessionKind.SWIM_TECHNIQUE, 45 * 60)

        // when
        val calls = DailyCall.of(ReadinessVerdict.EASY, listOf(benchmark, swim))

        // then
        assertEquals(listOf(Call.MOVE, Call.GO), calls.map { it.call })
        assertEquals(listOf(null, null), calls.map { it.swap })
    }

    @Test
    fun `rest is a no-go for anything but rest and a walk`() {
        // given
        val walk = PlannedSession(today, SessionKind.WALK, 45 * 60)
        val swim = PlannedSession(today, SessionKind.SWIM_TECHNIQUE, 45 * 60)

        // when
        val calls = DailyCall.of(ReadinessVerdict.REST, listOf(walk, swim))

        // then
        assertEquals(listOf(Call.GO, Call.NO_GO), calls.map { it.call })
        assertNull(calls[0].swap)
        assertEquals(PlannedSession(today, SessionKind.REST, 0, title = "Rest, or an easy walk"), calls[1].swap)
    }

    @Test
    fun `time off turns every session off, without a swap`() {
        // given
        val walk = PlannedSession(today, SessionKind.WALK, 45 * 60)

        // when
        val calls = DailyCall.of(ReadinessVerdict.TIME_OFF, listOf(qualityRide, walk))

        // then
        assertEquals(listOf(SessionCall(qualityRide, Call.OFF, null), SessionCall(walk, Call.OFF, null)), calls)
    }

    @Test
    fun `no data gives no call`() {
        // when
        val calls = DailyCall.of(ReadinessVerdict.INSUFFICIENT_DATA, listOf(qualityRide))

        // then
        assertEquals(listOf(SessionCall(qualityRide, Call.NO_CALL, null)), calls)
    }
}
