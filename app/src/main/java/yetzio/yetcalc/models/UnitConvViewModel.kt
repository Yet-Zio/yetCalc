package yetzio.yetcalc.models

import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import yetzio.yetcalc.enums.UnitType

class UnitConvViewModel: ViewModel(){

    /** If set, gets the next picked unit instead of the first or second field. */
    var onUnitPicked: ((String) -> Unit)? = null

    fun setUnitPosition(isFirst: Boolean, unitType: UnitType?, position: Int, value: String) {
        onUnitPicked?.let {
            it(value)
            return
        }

        when {
            unitType != UnitType.CURRENCY -> if(unitType != null) position(unitType, isFirst).value = position
            isFirst -> _firstcur.value = value
            else -> _secondcur.value = value
        }
    }

    /** The last typed text of each group, and if it is in the second field. */
    val typed = mutableMapOf<UnitType, Pair<String, Boolean>>()

    private val positions = mutableMapOf<Pair<UnitType, Boolean>, MutableLiveData<Int>>()

    /** The position of the first or second unit in the list of [type]. */
    fun position(type: UnitType, isFirst: Boolean): MutableLiveData<Int> {
        return positions.getOrPut(Pair(type, isFirst)) { MutableLiveData() }
    }

    var currentCheckedChip: Int = -1

    var current_date: MutableLiveData<String> = MutableLiveData("")

    var first: MutableLiveData<Boolean> = MutableLiveData(true)
    var currentUnit : MutableLiveData<UnitType> = MutableLiveData(UnitType.CURRENCY)

    var _firstcur: MutableLiveData<String?> = MutableLiveData("INR")
    var _secondcur: MutableLiveData<String?> = MutableLiveData("USD")

    var isChipAdded: MutableLiveData<Boolean> = MutableLiveData(false)
    var _localPinList: MutableLiveData<MutableSet<String>?> = MutableLiveData(mutableSetOf())
}
