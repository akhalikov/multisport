package multisport.engine.plan

import multisport.engine.goals.ArturGoalStack
import java.time.LocalDate

// Phase A dates: the phase map in docs/training/training-plan-2027.md. Phase B: the gate windows in docs/goals.md.
object ArturSeason {

    fun blocks(): List<BlockSpan> {
        val raceWeekStart = SeasonPlanner.monday(ArturGoalStack.IRONMAN_703_2028.date)
        val taperStart = raceWeekStart.minusWeeks(1)
        return listOf(
            BlockSpan(Block.A1_BASE, LocalDate.of(2026, 9, 28), LocalDate.of(2026, 11, 29)),
            BlockSpan(Block.A2_WINTER_BUILD, LocalDate.of(2026, 11, 30), LocalDate.of(2027, 2, 28)),
            BlockSpan(Block.A3_OUTDOOR_BUILD, LocalDate.of(2027, 3, 1), LocalDate.of(2027, 5, 30)),
            BlockSpan(Block.A4_SPECIFIC, LocalDate.of(2027, 5, 31), LocalDate.of(2027, 7, 18)),
            BlockSpan(Block.A5_TAPER, LocalDate.of(2027, 7, 19), LocalDate.of(2027, 8, 1)),
            BlockSpan(Block.BRIDGE, LocalDate.of(2027, 8, 2), LocalDate.of(2027, 8, 22)),
            BlockSpan(Block.B1_TRI_BASE, LocalDate.of(2027, 8, 23), LocalDate.of(2027, 12, 26)),
            BlockSpan(Block.B2_TRI_BUILD, LocalDate.of(2027, 12, 27), LocalDate.of(2028, 4, 30)),
            BlockSpan(Block.B3_TRI_SPECIFIC, LocalDate.of(2028, 5, 1), taperStart.minusDays(1)),
            BlockSpan(Block.B4_TAPER, taperStart, raceWeekStart.plusDays(6)),
        )
    }

    fun plan(from: LocalDate): SeasonPlan = SeasonPlanner.plan(ArturGoalStack.stack, blocks(), from)

    // The ramp and the recovery weeks count from block A1, so plan from there.
    fun week(weekStart: LocalDate): PlanWeek? = plan(blocks().first().from).weeks.find { it.weekStart == weekStart }
}
