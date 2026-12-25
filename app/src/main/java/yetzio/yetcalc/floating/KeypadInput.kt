package yetzio.yetcalc.floating

import yetzio.yetcalc.component.startsNewCalculation

/** The expression of the floating calculator, which has no cursor: keys are always added at the end. */
class KeypadInput {
    var text = ""
        private set
    private var isResult = false

    fun type(key: String) {
        if (isResult && startsNewCalculation(key)) text = ""
        text += key
        isResult = false
    }

    /** Closes a bracket if one is open and there is something in it, otherwise opens one. */
    fun typeBracket() {
        val open = text.count { it == '(' } - text.count { it == ')' }
        val last = text.lastOrNull()
        type(if (!isResult && open > 0 && last != null && (last.isDigit() || last in ".)%")) ")" else "(")
    }

    fun delete() {
        text = text.dropLast(1)
        isResult = false
    }

    fun clear() {
        text = ""
        isResult = false
    }

    fun showResult(result: String) {
        text = result
        isResult = true
    }

    /** False if there is nothing to calculate. */
    fun canCalculate() = text.isNotEmpty() && !isResult
}
