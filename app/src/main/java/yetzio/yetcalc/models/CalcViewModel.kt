package yetzio.yetcalc.models

import androidx.lifecycle.ViewModel
import yetzio.yetcalc.enums.AngleMode

class CalcViewModel: ViewModel(){
    var angleMode: AngleMode = AngleMode.DEGREE
    /** The place in the list of key modes. */
    var keyMode = 0
    var varModePos: Int? = null
    var hapticPref: Boolean = true

    // Set while the expression is the untouched result of the last calculation
    var lastResult: String? = null
}