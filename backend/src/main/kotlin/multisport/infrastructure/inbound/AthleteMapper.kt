package multisport.infrastructure.inbound

import multisport.application.AthleteProfile

object AthleteMapper {

    fun toResponse(athleteProfile: AthleteProfile) = AthleteResponse(
        name = athleteProfile.name,
        streak = StreakResponse(weeks = athleteProfile.streak.weeks, paused = athleteProfile.streak.paused),
    )
}
