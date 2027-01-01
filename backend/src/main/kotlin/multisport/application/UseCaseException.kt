package multisport.application

import multisport.engine.load.TimeOffPeriod
import multisport.engine.plan.Finding
import multisport.engine.plan.Severity
import java.time.Duration
import java.time.LocalDate

sealed class UseCaseException(override val message: String) : RuntimeException(message)

class GateNotFoundException(gateKey: String) : UseCaseException("Unknown gate: $gateKey.")

class GateAlreadyConfirmedException(gateKey: String) : UseCaseException("Gate $gateKey is already confirmed.")

class InvalidDateRangeException(from: LocalDate, to: LocalDate) :
    UseCaseException("from ($from) is after to ($to).")

class InvalidWeekException(message: String) : UseCaseException(message)

class GarminSyncTooSoonException(pause: Duration) :
    UseCaseException("Wait ${pause.toMinutes()} minutes between two manual syncs.")

class InvalidTimeOffException(message: String) : UseCaseException(message)

class TimeOffNotFoundException(periodId: Long) : UseCaseException("Unknown time off: $periodId.")

class TimeOffOverlapException(period: TimeOffPeriod) :
    UseCaseException("These days overlap with another ${period.type.name.lowercase()} period that starts on ${period.firstDay}.")

// Not a UseCaseException: its answer carries the findings, not only a message.
class WeekBreaksRulesException(val findings: List<Finding>) : RuntimeException(message(findings)) {
    private companion object {
        fun message(findings: List<Finding>): String {
            val errorCount = findings.count { it.severity == Severity.ERROR }
            return "The week breaks $errorCount ${if (errorCount == 1) "rule" else "rules"}."
        }
    }
}
