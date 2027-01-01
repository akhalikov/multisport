package multisport.application

// Not a UseCaseException: the login answers with a redirect to the login screen, not with JSON.
sealed class LoginException(message: String) : RuntimeException(message)

class AthleteNotAllowedException : LoginException("This Strava athlete has no access.")

class StravaLoginFailedException : LoginException("Strava gave no athlete for the login.")
