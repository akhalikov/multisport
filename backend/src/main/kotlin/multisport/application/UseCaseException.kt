package multisport.application

import multisport.engine.plan.Finding
import multisport.engine.plan.Severity
import java.time.LocalDate

sealed class UseCaseException(override val message: String) : RuntimeException(message)

class GateNotFoundException(gateKey: String) : UseCaseException("Unknown gate: $gateKey.")

class GateAlreadyConfirmedException(gateKey: String) : UseCaseException("Gate $gateKey is already confirmed.")

class InvalidDateRangeException(from: LocalDate, to: LocalDate) :
    UseCaseException("from ($from) is after to ($to).")

class InvalidPasswordException : UseCaseException("Wrong password.")

class InvalidWeekException(message: String) : UseCaseException(message)

/** A week that breaks a rule of WeekValidator. Not a [UseCaseException]: its answer carries the findings. */
class WeekBreaksRulesException(val findings: List<Finding>) : RuntimeException(message(findings)) {
    private companion object {
        fun message(findings: List<Finding>): String {
            val errorCount = findings.count { it.severity == Severity.ERROR }
            return "The week breaks $errorCount ${if (errorCount == 1) "rule" else "rules"}."
        }
    }
}
