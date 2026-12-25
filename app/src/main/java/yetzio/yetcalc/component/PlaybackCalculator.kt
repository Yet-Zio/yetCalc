package yetzio.yetcalc.component

import java.math.BigDecimal
import java.math.RoundingMode

/** How long [seconds] of video or audio take at [speed], in seconds. Null if the speed is not above 0. */
internal fun playbackDuration(seconds: Long, speed: BigDecimal): Long? {
    if (speed.signum() <= 0) return null
    return BigDecimal(seconds).divide(speed, 0, RoundingMode.HALF_UP).toLong()
}
