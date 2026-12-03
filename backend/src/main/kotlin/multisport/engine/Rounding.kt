package multisport.engine

import kotlin.math.pow

internal fun Double.roundedTo(decimals: Int): Double {
    val factor = 10.0.pow(decimals)
    return Math.round(this * factor) / factor
}
