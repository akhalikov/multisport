package multisport.engine.plan

import multisport.engine.Sport
import multisport.engine.goals.ArturGoalStack
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SeasonPlannerTest {
    private val plan = ArturSeason.plan(LocalDate.of(2026, 10, 29))

    private fun weekOf(date: LocalDate) = plan.weeks.first { it.weekStart == SeasonPlanner.monday(date) }

    @Test
    fun `plan runs from this week to the 70_3 race week`() {
        // when
        val firstWeek = plan.weeks.first()
        val lastWeek = plan.weeks.last()

        // then
        assertEquals(LocalDate.of(2026, 10, 26), firstWeek.weekStart)
        assertEquals(SeasonPlanner.monday(ArturGoalStack.IRONMAN_703_2028.date), lastWeek.weekStart)
        assertEquals(WeekType.RACE, lastWeek.type)
    }

    @Test
    fun `Tatra gets a taper, a race week and a recovery week after`() {
        // given
        val tatra = ArturGoalStack.TATRA_2027.date

        // then
        assertEquals(WeekType.TAPER, weekOf(tatra.minusWeeks(1)).type)
        assertEquals(WeekType.RACE, weekOf(tatra).type)
        assertEquals(WeekType.RECOVERY, weekOf(tatra.plusWeeks(1)).type)
        assertTrue(weekOf(tatra).events.any { it.contains("Tatra") })
    }

    @Test
    fun `the sprint is a B-race - race week, no full taper`() {
        // given
        val sprint = ArturGoalStack.SPRINT_2027.date

        // then
        assertEquals(WeekType.RACE, weekOf(sprint).type)
        assertEquals(WeekType.LOAD, weekOf(sprint.minusWeeks(1)).type)
    }

    @Test
    fun `the generated plan passes its own validator`() {
        // when
        val findings = SeasonValidator.validate(plan, ArturGoalStack.stack)

        // then
        assertEquals(emptyList(), findings.filter { it.severity == Severity.ERROR })
    }

    @Test
    fun `before the condition ends, swim and run stay at two sessions each`() {
        // given
        val weeksUnderCondition = plan.weeks.filter { !it.weekStart.isAfter(ArturGoalStack.CONDITION.until) }

        // then
        weeksUnderCondition.forEach {
            assertTrue(it.sportHours.run <= 1.5 && it.sportHours.swim <= 1.5, "week ${it.weekStart}: ${it.sportHours}")
        }
    }

    @Test
    fun `after the condition ends, running grows past two sessions`() {
        // when
        val triathlonBaseWeek = weekOf(LocalDate.of(2027, 10, 4))

        // then
        assertTrue(triathlonBaseWeek.sportHours.run > 2.0)
    }

    @Test
    fun `the go-no-go week is marked`() {
        // when
        val decisionWeek = weekOf(LocalDate.of(2028, 3, 31))

        // then
        assertTrue(decisionWeek.events.any { it.contains("Go / no-go") })
    }

    @Test
    fun `a gate window opening is marked`() {
        // when
        val december = weekOf(LocalDate.of(2027, 12, 1))

        // then
        assertTrue(december.events.any { it.contains("Gate S3") })
    }

    @Test
    fun `both placeholder race dates are stated as assumptions`() {
        // then
        assertEquals(2, plan.assumptions.count { it.contains("placeholder") }, "${plan.assumptions}")
    }
}

class SeasonValidatorTest {
    @Test
    fun `a 20 percent jump and a fourth load week are errors`() {
        // given
        val weeks = ArturSeason.plan(LocalDate.of(2026, 10, 29)).weeks.toMutableList()
        val recoveryPosition = weeks.indexOfFirst { it.type == WeekType.RECOVERY }
        val jumpedHours = weeks[recoveryPosition - 1].targetHours * 1.2
        val recoveryWeek = weeks[recoveryPosition]
        weeks[recoveryPosition] = recoveryWeek.copy(
            type = WeekType.LOAD,
            targetHours = jumpedHours,
            sportHours = recoveryWeek.sportHours.copy(bike = recoveryWeek.sportHours.bike + jumpedHours - recoveryWeek.targetHours),
        )

        // when
        val rules = SeasonValidator.validate(SeasonPlan(weeks, emptyList()), ArturGoalStack.stack).map { it.rule }

        // then
        assertTrue("ramp" in rules, "$rules")
        assertTrue("recovery-cadence" in rules, "$rules")
    }
}

