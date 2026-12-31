package yetzio.yetcalc.widget

import android.content.Context
import android.content.SharedPreferences
import android.util.AttributeSet
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.radiobutton.MaterialRadioButton
import yetzio.yetcalc.R
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.config.CalcView
import yetzio.yetcalc.config.ShortcutManager

class HomePreference(context: Context, attrs: AttributeSet) : Preference(context, attrs) {

    private lateinit var calcRadioBt: MaterialRadioButton
    private lateinit var unitRadioBt: MaterialRadioButton
    private lateinit var pgRadioBt: MaterialRadioButton
    private lateinit var dateRadioBt: MaterialRadioButton
    private lateinit var graphRadioBt: MaterialRadioButton
    private lateinit var toolsRadioBt: MaterialRadioButton
    private val sharedPrefs = context.getDefSharedPrefs()
    private val shortcutManager = ShortcutManager(context)

    private lateinit var prefMode: String
    private lateinit var editor: SharedPreferences.Editor

    private lateinit var addCalcHome: MaterialButton
    private lateinit var addUnitHome: MaterialButton
    private lateinit var addPGHome: MaterialButton
    private lateinit var addDateHome: MaterialButton
    private lateinit var addGraphHome: MaterialButton
    private lateinit var addToolsHome: MaterialButton

    private lateinit var refreshShortcutSwitch: MaterialSwitch

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)

        calcRadioBt = holder.findViewById(R.id.calculatorRadio) as MaterialRadioButton
        unitRadioBt = holder.findViewById(R.id.converterRadio) as MaterialRadioButton
        pgRadioBt = holder.findViewById(R.id.programmerRadio) as MaterialRadioButton
        dateRadioBt = holder.findViewById(R.id.dateRadio) as MaterialRadioButton
        graphRadioBt = holder.findViewById(R.id.graphRadio) as MaterialRadioButton
        toolsRadioBt = holder.findViewById(R.id.toolsRadio) as MaterialRadioButton

        addCalcHome = holder.findViewById(R.id.addCalcHome) as MaterialButton
        addUnitHome = holder.findViewById(R.id.addUnitHome) as MaterialButton
        addPGHome = holder.findViewById(R.id.addPGHome) as MaterialButton
        addDateHome = holder.findViewById(R.id.addDateHome) as MaterialButton
        addGraphHome = holder.findViewById(R.id.addGraphHome) as MaterialButton
        addToolsHome = holder.findViewById(R.id.addToolsHome) as MaterialButton

        refreshShortcutSwitch = holder.findViewById(R.id.refreshShortcutSwitch) as MaterialSwitch

        prefMode = sharedPrefs.getString(SharedPrefs.PREFMODEKEY, context.getString(R.string.calculator)).toString()
        editor = sharedPrefs.edit()

        setupPrefRadios()
        setupAddToHomeButtons()
        setupRefreshShortcut()
    }

    private fun setupPrefRadios(){
        val radios = mapOf(
            R.string.calculator to calcRadioBt,
            R.string.converter to unitRadioBt,
            R.string.programmer to pgRadioBt,
            R.string.date_mode to dateRadioBt,
            R.string.graph_mode to graphRadioBt,
            R.string.tools_mode to toolsRadioBt
        )

        for((name, radio) in radios){
            radio.setOnCheckedChangeListener(null)
            radio.isChecked = prefMode == context.getString(name)
        }

        for((name, radio) in radios){
            radio.setOnCheckedChangeListener { _, isChecked ->
                if(isChecked){
                    radios.values.filter { it != radio }.forEach { it.isChecked = false }

                    prefMode = context.getString(name)
                    editor.putString(SharedPrefs.PREFMODEKEY, prefMode)
                    editor.apply()
                }
            }
        }
    }

    private fun setupAddToHomeButtons(){
        addCalcHome.setOnClickListener {
            shortcutManager.createShortcut(CalcView.CALCULATOR)
        }

        addUnitHome.setOnClickListener {
            shortcutManager.createShortcut(CalcView.CONVERTER)
        }

        addPGHome.setOnClickListener {
            shortcutManager.createShortcut(CalcView.PROGRAMMER)
        }

        addDateHome.setOnClickListener {
            shortcutManager.createShortcut(CalcView.DATE)
        }

        addGraphHome.setOnClickListener {
            shortcutManager.createShortcut(CalcView.GRAPH)
        }

        addToolsHome.setOnClickListener {
            shortcutManager.createShortcut(CalcView.TOOLS)
        }
    }

    private fun setupRefreshShortcut(){
        val refreshShortcut = sharedPrefs.getBoolean(SharedPrefs.REFRESH_SHORTCUT, true)

        if(refreshShortcut){
            refreshShortcutSwitch.isChecked = true
        }

        refreshShortcutSwitch.setOnCheckedChangeListener { buttonView, isChecked ->
            if(isChecked){
                editor.putBoolean(SharedPrefs.REFRESH_SHORTCUT, true)
                editor.apply()
            }
            else{
                editor.putBoolean(SharedPrefs.REFRESH_SHORTCUT, false)
                editor.apply()
            }
        }
    }
}