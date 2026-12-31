package yetzio.yetcalc.models

import androidx.lifecycle.ViewModel
import java.time.Instant
import java.time.LocalDateTime

class DateCalcViewModel : ViewModel() {
    var from: LocalDateTime = LocalDateTime.now()
    var to: LocalDateTime = LocalDateTime.now()
    var start: LocalDateTime = LocalDateTime.now()

    /** The time shown in all time zones, null for the current time. */
    var zoneTime: Instant? = null
}
