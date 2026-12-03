package multisport.application

import jakarta.enterprise.context.ApplicationScoped
import multisport.engine.goals.ArturGoalStack
import multisport.engine.goals.ConditionBreach
import multisport.engine.goals.GateDetector
import multisport.engine.goals.GateStatus
import multisport.engine.goals.GoNoGoResult
import multisport.engine.goals.PhaseAConstraints
import multisport.engine.plan.SeasonPlanner
import multisport.infrastructure.outbound.ActivityRepository
import multisport.infrastructure.outbound.AthleteRepository
import multisport.infrastructure.outbound.GateConfirmationRepository
import java.time.Clock
import java.time.LocalDate

data class GatesOverview(
    val statuses: List<GateStatus>,
    val goNoGo: GoNoGoResult,
    val condition: PhaseAConstraints,
    val conditionBreaches: List<ConditionBreach>,
)

@ApplicationScoped
class GatesQuery(
    private val athleteRepository: AthleteRepository,
    private val activityRepository: ActivityRepository,
    private val gateConfirmationRepository: GateConfirmationRepository,
    private val clock: Clock,
) {

    fun get(): GatesOverview {
        val athlete = athleteRepository.getAthlete()
        val today = LocalDate.now(clock)
        val activities = activityRepository.getActivityRecords(athlete.athleteId)
        val statuses = GateDetector.evaluate(
            gates = ArturGoalStack.GATES,
            activities = activities,
            confirmedOn = gateConfirmationRepository.getConfirmations(athlete.athleteId),
            today = today,
        )
        // Rules that started in Oct and Nov 2026 would flag older weeks that they never covered.
        val currentWeekStart = SeasonPlanner.monday(today)
        return GatesOverview(
            statuses = statuses,
            goNoGo = ArturGoalStack.GO_NO_GO.evaluate(statuses, today),
            condition = ArturGoalStack.CONDITION,
            conditionBreaches = ArturGoalStack.CONDITION.audit(activities).filter { it.weekStart == currentWeekStart },
        )
    }
}
