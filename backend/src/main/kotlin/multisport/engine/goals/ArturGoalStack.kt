package multisport.engine.goals

import java.time.LocalDate
import java.time.YearMonth

// Structured copy of docs/goals.md, the source of truth (ADR 0001): change both in the same commit.
object ArturGoalStack {

    val TATRA_2027 = Goal(
        key = "tatra-loop-2027",
        name = "Tatra Loop time attempt",
        date = LocalDate.of(2027, 7, 31),
        dateIsExact = true,
        priority = GoalPriority.A,
    )

    // Placeholder date, three weeks after the Tatra Loop: no race chosen yet (Samarkand dropped Dec 1, 2026).
    val SPRINT_2027 = Goal(
        key = "sprint-triathlon-2027",
        name = "Sprint triathlon (gate T1, race not chosen)",
        date = LocalDate.of(2027, 8, 21),
        dateIsExact = false,
        priority = GoalPriority.B,
    )

    // Placeholder date in July 2028: no race chosen yet (Gdynia dropped Dec 1, 2026). The taper moves with it.
    val IRONMAN_703_2028 = Goal(
        key = "ironman-703-2028",
        name = "IRONMAN 70.3 (race not chosen)",
        date = LocalDate.of(2028, 7, 16),
        dateIsExact = false,
        priority = GoalPriority.A,
    )

    val GATES = listOf(
        Gate("S1", "400 m continuous crawl, pool", GateCriterion.ContinuousSwim(400), YearMonth.of(2027, 2), YearMonth.of(2027, 3)),
        Gate("S2", "1,000 m continuous crawl, pool", GateCriterion.ContinuousSwim(1000), YearMonth.of(2027, 7), YearMonth.of(2027, 7)),
        Gate("T1", "Sprint triathlon finish", GateCriterion.RaceFinish("sprint triathlon, ~750 m / 20 km / 5 km"), YearMonth.of(2027, 8), YearMonth.of(2027, 9)),
        Gate("B1", "Brick: 30 km bike + 5 km run", GateCriterion.Brick(30.0, 5.0), YearMonth.of(2027, 9), YearMonth.of(2027, 9)),
        Gate("R1", "10 km continuous run at easy HR", GateCriterion.ContinuousRun(10_000, maxAvgHr = 140), YearMonth.of(2027, 10), YearMonth.of(2027, 10)),
        Gate("S3", "1,900 m continuous crawl, pool — race distance", GateCriterion.ContinuousSwim(1900), YearMonth.of(2027, 12), YearMonth.of(2027, 12)),
        Gate("R2", "15 km continuous run", GateCriterion.ContinuousRun(15_000), YearMonth.of(2027, 12), YearMonth.of(2027, 12)),
        Gate("B2", "Brick: 60 km bike + 10 km run", GateCriterion.Brick(60.0, 10.0), YearMonth.of(2027, 12), YearMonth.of(2027, 12)),
        Gate("R3", "21.1 km standalone half marathon", GateCriterion.ContinuousRun(21_100), YearMonth.of(2028, 3), YearMonth.of(2028, 4)),
        Gate("T2", "Olympic distance finish", GateCriterion.RaceFinish("olympic triathlon, 1.5 / 40 / 10"), YearMonth.of(2028, 5), YearMonth.of(2028, 5)),
        Gate("S4", "1,900 m in open water, wetsuit", GateCriterion.ContinuousSwim(1900, openWater = true), YearMonth.of(2028, 5), YearMonth.of(2028, 5)),
        Gate("B3", "Brick: 90 km bike + 21.1 km run — full rehearsal", GateCriterion.Brick(90.0, 21.1), YearMonth.of(2028, 6), YearMonth.of(2028, 6)),
    )

    val GO_NO_GO = GoNoGoRule(
        goalKey = IRONMAN_703_2028.key,
        decideBy = LocalDate.of(2028, 3, 31),
        requiredGates = listOf("S3", "R3", "B2"),
        deferTo = "2029",
    )

    // Run cap 8 km since Oct 24, 2026; one easy run + one quality run off the bike since Nov 4, 2026.
    val CONDITION = PhaseAConstraints(
        until = TATRA_2027.date,
        maxSwimsPerWeek = 2,
        maxRunsPerWeek = 2,
        maxRunKm = 8.0,
        maxQualityRunsPerWeek = 1,
        qualityRunOnlyOffBike = true,
        maxEasyRunAvgHr = 140,
    )

    val stack = GoalStack(
        goals = listOf(TATRA_2027, SPRINT_2027, IRONMAN_703_2028),
        gates = GATES,
        goNoGo = listOf(GO_NO_GO),
        condition = CONDITION,
    )
}
