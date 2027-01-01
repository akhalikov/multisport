package multisport.infrastructure.inbound

data class AthleteResponse(val name: String, val streak: StreakResponse)

data class StreakResponse(val weeks: Int, val paused: Boolean)
