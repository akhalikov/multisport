package multisport.engine.plan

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
        PlannedSession(day(-1), SessionKind.STRENGTH_LEGS, 40, label = "Strength A (previous Sunday)"),
        PlannedSession(day(0), SessionKind.EASY_RIDE, 55, label = "optional easy ride"),
        PlannedSession(day(0), SessionKind.SWIM_TECHNIQUE, 45, label = "swim course"),
        PlannedSession(day(1), SessionKind.QUALITY_RIDE, 75, label = "Builder Day 4"),
        PlannedSession(day(2), SessionKind.EASY_RUN, 45, runKm = 8.0, label = "easy run"),
        PlannedSession(day(2), SessionKind.SWIM_TECHNIQUE, 45, label = "swim course"),
        PlannedSession(day(3), SessionKind.STRENGTH_LEGS, 40, label = "Strength B"),
        PlannedSession(day(4), SessionKind.REST, 0),
        PlannedSession(day(5), SessionKind.BRICK, 150, runKm = 8.0, label = "Builder Day 2 + tempo brick run", qualityRun = true),
        PlannedSession(day(6), SessionKind.STRENGTH_LEGS, 40, label = "Strength A"),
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
            PlannedSession(LocalDate.of(2026, 10, 7), SessionKind.STRENGTH_LEGS, 40, label = "Strength B"),
            PlannedSession(LocalDate.of(2026, 10, 8), SessionKind.QUALITY_RIDE, 70, label = "2×15 tempo"),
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
            PlannedSession(day(3), SessionKind.STRENGTH_LEGS, 40, label = "Strength B"),
            PlannedSession(day(4), SessionKind.EASY_RUN, 40, runKm = 6.0),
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
            if (it.kind == SessionKind.EASY_RUN) it.copy(kind = SessionKind.QUALITY_RUN, runKm = 10.0) else it
        } + PlannedSession(day(0), SessionKind.EASY_RUN, 30, runKm = 5.0)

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
            PlannedSession(september.plusDays(1), SessionKind.QUALITY_RUN, 50, runKm = 10.0),
            PlannedSession(september.plusDays(2), SessionKind.SWIM_ENDURANCE, 60),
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
            PlannedSession(day(0), SessionKind.LONG_RIDE, 150),
            PlannedSession(day(2), SessionKind.BENCHMARK, 60, label = "FTP test"),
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
            PlannedSession(day(0), SessionKind.EASY_RIDE, 50),
            PlannedSession(day(1), SessionKind.SWIM_TECHNIQUE, 45),
            PlannedSession(day(2), SessionKind.EASY_RIDE, 50),
            PlannedSession(day(3), SessionKind.CLIMBING, 90),
            PlannedSession(day(4), SessionKind.EASY_RIDE, 50),
            PlannedSession(day(5), SessionKind.SWIM_TECHNIQUE, 45),
            PlannedSession(day(6), SessionKind.STRENGTH_UPPER, 40),
        )

        // when
        val rules = WeekValidator.validate(monday, sessions, WeekType.RECOVERY).map { it.rule }

        // then
        assertTrue("rest-day" in rules, "$rules")
    }
}
