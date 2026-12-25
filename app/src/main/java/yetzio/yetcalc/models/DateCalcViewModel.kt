package yetzio.yetcalc.models

import androidx.lifecycle.ViewModel
import java.time.Instant
import java.time.LocalDate

class DateCalcViewModel : ViewModel() {
    var from: LocalDate = LocalDate.now()
    var to: LocalDate = LocalDate.now()
    var birth: LocalDate? = null
    var ageOn: LocalDate = LocalDate.now()
    var start: LocalDate = LocalDate.now()

    /** The time shown in all time zones, null for the current time. */
    var zoneTime: Instant? = null
}
