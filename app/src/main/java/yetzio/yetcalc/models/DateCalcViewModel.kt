package yetzio.yetcalc.models

import androidx.lifecycle.ViewModel
import java.time.LocalDate

class DateCalcViewModel : ViewModel() {
    var from: LocalDate = LocalDate.now()
    var to: LocalDate = LocalDate.now()
    var birth: LocalDate? = null
    var ageOn: LocalDate = LocalDate.now()
    var start: LocalDate = LocalDate.now()
}
