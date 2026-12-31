package yetzio.yetcalc.models

import yetzio.yetcalc.enums.NumberSystem

/** The [numberSystem] is only set for calculations of programmer mode. */
data class HistoryItem(
    var timestamp: String,
    var expression: String,
    var result: String,
    val numberSystem: NumberSystem? = null
)
