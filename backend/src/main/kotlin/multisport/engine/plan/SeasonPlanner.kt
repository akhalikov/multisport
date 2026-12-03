package multisport.engine.plan

import multisport.engine.goals.Goal
import multisport.engine.goals.GoalPriority
import multisport.engine.goals.GoalStack
import multisport.engine.goals.PhaseAConstraints
import multisport.engine.roundedTo
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * The shape of every week from now to the last goal. Precedence: race week, the taper before an
 * A-race, the recovery week after one, then 3 load weeks : 1 recovery week, counted across blocks.
 */
object SeasonPlanner {
    internal const val LOAD_WEEKS_PER_CYCLE = 3
    internal const val MAX_WEEK_HOURS = 14.0
    private const val PHASE_A_START_HOURS = 8.0
    private const val PHASE_B_START_HOURS = 9.0
    private const val LOAD_WEEK_RAMP = 1.05
    private const val RECOVERY_FACTOR = 0.65
    private const val POST_RACE_RECOVERY_FACTOR = 0.45
    private const val TAPER_FACTOR = 0.60
    private const val A_RACE_WEEK_FACTOR = 0.40
    private const val B_RACE_WEEK_FACTOR = 0.75
    private const val SWIM_SESSION_HOURS = 0.75
    private const val RUN_SESSION_HOURS = 0.75
    private const val STRENGTH_SESSION_HOURS = 0.67

    fun plan(stack: GoalStack, blocks: List<BlockSpan>, from: LocalDate): SeasonPlan {
        val lastWeekStart = monday(stack.ordered.last().date)
        val goalsByWeekStart = stack.goals.groupBy { monday(it.date) }

        val weeks = mutableListOf<PlanWeek>()
        var lastLoadHours: Double? = null
        var loadWeekStreak = 0
        var afterARace = false
        var weekStart = monday(from)
        var weekIndex = 1
        while (!weekStart.isAfter(lastWeekStart)) {
            val block = blockFor(blocks, weekStart)
            val goalsThisWeek = goalsByWeekStart[weekStart].orEmpty()
            val aRaceThisWeek = goalsThisWeek.any { it.priority == GoalPriority.A }
            val aRaceNextWeek = goalsByWeekStart[weekStart.plusWeeks(1)].orEmpty().any { it.priority == GoalPriority.A }

            val type = when {
                goalsThisWeek.isNotEmpty() -> WeekType.RACE
                aRaceNextWeek -> WeekType.TAPER
                afterARace -> WeekType.RECOVERY
                loadWeekStreak >= LOAD_WEEKS_PER_CYCLE -> WeekType.RECOVERY
                else -> WeekType.LOAD
            }
            val referenceHours = lastLoadHours ?: PHASE_A_START_HOURS
            val targetHours = when (type) {
                WeekType.LOAD -> (lastLoadHours?.let { it * LOAD_WEEK_RAMP } ?: phaseStartHours(block)).coerceAtMost(block.ceilingHours)
                WeekType.RECOVERY -> referenceHours * if (afterARace) POST_RACE_RECOVERY_FACTOR else RECOVERY_FACTOR
                WeekType.TAPER -> referenceHours * TAPER_FACTOR
                WeekType.RACE -> referenceHours * if (aRaceThisWeek) A_RACE_WEEK_FACTOR else B_RACE_WEEK_FACTOR
            }.roundedTo(1)

            val condition = stack.condition?.takeIf { !weekStart.isAfter(it.until) }
            val sportHours = sportHours(block, type, targetHours, referenceHours, condition)
            weeks += PlanWeek(weekIndex, weekStart, block, type, targetHours, sportHours, focus(block, type), events(stack, weekStart, goalsThisWeek))

            when (type) {
                WeekType.LOAD -> {
                    lastLoadHours = targetHours
                    loadWeekStreak++
                }
                WeekType.RECOVERY -> {
                    loadWeekStreak = 0
                    if (afterARace) {
                        afterARace = false
                        lastLoadHours = null
                    }
                }
                WeekType.TAPER -> loadWeekStreak = 0
                WeekType.RACE -> {
                    loadWeekStreak = 0
                    if (aRaceThisWeek) afterARace = true
                }
            }
            weekStart = weekStart.plusWeeks(1)
            weekIndex++
        }

        val assumptions = buildList {
            stack.goals.filter { !it.dateIsExact }.forEach {
                add("${it.name}: date ${it.date} is a placeholder (not yet announced). Taper weeks move with it.")
            }
            add("Weekly hours start at $PHASE_A_START_HOURS h and grow ${percent(LOAD_WEEK_RAMP - 1)} per load week, capped per block.")
            add("Phase A swim/run hours assume $SWIM_SESSION_HOURS h per swim and $RUN_SESSION_HOURS h per easy run.")
            add("Phase B sport split is a starting default (swim/bike/run/strength), to be tuned from real data.")
        }
        return SeasonPlan(weeks, assumptions)
    }

