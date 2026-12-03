package multisport.engine.plan

import java.time.LocalDate

enum class Severity { ERROR, WARNING }

/** One broken rule. [rule] is a stable id (for UI and tests); [message] is for the athlete. */
data class Finding(val severity: Severity, val rule: String, val date: LocalDate?, val message: String)
