package multisport.engine.plan

import multisport.engine.goals.PhaseAConstraints
import java.time.LocalDate

enum class SessionKind(val isRun: Boolean = false, val isSwim: Boolean = false, val hard: Boolean = false) {
    REST,
    EASY_RIDE,
    QUALITY_RIDE(hard = true),
    LONG_RIDE(hard = true),
    EASY_RUN(isRun = true),
    QUALITY_RUN(isRun = true, hard = true),
    LONG_RUN(isRun = true, hard = true),
    BRICK(isRun = true, hard = true),
    SWIM_TECHNIQUE(isSwim = true),
    SWIM_ENDURANCE(isSwim = true),
    SWIM_QUALITY(isSwim = true),
    STRENGTH_LEGS,
    STRENGTH_UPPER,
    CLIMBING,
    WALK,
    BENCHMARK(hard = true),
}

data class PlannedSession(
    val date: LocalDate,
    val kind: SessionKind,
    val durationMin: Int,
    val runKm: Double? = null,
    val label: String? = null,
    /** For a BRICK: the run part is strides, tempo or threshold, not easy. */
    val qualityRun: Boolean = false,
) {
    val isQualityRun: Boolean
        get() = kind == SessionKind.QUALITY_RUN || (kind == SessionKind.BRICK && qualityRun)

    // weekly-plan.md, Step 1: an easy spin up to 60 min does not load the legs; a longer one does.
    val legLoading: Boolean
        get() = when (kind) {
            SessionKind.EASY_RIDE -> durationMin > 60
            SessionKind.QUALITY_RIDE, SessionKind.LONG_RIDE, SessionKind.STRENGTH_LEGS, SessionKind.BENCHMARK -> true
            else -> kind.isRun
        }

    val name: String get() = label ?: kind.name.lowercase().replace('_', ' ')
}

// weekly-plan.md "Week validation checklist" + "the condition" (goals.md).
// A leg strength session is never followed by a hard day; a hard day may be followed by a leg strength session.
object WeekValidator {

    fun validate(
        weekStart: LocalDate,
        sessions: List<PlannedSession>,
        weekType: WeekType = WeekType.LOAD,
        condition: PhaseAConstraints? = null,
    ): List<Finding> {
        val findings = mutableListOf<Finding>()
        val weekDays = (0L..6L).map { weekStart.plusDays(it) }
        // Sessions before weekStart are read too: a Sunday lift is checked against Monday.
        val sessionsByDate = sessions.groupBy { it.date }
        fun sessionsOn(day: LocalDate) = sessionsByDate[day].orEmpty()

        for (day in weekDays) {
            val sessionsYesterday = sessionsOn(day.minusDays(1))
            val sessionsToday = sessionsOn(day)
            for (lift in sessionsYesterday.filter { it.kind == SessionKind.STRENGTH_LEGS }) {
                for (session in sessionsToday) {
                    when {
                        session.kind == SessionKind.STRENGTH_LEGS -> findings += Finding(Severity.ERROR, "strength-then-strength", day,
                            "$day: ${session.name} the day after ${lift.name}. Two leg lifts in a row.")
                        session.kind.hard -> findings += Finding(Severity.ERROR, "strength-then-hard", day,
                            "$day: ${session.name} the day after ${lift.name}. Soreness peaks 24–48 h after lifting — leave 48 h before a hard day.")
                        session.kind.isRun -> findings += Finding(Severity.ERROR, "strength-then-run", day,
                            "$day: ${session.name} the day after ${lift.name}. Running on sore legs: leave 48 h.")
                    }
                }
            }
            if (sessionsYesterday.any { it.kind == SessionKind.QUALITY_RIDE } && sessionsToday.any { it.kind == SessionKind.LONG_RIDE }) {
                findings += Finding(Severity.WARNING, "quality-then-long", day,
                    "$day: long ride the day after a quality ride. Two hard ride days in a row — put an easy day between.")
            }
        }

        for (benchmark in sessions.filter { it.kind == SessionKind.BENCHMARK }) {
            val legLoadingBefore = (1L..2L).flatMap { sessionsOn(benchmark.date.minusDays(it)) }.filter { it.legLoading }
            if (legLoadingBefore.isNotEmpty()) {
                findings += Finding(Severity.ERROR, "benchmark-fresh-legs", benchmark.date,
                    "${benchmark.date}: ${benchmark.name} within 48 h of ${legLoadingBefore.joinToString { "${it.name} (${it.date})" }}. A baseline on tired legs stays wrong for as long as you compare against it.")
            }
        }

        val restDays = weekDays.filter { day -> sessionsOn(day).all { it.kind == SessionKind.REST || it.kind == SessionKind.WALK } }
        if (restDays.isEmpty()) {
            findings += Finding(Severity.ERROR, "rest-day", weekStart, "No full rest day this week. One is non-negotiable.")
        }

        val sessionsInWeek = sessions.filter { it.date in weekDays }
        if (weekType == WeekType.LOAD) {
            if (sessionsInWeek.none { it.kind == SessionKind.QUALITY_RIDE }) {
                findings += Finding(Severity.WARNING, "key-quality-ride", weekStart, "No cycling quality session this week.")
            }
            if (sessionsInWeek.none { it.kind == SessionKind.LONG_RIDE || it.kind == SessionKind.BRICK }) {
                findings += Finding(Severity.WARNING, "key-long-ride", weekStart, "No long ride (or brick) this week.")
            }
        }

        if (condition != null && !weekStart.isAfter(condition.until)) {
            findings += conditionFindings(weekStart, sessionsInWeek, condition)
        }
        return findings
    }