    fun monday(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    private fun phaseStartHours(block: Block) = if (block.phase == 'A') PHASE_A_START_HOURS else PHASE_B_START_HOURS

    private fun sportHours(
        block: Block,
        type: WeekType,
        targetHours: Double,
        referenceHours: Double,
        condition: PhaseAConstraints?,
    ): SportHours {
        if (condition != null) {
            // The condition fixes the swim and run session counts; only lighter weeks scale them down.
            val scale = if (type == WeekType.LOAD) 1.0 else (targetHours / referenceHours).coerceAtMost(1.0)
            val swimHours = condition.maxSwimsPerWeek * SWIM_SESSION_HOURS * scale
            val runHours = condition.maxRunsPerWeek * RUN_SESSION_HOURS * scale
            val strengthSessions = when (block) {
                Block.A1_BASE, Block.A2_WINTER_BUILD, Block.A3_OUTDOOR_BUILD -> 2
                Block.A4_SPECIFIC -> 1
                else -> 0
            }
            val strengthHours = strengthSessions * STRENGTH_SESSION_HOURS * scale
            val bikeHours = (targetHours - swimHours - runHours - strengthHours).coerceAtLeast(0.0)
            return SportHours(swimHours.roundedTo(1), bikeHours.roundedTo(1), runHours.roundedTo(1), strengthHours.roundedTo(1))
        }
        val (swimShare, bikeShare, runShare, strengthShare) = when (block) {
            Block.BRIDGE -> listOf(0.20, 0.50, 0.25, 0.05)
            Block.B1_TRI_BASE -> listOf(0.20, 0.45, 0.27, 0.08)
            Block.B2_TRI_BUILD -> listOf(0.18, 0.46, 0.28, 0.08)
            else -> listOf(0.17, 0.50, 0.28, 0.05)
        }
        return SportHours(
            (targetHours * swimShare).roundedTo(1),
            (targetHours * bikeShare).roundedTo(1),
            (targetHours * runShare).roundedTo(1),
            (targetHours * strengthShare).roundedTo(1),
        )
    }

    private fun focus(block: Block, type: WeekType): String = when (type) {
        WeekType.RECOVERY -> "Recovery week: less volume, same habits, everything easy."
        WeekType.TAPER -> "Taper: volume down, a few short race-pace efforts."
        WeekType.RACE -> "Race week. Target hours are the training around the race, not the race itself."
        WeekType.LOAD -> block.focus
    }

    private fun events(stack: GoalStack, weekStart: LocalDate, goalsThisWeek: List<Goal>): List<String> = buildList {
        fun isInWeek(date: LocalDate) = !date.isBefore(weekStart) && !date.isAfter(weekStart.plusDays(6))
        goalsThisWeek.forEach { goal ->
            val dayName = goal.date.dayOfWeek.name.lowercase().replaceFirstChar(Char::uppercase)
            add("🏁 ${goal.name} — $dayName ${goal.date}${if (goal.dateIsExact) "" else " (date not confirmed)"}")
        }
        stack.gates.forEach { gate ->
            if (isInWeek(gate.targetFrom.atDay(1))) add("Gate ${gate.key} window opens: ${gate.title}")
        }
        stack.goNoGo.forEach { rule ->
            if (isInWeek(rule.decideBy)) add("🚦 Go / no-go for ${stack.goal(rule.goalKey).name}: needs ${rule.requiredGates.joinToString()}")
        }
        stack.condition?.let { condition ->
            if (isInWeek(condition.until)) add("The condition ends after ${condition.until}: triathlon volume may grow from here.")
        }
    }

    private fun blockFor(blocks: List<BlockSpan>, weekStart: LocalDate): Block =
        blocks.firstOrNull { !weekStart.isBefore(it.from) && !weekStart.isAfter(it.to) }?.block
            ?: error("No block covers the week starting $weekStart. Check the block calendar.")

    private fun percent(share: Double) = "${Math.round(share * 100)}%"
}
