package multisport.engine.load

import multisport.engine.roundedTo
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class RecoveryDay(
    val date: LocalDate,
    val hrvOvernightMs: Double? = null,
    val hrvStatus: String? = null,
    val restingHr: Int? = null,
    val sleepSeconds: Int? = null,
)

enum class ReadinessVerdict(val severity: Int) {
    GO(0), EASY(1), REST(2), TIME_OFF(3), INSUFFICIENT_DATA(-1)
}

data class Readiness(
    val date: LocalDate,
    val verdict: ReadinessVerdict,
    val acwr: Double?,
    val acuteTss: Double?,
    val chronicWeeklyTss: Double?,
    val tsb: Double?,
    val reasons: List<String>,
)

// The two recovery gates of weekly-plan.md: the device check, then the body check, which wins.
object ReadinessCalculator {
    private const val ACWR_REST = 1.5
    private const val ACWR_EASY = 1.3
    private const val ACWR_LOW = 0.8
    private const val TSB_DEEP_FATIGUE = -30.0
    private const val MIN_HISTORY_DAYS = 28
    private const val MIN_CHRONIC_WEEKLY_TSS = 50.0
    private const val HRV_SUPPRESSED_RATIO = 0.85
    private const val RHR_ELEVATED_BPM = 5
    private const val SHORT_SLEEP_SECONDS = 6 * 3600
    private const val HRV_LOW_STREAK_DAYS = 3
    private val LOW_HRV_STATUSES = setOf("LOW", "UNBALANCED", "POOR")

    fun compute(
        today: LocalDate,
        dailyTss: Map<LocalDate, Double>,
        recovery: List<RecoveryDay>,
        legsSore: Boolean? = null,
        timeOff: List<TimeOffPeriod> = emptyList(),
    ): Readiness {
        val reasons = mutableListOf<Pair<ReadinessVerdict, String>>()

        // The call is made in the morning, so the load windows end yesterday.
        val yesterday = today.minusDays(1)
        val firstTrainingDay = dailyTss.keys.minOrNull()
        val historyDays = firstTrainingDay?.let { ChronoUnit.DAYS.between(it, today) } ?: 0
        val acuteTss = sumOfDaysEndingOn(dailyTss, yesterday, 7)
        val chronicWeeklyTss = sumOfDaysEndingOn(dailyTss, yesterday, 28) / 4.0
        val tsb = firstTrainingDay?.takeIf { !it.isAfter(yesterday) }?.let { Pmc.series(dailyTss, it, today).last().tsb }

        val hasLoadHistory = historyDays >= MIN_HISTORY_DAYS && chronicWeeklyTss >= MIN_CHRONIC_WEEKLY_TSS
        val acwr = if (hasLoadHistory) acuteTss / chronicWeeklyTss else null

        val easyReturn = TimeOff.easyReturn(timeOff, today)
        if (easyReturn != null) {
            reasons += ReadinessVerdict.EASY to
                "Day ${easyReturn.dayBack} of ${easyReturn.easyDays} back after ${easyReturn.daysOff} days off. Keep it easy."
        }

        if (acwr != null) {
            when {
                acwr > ACWR_REST -> reasons += ReadinessVerdict.REST to
                    "Load spike: last 7 days ${acuteTss.format(0)} TSS is ${acwr.format(2)}× your usual week (${chronicWeeklyTss.format(0)}). Rest or very easy today."
                acwr > ACWR_EASY -> reasons += ReadinessVerdict.EASY to
                    "Load is climbing fast: ${acwr.format(2)}× your usual week. Keep today easy."
                acwr < ACWR_LOW -> reasons += ReadinessVerdict.GO to
                    "Light week so far (${acwr.format(2)}× usual).${if (easyReturn == null) " Fresh — fine for quality if the plan says so." else ""}"
                else -> reasons += ReadinessVerdict.GO to
                    "Load is in your normal range (${acwr.format(2)}× usual week)."
            }
        } else {
            reasons += ReadinessVerdict.GO to
                "Not enough training history for a load ratio yet (need $MIN_HISTORY_DAYS days and ≥${MIN_CHRONIC_WEEKLY_TSS.format(0)} TSS/week)."
        }
        if (tsb != null && tsb < TSB_DEEP_FATIGUE) {
            reasons += ReadinessVerdict.EASY to "Form is very low (TSB ${tsb.format(0)}). You are carrying a lot of fatigue."
        }

        val recoveryByDate = recovery.associateBy { it.date }
        val lastNight = recoveryByDate[today]
        var overnightWarnings = 0
        if (lastNight != null) {
            if (isHrvLow(lastNight, recoveryByDate)) {
                overnightWarnings++
                reasons += ReadinessVerdict.GO to "HRV is below your normal band last night."
            }
            val restingHrBaseline = sevenNightBaseline(recoveryByDate, today) { it.restingHr?.toDouble() }
            if (lastNight.restingHr != null && restingHrBaseline != null && lastNight.restingHr - restingHrBaseline >= RHR_ELEVATED_BPM) {
                overnightWarnings++
                reasons += ReadinessVerdict.GO to
                    "Resting HR ${lastNight.restingHr} is ${(lastNight.restingHr - restingHrBaseline).format(0)} bpm above your 7-day normal."
            }
            if (lastNight.sleepSeconds != null && lastNight.sleepSeconds < SHORT_SLEEP_SECONDS) {
                overnightWarnings++
                reasons += ReadinessVerdict.GO to "Short sleep: ${(lastNight.sleepSeconds / 3600.0).format(1)} h."
            }
        }
        if (overnightWarnings >= 2) {
            reasons += ReadinessVerdict.EASY to "$overnightWarnings overnight warning signs together. Make today easy."
        }
        val hrvLowStreakDays = hrvLowStreakDays(today, recoveryByDate)
        if (hrvLowStreakDays >= HRV_LOW_STREAK_DAYS) {
            reasons += ReadinessVerdict.EASY to
                "HRV has been below the band $hrvLowStreakDays days running. Drop sessions in this order: the fresh mid-week run first, then the optional easy ride. Keep the key bike session and the lifts."
        }

        if (legsSore == true) {
            reasons += ReadinessVerdict.EASY to
                "Body check says the legs are sore. That wins over the device data — no hard session today."
        }

        val hasNoData = dailyTss.isEmpty() && lastNight == null && legsSore == null
        val periodsToday = TimeOff.periodsWithoutTraining(timeOff, today)
        if (periodsToday.isNotEmpty()) {
            reasons.clear()
            periodsToday.forEach { reasons += ReadinessVerdict.TIME_OFF to "Time off: ${it.type.name.lowercase()} since ${it.firstDay}." }
        }
        val verdict = if (hasNoData && periodsToday.isEmpty()) ReadinessVerdict.INSUFFICIENT_DATA else reasons.maxBy { it.first.severity }.first

        return Readiness(
            date = today,
            verdict = verdict,
            acwr = acwr?.roundedTo(2),
            acuteTss = acuteTss.roundedTo(1),
            chronicWeeklyTss = chronicWeeklyTss.roundedTo(1),
            tsb = tsb,
            reasons = reasons.sortedByDescending { it.first.severity }.map { it.second },
        )
    }