class WeekValidatorTest {
    private val condition = ArturGoalStack.CONDITION
    private val monday = LocalDate.of(2026, 11, 30)

    private fun day(offset: Long) = monday.plusDays(offset)

    private val winterTemplate = listOf(
        PlannedSession(day(-1), SessionKind.STRENGTH_LEGS, 40 * 60, title = "Strength A (previous Sunday)"),
        PlannedSession(day(0), SessionKind.EASY_RIDE, 55 * 60, title = "optional easy ride"),
        PlannedSession(day(0), SessionKind.SWIM_TECHNIQUE, 45 * 60, title = "swim course"),
        PlannedSession(day(1), SessionKind.QUALITY_RIDE, 75 * 60, title = "Builder Day 4"),
        PlannedSession(day(2), SessionKind.EASY_RUN, 45 * 60, runDistanceM = 8000, title = "easy run"),
        PlannedSession(day(2), SessionKind.SWIM_TECHNIQUE, 45 * 60, title = "swim course"),
        PlannedSession(day(3), SessionKind.STRENGTH_LEGS, 40 * 60, title = "Strength B"),
        PlannedSession(day(4), SessionKind.REST, 0),
        PlannedSession(day(5), SessionKind.BRICK, 150 * 60, runDistanceM = 8000, title = "Builder Day 2 + tempo brick run", qualityRun = true),
        PlannedSession(day(6), SessionKind.STRENGTH_LEGS, 40 * 60, title = "Strength A"),
    )

    @Test
    fun `the documented winter template passes with no findings`() {
        // when
        val findings = WeekValidator.validate(monday, winterTemplate, WeekType.LOAD, condition)

        // then
        assertEquals(emptyList(), findings)
    }

    @Test
    fun `the Oct 7-8 mistake is caught - heavy deadlifts then a tempo ride`() {
        // given
        val sessions = listOf(
            PlannedSession(LocalDate.of(2026, 10, 7), SessionKind.STRENGTH_LEGS, 40 * 60, title = "Strength B"),
            PlannedSession(LocalDate.of(2026, 10, 8), SessionKind.QUALITY_RIDE, 70 * 60, title = "2×15 tempo"),
            PlannedSession(LocalDate.of(2026, 10, 9), SessionKind.REST, 0),
        )

        // when
        val findings = WeekValidator.validate(LocalDate.of(2026, 10, 5), sessions, WeekType.LOAD, condition)

        // then
        assertTrue(findings.any { it.rule == "strength-then-hard" && it.date == LocalDate.of(2026, 10, 8) }, "$findings")
    }

    @Test
    fun `a run the day after a lift is an error`() {
        // given
        val sessions = listOf(
            PlannedSession(day(3), SessionKind.STRENGTH_LEGS, 40 * 60, title = "Strength B"),
            PlannedSession(day(4), SessionKind.EASY_RUN, 40 * 60, runDistanceM = 6000),
        )

        // when
        val findings = WeekValidator.validate(monday, sessions, WeekType.RECOVERY, condition)

        // then
        assertTrue(findings.any { it.rule == "strength-then-run" }, "$findings")
    }

    @Test
    fun `the condition blocks a standalone quality run, a second quality run, a 10 km run and a third run`() {
        // given
        val sessions = winterTemplate.map {
            if (it.kind == SessionKind.EASY_RUN) it.copy(kind = SessionKind.QUALITY_RUN, runDistanceM = 10000) else it
        } + PlannedSession(day(0), SessionKind.EASY_RUN, 30 * 60, runDistanceM = 5000)

        // when
        val rules = WeekValidator.validate(monday, sessions, WeekType.LOAD, condition).map { it.rule }.toSet()

        // then
        val expectedRules = setOf("condition-quality-off-bike", "condition-quality-count", "condition-run-distance", "condition-run-count")
        assertTrue(expectedRules.all { it in rules }, "$rules")
    }

    @Test
    fun `one quality brick run plus one easy run is the allowed week`() {
        // when
        val findings = WeekValidator.validate(monday, winterTemplate, WeekType.LOAD, condition)

        // then
        assertTrue(findings.none { it.rule.startsWith("condition") }, "$findings")
        assertEquals(1, winterTemplate.count { it.isQualityRun })
    }

