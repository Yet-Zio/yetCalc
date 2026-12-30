package yetzio.yetcalc.widget

import android.content.Context
import android.content.SharedPreferences
import android.util.AttributeSet
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.google.android.material.button.MaterialButton
import com.google.android.material.radiobutton.MaterialRadioButton
import yetzio.yetcalc.R
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.config.CalcView
import yetzio.yetcalc.config.ShortcutManager

class HomePreference(context: Context, attrs: AttributeSet) : Preference(context, attrs) {
    private lateinit var calcRadio: MaterialRadioButton
    private lateinit var converterRadio: MaterialRadioButton
    private lateinit var dateRadio: MaterialRadioButton
    private val preferences = context.getDefSharedPrefs()
    private val shortcuts = ShortcutManager(context)
    private lateinit var editor: SharedPreferences.Editor
    private lateinit var calcButton: MaterialButton
    private lateinit var converterButton: MaterialButton
    private lateinit var dateButton: MaterialButton

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        calcRadio = holder.findViewById(R.id.calculatorRadio) as MaterialRadioButton
        converterRadio = holder.findViewById(R.id.converterRadio) as MaterialRadioButton
        dateRadio = holder.findViewById(R.id.dateRadio) as MaterialRadioButton
        calcButton = holder.findViewById(R.id.addCalcHome) as MaterialButton
        converterButton = holder.findViewById(R.id.addUnitHome) as MaterialButton
        dateButton = holder.findViewById(R.id.addDateHome) as MaterialButton
        editor = preferences.edit()
        bindModeRadios()
        calcButton.setOnClickListener { shortcuts.createShortcut(CalcView.CALCULATOR) }
        converterButton.setOnClickListener { shortcuts.createShortcut(CalcView.CONVERTER) }
        dateButton.setOnClickListener { shortcuts.createShortcut(CalcView.DATE) }
    }

    private fun bindModeRadios() {
        val radios = listOf(
            R.string.calculator to calcRadio,
            R.string.converter to converterRadio,
            R.string.date_mode to dateRadio
        )
        val savedMode = preferences.getString(SharedPrefs.PREFMODEKEY, context.getString(R.string.calculator))
        radios.forEach { (name, radio) ->
            radio.setOnCheckedChangeListener(null)
            radio.isChecked = savedMode == context.getString(name)
        }
        radios.forEach { (name, radio) ->
            radio.setOnCheckedChangeListener { _, checked ->
                if (checked) {
                    radios.filter { it.second != radio }.forEach { it.second.isChecked = false }
                    editor.putString(SharedPrefs.PREFMODEKEY, context.getString(name)).apply()
                }
            }
        }
    }
}
