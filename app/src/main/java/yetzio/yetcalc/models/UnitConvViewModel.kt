package yetzio.yetcalc.models

import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import yetzio.yetcalc.enums.UnitType

class UnitConvViewModel: ViewModel(){

    /** The last typed text of each group, and if it is in the second field. */
    val typed = mutableMapOf<UnitType, Pair<String, Boolean>>()

    private val positions = mutableMapOf<Pair<UnitType, Boolean>, MutableLiveData<Int>>()

    /** The id of the first or second unit of [type]. */
    fun position(type: UnitType, isFirst: Boolean): MutableLiveData<Int> {
        return positions.getOrPut(Pair(type, isFirst)) { MutableLiveData() }
    }

    var currentCheckedChip: Int = -1

    var current_date: MutableLiveData<String> = MutableLiveData("")


    var _firstcur: MutableLiveData<String?> = MutableLiveData("INR")
    var _secondcur: MutableLiveData<String?> = MutableLiveData("USD")
}
