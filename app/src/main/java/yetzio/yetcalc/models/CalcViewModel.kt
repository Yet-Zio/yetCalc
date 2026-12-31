package yetzio.yetcalc.models

import androidx.lifecycle.ViewModel
import yetzio.yetcalc.enums.AngleMode
import yetzio.yetcalc.enums.CalcMode

class CalcViewModel: ViewModel(){
    var calcMode: CalcMode = CalcMode.FIRSTMODE
    var angleMode: AngleMode = AngleMode.DEGREE
    var lastSetFactBt: CalcMode = CalcMode.FIRSTMODE
    var calcModePos: Int? = null
    var varModePos: Int? = null
    var hapticPref: Boolean = true

    // Set while the expression is the untouched result of the last calculation
    var lastResult: String? = null
    // Full-precision numeric result behind the rounded value shown to the user.
    var lastPreciseResult: String? = null
}