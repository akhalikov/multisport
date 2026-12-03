package multisport.engine.load

import multisport.engine.roundedTo
import java.time.LocalDate

data class PmcDay(val date: LocalDate, val tss: Double, val ctl: Double, val atl: Double, val tsb: Double)

object Pmc {
    const val CTL_DAYS = 42
    const val ATL_DAYS = 7

    fun series(
        dailyTss: Map<LocalDate, Double>,
        from: LocalDate,
        to: LocalDate,
        seedCtl: Double = 0.0,
        seedAtl: Double = 0.0,
    ): List<PmcDay> {
        require(!to.isBefore(from)) { "to ($to) is before from ($from)" }
        val series = ArrayList<PmcDay>()
        var ctl = seedCtl
        var atl = seedAtl
        var day = from
        while (!day.isAfter(to)) {
            val tss = dailyTss[day] ?: 0.0
            // The form you wake up with: today's session does not change today's TSB.
            val tsb = ctl - atl
            ctl += (tss - ctl) / CTL_DAYS
            atl += (tss - atl) / ATL_DAYS
            series += PmcDay(day, tss.roundedTo(1), ctl.roundedTo(1), atl.roundedTo(1), tsb.roundedTo(1))
            day = day.plusDays(1)
        }
        return series
    }
}