    private fun conditionFindings(weekStart: LocalDate, sessionsInWeek: List<PlannedSession>, condition: PhaseAConstraints): List<Finding> {
        val findings = mutableListOf<Finding>()
        val runs = sessionsInWeek.filter { it.kind.isRun }
        val swims = sessionsInWeek.filter { it.kind.isSwim }
        if (runs.size > condition.maxRunsPerWeek) {
            findings += Finding(Severity.ERROR, "condition-run-count", weekStart,
                "${runs.size} runs planned (brick runs count). The condition allows ${condition.maxRunsPerWeek} until ${condition.until}.")
        }
        val qualityRuns = runs.filter { it.isQualityRun }
        if (qualityRuns.size > condition.maxQualityRunsPerWeek) {
            findings += Finding(Severity.ERROR, "condition-quality-count", weekStart,
                "${qualityRuns.size} quality runs planned. The condition allows ${condition.maxQualityRunsPerWeek} a week until ${condition.until}; every other run stays easy, HR ≤ ${condition.maxEasyRunAvgHr}.")
        }
        for (run in runs) {
            if (condition.qualityRunOnlyOffBike && run.kind == SessionKind.QUALITY_RUN) {
                findings += Finding(Severity.ERROR, "condition-quality-off-bike", run.date,
                    "${run.date}: ${run.name} is a standalone quality run. Before ${condition.until} the quality run goes only off the bike — make it the brick run.")
            }
            when {
                run.runKm == null -> findings += Finding(Severity.WARNING, "condition-run-distance", run.date,
                    "${run.date}: ${run.name} has no distance. Set it so the ${condition.maxRunKm} km cap can be checked.")
                run.runKm > condition.maxRunKm -> findings += Finding(Severity.ERROR, "condition-run-distance", run.date,
                    "${run.date}: ${run.name} is ${run.runKm} km. The cap is ${condition.maxRunKm} km until ${condition.until}.")
            }
        }
        if (swims.size > condition.maxSwimsPerWeek) {
            findings += Finding(Severity.ERROR, "condition-swim-count", weekStart,
                "${swims.size} swims planned. The condition allows ${condition.maxSwimsPerWeek} until ${condition.until}.")
        }
        swims.filter { it.kind != SessionKind.SWIM_TECHNIQUE }.forEach { swim ->
            findings += Finding(Severity.ERROR, "condition-swim-technique", swim.date,
                "${swim.date}: ${swim.name} adds swim volume. Before ${condition.until} swimming stays technique only.")
        }
        return findings
    }
}