    @Test
    fun `after the Tatra Loop the condition no longer applies`() {
        // given
        val september = LocalDate.of(2027, 9, 6)
        val sessions = listOf(
            PlannedSession(september, SessionKind.REST, 0),
            PlannedSession(september.plusDays(1), SessionKind.QUALITY_RUN, 50 * 60, runDistanceM = 10000),
            PlannedSession(september.plusDays(2), SessionKind.SWIM_ENDURANCE, 60 * 60),
        )

        // when
        val findings = WeekValidator.validate(september, sessions, WeekType.RECOVERY, condition)

        // then
        assertTrue(findings.none { it.rule.startsWith("condition") })
    }

    @Test
    fun `a benchmark within 48 h of a leg-loading session is an error`() {
        // given
        val sessions = listOf(
            PlannedSession(day(0), SessionKind.LONG_RIDE, 150 * 60),
            PlannedSession(day(2), SessionKind.BENCHMARK, 60 * 60, title = "FTP test"),
            PlannedSession(day(6), SessionKind.REST, 0),
        )

        // when
        val rules = WeekValidator.validate(monday, sessions, WeekType.RECOVERY).map { it.rule }

        // then
        assertTrue("benchmark-fresh-legs" in rules, "$rules")
    }

    @Test
    fun `a week without a full rest day is an error`() {
        // given
        val sessions = listOf(
            PlannedSession(day(0), SessionKind.EASY_RIDE, 50 * 60),
            PlannedSession(day(1), SessionKind.SWIM_TECHNIQUE, 45 * 60),
            PlannedSession(day(2), SessionKind.EASY_RIDE, 50 * 60),
            PlannedSession(day(3), SessionKind.CLIMBING, 90 * 60),
            PlannedSession(day(4), SessionKind.EASY_RIDE, 50 * 60),
            PlannedSession(day(5), SessionKind.SWIM_TECHNIQUE, 45 * 60),
            PlannedSession(day(6), SessionKind.STRENGTH_UPPER, 40 * 60),
        )

        // when
        val rules = WeekValidator.validate(monday, sessions, WeekType.RECOVERY).map { it.rule }

        // then
        assertTrue("rest-day" in rules, "$rules")
    }
}

class PlannedSessionTest {
    private val date = LocalDate.of(2026, 12, 14)
    private val zone2 = StepTarget(TargetType.HR_ZONE, 2)

    @Test
    fun `a structured quality ride has no shape problems`() {
        // given
        val session = PlannedSession(
            date, SessionKind.QUALITY_RIDE, 75 * 60, title = "Sweet spot 3 × 12 min",
            steps = listOf(
                WorkoutStep(StepType.WARMUP, durationS = 900, target = zone2),
                WorkoutStep(
                    StepType.REPEAT, count = 3,
                    steps = listOf(
                        WorkoutStep(StepType.INTERVAL, durationS = 720, target = StepTarget(TargetType.POWER_ZONE, 4)),
                        WorkoutStep(StepType.RECOVERY, durationS = 300, target = StepTarget(TargetType.POWER_ZONE, 1)),
                    ),
                ),
                WorkoutStep(StepType.COOLDOWN, durationS = 600, target = StepTarget(TargetType.NONE)),
            ),
        )

        // when
        val problems = session.shapeProblems()

        // then
        assertEquals(emptyList(), problems)
    }

    @Test
    fun `the sport must fit the kind`() {
        // when
        val rideAsRun = PlannedSession(date, SessionKind.EASY_RIDE, 3600, sport = Sport.RUNNING).shapeProblems()
        val benchmarkWithoutSport = PlannedSession(date, SessionKind.BENCHMARK, 3600).shapeProblems()
        val restWithSport = PlannedSession(date, SessionKind.REST, 0, sport = Sport.CYCLING).shapeProblems()
        val runBenchmark = PlannedSession(date, SessionKind.BENCHMARK, 1800, sport = Sport.RUNNING).shapeProblems()

        // then
        assertEquals(listOf("2026-12-14: EASY_RIDE is CYCLING, not RUNNING."), rideAsRun)
        assertEquals(listOf("2026-12-14: a benchmark needs a sport."), benchmarkWithoutSport)
        assertEquals(listOf("2026-12-14: a rest day has no sport."), restWithSport)
        assertEquals(emptyList(), runBenchmark)
    }

