package multisport.application

import java.time.LocalDate

sealed class UseCaseException(override val message: String) : RuntimeException(message)

class GateNotFoundException(gateKey: String) : UseCaseException("Unknown gate: $gateKey.")

class GateAlreadyConfirmedException(gateKey: String) : UseCaseException("Gate $gateKey is already confirmed.")

class InvalidDateRangeException(from: LocalDate, to: LocalDate) :
    UseCaseException("from ($from) is after to ($to).")

class InvalidPasswordException : UseCaseException("Wrong password.")
