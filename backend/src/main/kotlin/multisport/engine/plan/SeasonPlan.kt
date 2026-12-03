package multisport.engine.plan

import java.time.LocalDate

enum class Block(val phase: Char, val label: String, val focus: String, val ceilingHours: Double) {
    A1_BASE('A', "Base + technique", "Rebuild volume, learn the lifts, build the winter habit. Swim technique 2×/week.", 9.5),
    A2_WINTER_BUILD('A', "Winter build", "Where the Tatra goal is won: FTP. Two quality rides a week, 12+ sessions a month.", 10.5),
    A3_OUTDOOR_BUILD('A', "Outdoor build", "Volume outdoors, long rides return. Swim reaches 1,000 m continuous by July (S2).", 11.5),
    A4_SPECIFIC('A', "Tatra-specific", "Target power on the road bike, climbing, stop discipline. A few lake swims for open water.", 11.5),
    A5_TAPER('A', "Taper", "Cut volume, keep short efforts. Arrive fresh on 31 July.", 11.5),
    BRIDGE('-', "Recover + first triathlon", "Recover from the Tatra Loop, then the sprint (T1). Fitness is high; keep it simple.", 10.0),
    B1_TRI_BASE('B', "Triathlon base", "Run and swim volume grow; bike holds. Gates B1, R1, S3, R2, B2.", 11.0),
    B2_TRI_BUILD('B', "Triathlon build", "Threshold work on all three; long bricks. Half marathon (R3). Go / no-go by 31 March.", 12.5),
    B3_TRI_SPECIFIC('B', "70.3-specific", "Race-pace bricks, open water in a wetsuit (S4), Olympic race (T2), full rehearsal (B3).", 13.0),
    B4_TAPER('B', "Taper", "Cut volume, keep race-pace touches. Arrive fresh.", 13.0),
}

enum class WeekType { LOAD, RECOVERY, TAPER, RACE }

data class SportHours(val swim: Double, val bike: Double, val run: Double, val strength: Double) {
    val total: Double get() = swim + bike + run + strength
}

data class PlanWeek(
    val index: Int,
    val weekStart: LocalDate,
    val block: Block,
    val type: WeekType,
    val targetHours: Double,
    val sportHours: SportHours,
    val focus: String,
    val events: List<String>,
)

data class SeasonPlan(val weeks: List<PlanWeek>, val assumptions: List<String>)

data class BlockSpan(val block: Block, val from: LocalDate, val to: LocalDate)