    private fun sumOfDaysEndingOn(dailyTss: Map<LocalDate, Double>, lastDay: LocalDate, days: Int): Double =
        (0 until days).sumOf { dailyTss[lastDay.minusDays(it.toLong())] ?: 0.0 }

    private fun sevenNightBaseline(
        recoveryByDate: Map<LocalDate, RecoveryDay>,
        day: LocalDate,
        value: (RecoveryDay) -> Double?,
    ): Double? {
        val values = (1..7).mapNotNull { recoveryByDate[day.minusDays(it.toLong())]?.let(value) }
        return if (values.size >= 5) values.average() else null
    }

    private fun isHrvLow(night: RecoveryDay, recoveryByDate: Map<LocalDate, RecoveryDay>): Boolean {
        if (night.hrvStatus?.uppercase() in LOW_HRV_STATUSES) return true
        val hrvBaseline = sevenNightBaseline(recoveryByDate, night.date) { it.hrvOvernightMs } ?: return false
        return night.hrvOvernightMs != null && night.hrvOvernightMs < hrvBaseline * HRV_SUPPRESSED_RATIO
    }

    private fun hrvLowStreakDays(today: LocalDate, recoveryByDate: Map<LocalDate, RecoveryDay>): Int {
        var streakDays = 0
        var day = today
        while (true) {
            val night = recoveryByDate[day] ?: break
            if (!isHrvLow(night, recoveryByDate)) break
            streakDays++
            day = day.minusDays(1)
        }
        return streakDays
    }

    private fun Double.format(decimals: Int) = "%.${decimals}f".format(this)
}
