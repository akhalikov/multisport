package multisport.engine.plan

import multisport.engine.Sport
import multisport.engine.goals.PhaseAConstraints
import java.time.LocalDate

enum class SessionKind(
    /** The sport this kind fixes; null where any sport fits (a benchmark) or none (rest). */
    val sport: Sport?,
    val isRun: Boolean = false,
    val isSwim: Boolean = false,
    val hard: Boolean = false,
) {
    REST(null),
    EASY_RIDE(Sport.CYCLING),
    QUALITY_RIDE(Sport.CYCLING, hard = true),
    LONG_RIDE(Sport.CYCLING, hard = true),
    EASY_RUN(Sport.RUNNING, isRun = true),
    QUALITY_RUN(Sport.RUNNING, isRun = true, hard = true),
    LONG_RUN(Sport.RUNNING, isRun = true, hard = true),
    // Stored as a ride; its run part is a step with sport RUNNING.
    BRICK(Sport.CYCLING, isRun = true, hard = true),
    SWIM_TECHNIQUE(Sport.SWIMMING, isSwim = true),
    SWIM_ENDURANCE(Sport.SWIMMING, isSwim = true),
    SWIM_QUALITY(Sport.SWIMMING, isSwim = true),
    STRENGTH_LEGS(Sport.STRENGTH),
    STRENGTH_UPPER(Sport.STRENGTH),
    CLIMBING(Sport.CLIMBING),
    WALK(Sport.WALKING_HIKING),
    BENCHMARK(null, hard = true),
}

data class PlannedSession(
    val date: LocalDate,
    val kind: SessionKind,
    val durationS: Int,
    val runDistanceM: Int? = null,
    val title: String? = null,
    /** For a BRICK: the run part is strides, tempo or threshold, not easy. */
    val qualityRun: Boolean = false,
    val sport: Sport? = kind.sport,
    /** The coach's note: why this session, what it should feel like. */
    val description: String? = null,
    val steps: List<WorkoutStep> = emptyList(),
) {
    val durationMin: Int get() = durationS / 60

    val runKm: Double? get() = runDistanceM?.let { it / 1000.0 }

    val isQualityRun: Boolean
        get() = kind == SessionKind.QUALITY_RUN || (kind == SessionKind.BRICK && qualityRun)

    // weekly-plan.md, Step 1: an easy spin up to 60 min does not load the legs; a longer one does.
    val legLoading: Boolean
        get() = when (kind) {
            SessionKind.EASY_RIDE -> durationMin > 60
            SessionKind.QUALITY_RIDE, SessionKind.LONG_RIDE, SessionKind.STRENGTH_LEGS, SessionKind.BENCHMARK -> true
            else -> kind.isRun
        }

    val name: String get() = title ?: kind.name.lowercase().replace('_', ' ')

    /** What makes this session impossible to store or to send to a watch. Empty when it is fine. */
    fun shapeProblems(): List<String> = buildList {
        when {
            kind == SessionKind.REST && sport != null -> add("$date: a rest day has no sport.")
            kind == SessionKind.BENCHMARK && sport == null -> add("$date: a benchmark needs a sport.")
            kind.sport != null && sport != kind.sport -> add("$date: ${kind.name} is ${kind.sport}, not $sport.")
        }
        if (durationS < 0) add("$date: ${name} has a negative duration.")
        if (runDistanceM != null && runDistanceM <= 0) add("$date: ${name} has a run distance that is not positive.")
        steps.forEach { step -> addAll(step.problems(isTopLevel = true, isInBrick = kind == SessionKind.BRICK).map { "$date: ${name}: $it" }) }
    }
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
            val runKm = run.runKm
            when {
                runKm == null -> findings += Finding(Severity.WARNING, "condition-run-distance", run.date,
                    "${run.date}: ${run.name} has no distance. Set it so the ${condition.maxRunKm} km cap can be checked.")
                runKm > condition.maxRunKm -> findings += Finding(Severity.ERROR, "condition-run-distance", run.date,
                    "${run.date}: ${run.name} is $runKm km. The cap is ${condition.maxRunKm} km until ${condition.until}.")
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