    @Test
    fun `bad steps are reported with the session`() {
        // given
        val session = PlannedSession(
            date, SessionKind.EASY_RUN, 2400, runDistanceM = 6000,
            steps = listOf(
                WorkoutStep(StepType.INTERVAL, durationS = 600, distanceM = 2000, target = zone2),
                WorkoutStep(StepType.INTERVAL, durationS = 600, target = StepTarget(TargetType.HR_ZONE, 6)),
                WorkoutStep(StepType.INTERVAL, durationS = 600),
                WorkoutStep(StepType.INTERVAL, durationS = 600, target = zone2, sport = Sport.RUNNING),
                WorkoutStep(StepType.REPEAT, count = 2, steps = listOf(WorkoutStep(StepType.REPEAT, count = 2, steps = listOf(WorkoutStep(StepType.REST, durationS = 60, target = StepTarget(TargetType.NONE)))))),
            ),
        )

        // when
        val problems = session.shapeProblems()

        // then
        assertEquals(
            listOf(
                "2026-12-14: easy run: a interval step needs a duration or a distance, not both.",
                "2026-12-14: easy run: a hr_zone target needs a zone from 1 to 5.",
                "2026-12-14: easy run: a interval step needs a target (type NONE for none).",
                "2026-12-14: easy run: a step has a sport outside a brick.",
                "2026-12-14: easy run: a repeat inside a repeat.",
            ),
            problems,
        )
    }

    @Test
    fun `a brick may mark its run part with a sport`() {
        // given
        val session = PlannedSession(
            date, SessionKind.BRICK, 120 * 60, runDistanceM = 5000,
            steps = listOf(
                WorkoutStep(StepType.INTERVAL, durationS = 5400, target = zone2),
                WorkoutStep(StepType.INTERVAL, distanceM = 5000, target = zone2, sport = Sport.RUNNING),
            ),
        )

        // when
        val problems = session.shapeProblems()

        // then
        assertEquals(emptyList(), problems)
    }
}

class PlannedWeekTest {
    private val monday = LocalDate.of(2026, 12, 14)

    @Test
    fun `planned hours add up per sport and a brick counts as bike`() {
        // given
        val sessions = listOf(
            PlannedSession(monday, SessionKind.SWIM_TECHNIQUE, 45 * 60),
            PlannedSession(monday.plusDays(1), SessionKind.QUALITY_RIDE, 90 * 60),
            PlannedSession(monday.plusDays(2), SessionKind.EASY_RUN, 40 * 60, runDistanceM = 7000),
            PlannedSession(monday.plusDays(3), SessionKind.STRENGTH_LEGS, 45 * 60),
            PlannedSession(monday.plusDays(4), SessionKind.REST, 0),
            PlannedSession(monday.plusDays(5), SessionKind.BRICK, 150 * 60, runDistanceM = 5000),
            PlannedSession(monday.plusDays(6), SessionKind.CLIMBING, 120 * 60),
        )

        // when
        val week = PlannedWeek.of(monday, sessions, sessionsDayBefore = emptyList())

        // then
        assertEquals(SportHours(swim = 0.8, bike = 4.0, run = 0.7, strength = 0.8), week.plannedHours)
        assertEquals(monday, week.seasonWeek?.weekStart)
    }

    @Test
    fun `a leg lift on the Sunday before breaks a hard Monday`() {
        // given
        val sundayLift = PlannedSession(monday.minusDays(1), SessionKind.STRENGTH_LEGS, 45 * 60)
        val sessions = listOf(
            PlannedSession(monday, SessionKind.QUALITY_RIDE, 75 * 60),
            PlannedSession(monday.plusDays(4), SessionKind.REST, 0),
        )

        // when
        val week = PlannedWeek.of(monday, sessions, sessionsDayBefore = listOf(sundayLift))

        // then
        assertTrue(week.isBreakingRules)
        assertTrue(week.findings.any { it.rule == "strength-then-hard" && it.date == monday }, "${week.findings}")
        assertEquals(sessions, week.sessions)
    }

    @Test
    fun `a week outside the season has no season week`() {
        // given
        val longAgo = LocalDate.of(2025, 1, 6)

        // when
        val week = PlannedWeek.of(longAgo, listOf(PlannedSession(longAgo, SessionKind.REST, 0)), sessionsDayBefore = emptyList())

        // then
        assertEquals(null, week.seasonWeek)
        assertTrue(week.findings.any { it.rule == "key-quality-ride" }, "validated as a load week: ${week.findings}")
    }
}
