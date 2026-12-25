package yetzio.yetcalc.views.fragments

import android.content.SharedPreferences
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AutoCompleteTextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.edit
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputLayout
import yetzio.yetcalc.R
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.UNITS
import yetzio.yetcalc.component.UNIT_POSITION_KEYS
import yetzio.yetcalc.component.convertUnit
import yetzio.yetcalc.dialogs.showUnitConvSearchDialog
import yetzio.yetcalc.enums.UnitType
import yetzio.yetcalc.models.UnitConvViewModel
import yetzio.yetcalc.utils.copyToClipboard
import yetzio.yetcalc.utils.getUnitsList
import yetzio.yetcalc.views.UnitConvActivity
import yetzio.yetcalc.widget.CalcText

class LengthFragment : UnitFragment(UnitType.LENGTH)
class VolumeFragment : UnitFragment(UnitType.VOLUME)
class AreaFragment : UnitFragment(UnitType.AREA)
class WeightFragment : UnitFragment(UnitType.WEIGHT)
class TemperatureFragment : UnitFragment(UnitType.TEMPERATURE)
class SpeedFragment : UnitFragment(UnitType.SPEED)
class PowerFragment : UnitFragment(UnitType.POWER)
class EnergyFragment : UnitFragment(UnitType.ENERGY)
class PressureFragment : UnitFragment(UnitType.PRESSURE)
class TimeFragment : UnitFragment(UnitType.TIME)
class AngleFragment : UnitFragment(UnitType.ANGLE)
class DataFragment : UnitFragment(UnitType.DATA)

/** Two fields with a unit each. The one that was typed in last is converted to the other. */
abstract class UnitFragment(private val type: UnitType) : Fragment() {

    private lateinit var viewModel: UnitConvViewModel
    private lateinit var preferences: SharedPreferences

    private lateinit var firstText: CalcText
    private lateinit var secondText: CalcText

    private var unitDialog: AlertDialog? = null

    private var secondTyped = false
    // Changes made by the app are not typed
    private var updating = true

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_unitconversions, container, false)
        val activity = requireActivity() as UnitConvActivity
        viewModel = activity.mViewModel
        preferences = activity.preferences
        updating = true

        firstText = view.findViewById(R.id.firstConvField)
        secondText = view.findViewById(R.id.secondConvField)

        setupField(firstText, view.findViewById(R.id.firstConvFieldContainer), false)
        setupField(secondText, view.findViewById(R.id.secondConvFieldContainer), true)
        setupUnit(view.findViewById(R.id.firstConvDropDown), view.findViewById(R.id.firstConvDropDownField), true)
        setupUnit(view.findViewById(R.id.secondConvDropDown), view.findViewById(R.id.secondConvDropDownField), false)

        view.findViewById<MaterialButton>(R.id.switchUnitsButton).setOnClickListener {
            val first = viewModel.position(type, true)
            val second = viewModel.position(type, false)
            val position = first.value
            first.value = second.value
            second.value = position
        }
        return view
    }

    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        val (text, isSecond) = viewModel.typed[type] ?: Pair("", false)
        secondTyped = isSecond
        (if (isSecond) secondText else firstText).setText(text)
        updating = false
        convert()
    }

    private fun setupField(field: CalcText, container: TextInputLayout, isSecond: Boolean) {
        // These can be below zero
        if (type == UnitType.TEMPERATURE || type == UnitType.POWER || type == UnitType.ANGLE) {
            field.inputType = field.inputType or InputType.TYPE_NUMBER_FLAG_SIGNED
        }

        container.setStartIconOnClickListener {
            context?.applicationContext?.copyToClipboard(field.text.toString())
        }

        field.doAfterTextChanged {
            if (!updating) {
                secondTyped = isSecond
                viewModel.typed[type] = Pair(field.text.toString(), isSecond)
                convert()
            }
        }
    }

    private fun setupUnit(container: TextInputLayout, field: AutoCompleteTextView, isFirst: Boolean) {
        val names = requireContext().getUnitsList(type)
        val key = UNIT_POSITION_KEYS.getValue(type).let { if (isFirst) it.first else it.second }
        val position = viewModel.position(type, isFirst)

        val remember = preferences.getBoolean(SharedPrefs.SAVE_RECENT_UNITKEY, true)
        position.value = if (remember) preferences.getInt(key, 0).takeIf { it in names.indices } ?: 0 else 0

        val pick = View.OnClickListener {
            viewModel.currentUnit.value = type
            viewModel.first.value = isFirst
            unitDialog = showUnitConvSearchDialog(requireContext(), requireActivity().applicationContext, names, viewModel, viewLifecycleOwner)
        }
        container.setEndIconOnClickListener(pick)
        field.setOnClickListener(pick)

        position.observe(viewLifecycleOwner) { newValue ->
            preferences.edit { putInt(key, newValue) }
            field.setText(names[newValue])
            unitDialog?.dismiss()
            convert()
        }
    }

    private fun convert() {
        if (updating) return

        val first = UNITS.getValue(type)[viewModel.position(type, true).value ?: return]
        val second = UNITS.getValue(type)[viewModel.position(type, false).value ?: return]

        updating = true
        if (secondTyped) firstText.setText(convertUnit(secondText.text.toString(), second, first))
        else secondText.setText(convertUnit(firstText.text.toString(), first, second))
        updating = false
    }
}
