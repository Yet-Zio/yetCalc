package yetzio.yetcalc.views

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputLayout
import yetzio.yetcalc.R
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.enabledUnitGroups
import yetzio.yetcalc.config.CalcBaseActivity
import yetzio.yetcalc.config.CalcView
import yetzio.yetcalc.adapters.ModeSelectAdapter
import yetzio.yetcalc.utils.getThemeColor
import yetzio.yetcalc.dialogs.showGlobalUnitPicker
import yetzio.yetcalc.dialogs.GlobalUnitSelection
import yetzio.yetcalc.enums.UnitType
import yetzio.yetcalc.models.UnitConvRecentTab
import yetzio.yetcalc.models.UnitConvViewModel
import yetzio.yetcalc.models.UnitGroup
import yetzio.yetcalc.views.fragments.AngleFragment
import yetzio.yetcalc.views.fragments.AreaFragment
import yetzio.yetcalc.views.fragments.DataFragment
import yetzio.yetcalc.views.fragments.EnergyFragment
import yetzio.yetcalc.views.fragments.IngredientsFragment
import yetzio.yetcalc.views.fragments.LengthFragment
import yetzio.yetcalc.views.fragments.PowerFragment
import yetzio.yetcalc.views.fragments.PressureFragment
import yetzio.yetcalc.views.fragments.SpeedFragment
import yetzio.yetcalc.views.fragments.TemperatureFragment
import yetzio.yetcalc.views.fragments.TimeFragment
import yetzio.yetcalc.views.fragments.UnitFragment
import yetzio.yetcalc.views.fragments.VolumeFragment
import yetzio.yetcalc.views.fragments.WeightFragment
import kotlin.properties.Delegates

class UnitConvActivity : CalcBaseActivity() {
    var recentTab by Delegates.notNull<Boolean>()
    lateinit var lastTab: UnitConvRecentTab
    lateinit var mViewModel: UnitConvViewModel
    private lateinit var groupDropdown: AutoCompleteTextView
    private lateinit var groupDropdownContainer: TextInputLayout
    private lateinit var settingsLauncher: ActivityResultLauncher<Intent>
    private lateinit var settingsBt: MaterialButton
    private var orderChanged: Boolean = false
    private var currentTabId: Int = R.id.lengthChip
    private val enabledGroups = mutableListOf<UnitGroup>()

    override fun onCreate(savedInstanceState: Bundle?) {
        currentView = CalcView.CONVERTER
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_unit_conv)

        modeSelector = findViewById(R.id.modeselector)
        setupModeSelector()
        mViewModel = ViewModelProvider(this)[UnitConvViewModel::class.java]

        settingsLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            orderChanged = preferences.getBoolean(SharedPrefs.UNITGROUPPREF, false)
            if (orderChanged) {
                editor.putBoolean(SharedPrefs.UNITGROUPPREF, false)
                recreate()
            }
        }
        settingsBt = findViewById(R.id.settingsButton)
        settingsBt.setOnClickListener { launchSettings() }

        recentTab = preferences.getBoolean(SharedPrefs.SAVE_RECENT_TABKEY, true)
        lastTab = UnitConvRecentTab(preferences.getInt(SharedPrefs.RECENT_TAB_VALUEKEY, 0))
        groupDropdown = findViewById(R.id.unitGroupDropdownField)
        groupDropdownContainer = findViewById(R.id.unitGroupDropdownContainer)

        loadUnitGroups()
        setupGroupDropdown()

        findViewById<MaterialButton>(R.id.globalUnitSearchButton).setOnClickListener {
            showGlobalUnitPicker(this) { selection ->
                when (selection) {
                    is GlobalUnitSelection.UnitItem -> {
                        selectGroup(chipIdForType(selection.type))
                        (supportFragmentManager.findFragmentById(R.id.unitFragmentContainer) as? UnitFragment)
                            ?.selectFirstUnit(selection.id)
                    }
                    is GlobalUnitSelection.IngredientItem -> {
                        selectGroup(R.id.ingredientsChip)
                        (supportFragmentManager.findFragmentById(R.id.unitFragmentContainer) as? IngredientsFragment)
                            ?.selectIngredient(selection.id)
                    }
                }
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val intent = Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            }
        })
    }

    private fun launchSettings() {
        settingsLauncher.launch(Intent(this, SettingsActivity::class.java))
    }

    private fun loadUnitGroups() {
        enabledGroups.clear()
        preferences.enabledUnitGroups().mapTo(enabledGroups) { UnitGroup(it, true) }
        if (enabledGroups.isEmpty()) enabledGroups += UnitGroup("Length", true)
    }

    private fun setupGroupDropdown() {
        groupDropdown.setAdapter(ModeSelectAdapter(this, enabledGroups.map { it.name to groupIconForName(it.name) }))
        groupDropdown.setOnClickListener { groupDropdown.showDropDown() }
        groupDropdown.setOnItemClickListener { _, _, position, _ ->
            getChipIdForGroup(enabledGroups[position].name)?.let(::selectGroup)
        }

        val savedGroup = lastTab.tabnum
        val initial = if (recentTab && enabledGroups.any { getChipIdForGroup(it.name) == savedGroup }) {
            savedGroup
        } else {
            getChipIdForGroup(enabledGroups.first().name) ?: R.id.lengthChip
        }
        selectGroup(initial)
    }

    private fun selectGroup(groupId: Int) {
        currentTabId = groupId
        val name = groupNameForChip(groupId)
        groupDropdown.setText(name, false)
        groupDropdownContainer.setStartIconDrawable(groupIconForName(name))
        groupDropdownContainer.setStartIconTintList(
            ColorStateList.valueOf(getThemeColor(R.attr.calcTextDefaultColor))
        )
        loadCheckedChip(groupId)
    }

    private fun groupIconForName(name: String): Int = when (name) {
        "Length" -> R.drawable.ic_straighten_24
        "Volume" -> R.drawable.ic_local_drink_24
        "Area" -> R.drawable.ic_area_chart_24
        "Weight/Mass" -> R.drawable.ic_monitor_weight_24
        "Ingredients" -> R.drawable.ic_ingredients_24
        "Temperature" -> R.drawable.ic_thermostat_24
        "Speed" -> R.drawable.ic_speed_24
        "Power" -> R.drawable.ic_bolt_24
        "Energy" -> R.drawable.ic_energy_24
        "Pressure" -> R.drawable.ic_pressure_24
        "Time" -> R.drawable.ic_time_24
        "Angle" -> R.drawable.math_compass
        "Data" -> R.drawable.ic_text_snippet_24
        else -> R.drawable.ic_baseline_calculate_24
    }

    private fun saveTabPrefs() {
        editor.putInt(SharedPrefs.RECENT_TAB_VALUEKEY, currentTabId).apply()
    }

    private fun loadCheckedChip(checkedId: Int) {
        val fragment = when (checkedId) {
            R.id.lengthChip -> LengthFragment()
            R.id.volChip -> VolumeFragment()
            R.id.areaChip -> AreaFragment()
            R.id.wmChip -> WeightFragment()
            R.id.ingredientsChip -> IngredientsFragment()
            R.id.tempChip -> TemperatureFragment()
            R.id.speedChip -> SpeedFragment()
            R.id.powerChip -> PowerFragment()
            R.id.energyChip -> EnergyFragment()
            R.id.pressureChip -> PressureFragment()
            R.id.timeChip -> TimeFragment()
            R.id.angleChip -> AngleFragment()
            R.id.dataChip -> DataFragment()
            else -> LengthFragment()
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.unitFragmentContainer, fragment)
            .commitNow()
    }

    private fun getChipIdForGroup(groupName: String): Int? = when (groupName) {
        "Length" -> R.id.lengthChip
        "Volume" -> R.id.volChip
        "Area" -> R.id.areaChip
        "Weight/Mass" -> R.id.wmChip
        "Ingredients" -> R.id.ingredientsChip
        "Temperature" -> R.id.tempChip
        "Speed" -> R.id.speedChip
        "Power" -> R.id.powerChip
        "Energy" -> R.id.energyChip
        "Pressure" -> R.id.pressureChip
        "Time" -> R.id.timeChip
        "Angle" -> R.id.angleChip
        "Data" -> R.id.dataChip
        else -> null
    }

    private fun groupNameForChip(id: Int): String = when (id) {
        R.id.lengthChip -> "Length"
        R.id.volChip -> "Volume"
        R.id.areaChip -> "Area"
        R.id.wmChip -> "Weight/Mass"
        R.id.ingredientsChip -> "Ingredients"
        R.id.tempChip -> "Temperature"
        R.id.speedChip -> "Speed"
        R.id.powerChip -> "Power"
        R.id.energyChip -> "Energy"
        R.id.pressureChip -> "Pressure"
        R.id.timeChip -> "Time"
        R.id.angleChip -> "Angle"
        R.id.dataChip -> "Data"
        else -> "Length"
    }

    private fun chipIdForType(type: UnitType): Int = when (type) {
        UnitType.LENGTH -> R.id.lengthChip
        UnitType.VOLUME -> R.id.volChip
        UnitType.AREA -> R.id.areaChip
        UnitType.WEIGHT -> R.id.wmChip
        UnitType.TEMPERATURE -> R.id.tempChip
        UnitType.SPEED -> R.id.speedChip
        UnitType.POWER -> R.id.powerChip
        UnitType.ENERGY -> R.id.energyChip
        UnitType.PRESSURE -> R.id.pressureChip
        UnitType.TIME -> R.id.timeChip
        UnitType.ANGLE -> R.id.angleChip
        UnitType.DATA -> R.id.dataChip
    }

    fun refreshCurrentFragment() {
        supportFragmentManager.findFragmentById(R.id.unitFragmentContainer)?.let {
            supportFragmentManager.beginTransaction().detach(it).commitNow()
            supportFragmentManager.beginTransaction().attach(it).commit()
        }
    }

    override fun onPause() {
        saveTabPrefs()
        super.onPause()
    }

    override fun onStop() {
        saveTabPrefs()
        super.onStop()
    }

    override fun onDestroy() {
        saveTabPrefs()
        super.onDestroy()
    }
}
