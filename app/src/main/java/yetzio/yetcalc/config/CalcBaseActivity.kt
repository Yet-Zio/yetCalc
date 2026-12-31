package yetzio.yetcalc.config

import android.app.Application
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.os.Bundle
import android.widget.AutoCompleteTextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.color.DynamicColors
import com.google.android.material.textfield.TextInputLayout
import com.pranavpandey.android.dynamic.toasts.DynamicToast
import yetzio.yetcalc.views.CalculatorActivity
import yetzio.yetcalc.R
import yetzio.yetcalc.adapters.ModeSelectAdapter
import yetzio.yetcalc.component.Calculator
import yetzio.yetcalc.component.History
import yetzio.yetcalc.component.ProgrammerCalculator
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.extraTheme
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.extension.ActiveExtensions
import yetzio.yetcalc.extension.ExtensionStore
import yetzio.yetcalc.extension.extensionIcon
import yetzio.yetcalc.models.HistoryViewModel
import yetzio.yetcalc.utils.getThemeColor
import yetzio.yetcalc.views.DateCalcActivity
import yetzio.yetcalc.views.GraphActivity
import yetzio.yetcalc.views.ProgramCalcActivity
import yetzio.yetcalc.views.ToolsActivity
import yetzio.yetcalc.views.UnitConvActivity
import kotlin.properties.Delegates
import android.util.TypedValue
import android.widget.TextView
import androidx.core.view.updateLayoutParams
import androidx.core.widget.TextViewCompat
import yetzio.yetcalc.widget.CalcText
import kotlin.math.min

// The line height of the font, with room for accents and brackets
private const val LINE_HEIGHT = 1.4f

open class CalcBaseActivity : AppCompatActivity() {
    lateinit var theme: String
    lateinit var currentMatYouStyle: String
    var abyssEncounter by Delegates.notNull<Boolean>()
    lateinit var preferences: SharedPreferences
    lateinit var editor: SharedPreferences.Editor

    var dark = false
    var light = false

    val Calc = Calculator()
    val PGCalc = ProgrammerCalculator()
    val PGHistory = History("pghistory.json")
    lateinit var historyViewModel: HistoryViewModel

    lateinit var modeSelector: TextInputLayout
    var currentView: CalcView = CalcView.CALCULATOR

    override fun onCreate(savedInstanceState: Bundle?) {
        Calc.m_history.ctx = applicationContext
        historyViewModel = HistoryViewModel.getInstance()
        Calc.m_history.histViewModel = historyViewModel
        PGHistory.ctx = applicationContext
        PGHistory.histViewModel = HistoryViewModel.programmer

        preferences = getDefSharedPrefs()
        editor = preferences.edit()

        theme = preferences.getString(SharedPrefs.THEMEKEY, getString(R.string.system_theme)).toString()
        abyssEncounter = preferences.getBoolean(SharedPrefs.ABYSSENCOUNTEREDKEY, false)
        currentMatYouStyle = preferences.getString(SharedPrefs.CURRENTMATSTYLEKEY, SharedPrefs.YOUSTYLE1).toString()

        when (theme) {
            getString(R.string.system_theme) -> {
                val nightModeFlags: Int = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                when (nightModeFlags) {
                    Configuration.UI_MODE_NIGHT_YES -> {
                        dark = true
                        light = false
                        setTheme(R.style.Theme_YetCalc_Night)
                    }
                    Configuration.UI_MODE_NIGHT_NO -> {
                        dark = false
                        light = true
                        setTheme(R.style.Theme_YetCalc)
                    }
                    Configuration.UI_MODE_NIGHT_UNDEFINED -> {
                        dark = true
                        light = false
                        setTheme(R.style.Theme_YetCalc_Night)
                    }
                }
            }
            getString(R.string.dark_theme) -> {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
                dark = true
                light = false
                setTheme(R.style.Theme_YetCalc_Night)
            }
            getString(R.string.abyss_theme) -> {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
                dark = true
                light = false
                setTheme(R.style.AbyssTheme)

                if(!abyssEncounter){
                    val abyssMessage = getString(R.string.messageFromAbyss)
                    DynamicToast.make(this, abyssMessage, ContextCompat.getDrawable(this, R.drawable.evil), getThemeColor(R.attr.calcTextDefaultColor), getThemeColor(R.attr.calcBackgroundDefault), Toast.LENGTH_LONG).show()
                    DynamicToast.make(this, abyssMessage, ContextCompat.getDrawable(this, R.drawable.evil), getThemeColor(R.attr.calcTextDefaultColor), getThemeColor(R.attr.calcBackgroundDefault), Toast.LENGTH_LONG).show()

                    with(editor) {
                        putBoolean(SharedPrefs.ABYSSENCOUNTEREDKEY, true)
                        apply()
                    }
                }
            }
            getString(R.string.light_theme) -> {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
                dark = false
                light = true
                setTheme(R.style.Theme_YetCalc)
            }
            getString(R.string.materialyou_theme) -> {
                val isDynamicColorEnabled = DynamicColors.isDynamicColorAvailable()
                if (isDynamicColorEnabled) {
                    when(currentMatYouStyle){
                        SharedPrefs.YOUSTYLE1 -> {
                            setTheme(R.style.MaterialYouTheme)
                        }
                        SharedPrefs.YOUSTYLE2 -> {
                            setTheme(R.style.YouStyle2)
                        }
                        SharedPrefs.YOUSTYLE3 -> {
                            setTheme(R.style.YouStyle3)
                        }
                        SharedPrefs.YOUSTYLE4 -> {
                            setTheme(R.style.YouStyle4)
                        }
                    }
                    DynamicColors.applyToActivitiesIfAvailable(applicationContext as Application)
                } else {
                    setTheme(R.style.Theme_YetCalc_Night)
                }
            }
            SharedPrefs.FESTIVE_THEME, SharedPrefs.CUSTOM_THEME -> {
                // A theme that is missing, for example after loading a backup, falls back to dark
                val extra = extraTheme()
                AppCompatDelegate.setDefaultNightMode(extra?.nightMode ?: AppCompatDelegate.MODE_NIGHT_YES)
                dark = extra?.isDark ?: true
                light = !dark
                if (extra != null) extra.applyTo(this) else setTheme(R.style.Theme_YetCalc_Night)
            }
            else -> {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
                dark = true
                light = false
                setTheme(R.style.Theme_YetCalc_Night)
            }
        }

        super.onCreate(savedInstanceState)

        // Let content extend into system windows (status and navigation bars)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Automatically apply insets to the root view of the activity
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content)) { view, insets ->
            val systemBarsInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, systemBarsInsets.top, 0, systemBarsInsets.bottom) // Adjust padding
            insets
        }
    }

    // The heights follow from the text size, so large system fonts are not cut off
    protected fun setupDisplay(expression: CalcText, result: TextView){
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val sizeKey = if(currentView == CalcView.PROGRAMMER) SharedPrefs.TEXTSIZEPGKEY else SharedPrefs.TEXTSIZEKEY
        val factor = when(getDefSharedPrefs().getString(sizeKey, "normal")){
            "small" -> 0.75f
            "large" -> 1.3f
            else -> 1f
        }
        val metrics = resources.displayMetrics
        fun sizeOf(sp: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp * factor, metrics)

        // Landscape tablets have more height than phones
        val space = if(isLandscape) (resources.configuration.screenHeightDp / 400f).coerceIn(1f, 1.6f) else 1f
        val expressionSize = min(sizeOf(if(isLandscape) 28f * space else 52f), metrics.heightPixels * 0.085f)
        val resultSize = min(sizeOf(if(isLandscape) 16f * space else 18f), metrics.heightPixels * 0.045f)

        expression.setPadding(expression.paddingLeft, 0, expression.paddingRight, 0)
        expression.updateLayoutParams { height = (expressionSize * LINE_HEIGHT).toInt() }
        expression.maxTextSize = expressionSize

        result.maxLines = 1
        result.updateLayoutParams { height = (resultSize * LINE_HEIGHT).toInt() }
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
            result, (resultSize * 0.5f).toInt(), resultSize.toInt(), 1, TypedValue.COMPLEX_UNIT_PX
        )
    }

    private class Mode(val view: CalcView, val name: Int, val icon: Int, val activity: Class<out CalcBaseActivity>)

    private val modes = listOf(
        Mode(CalcView.CALCULATOR, R.string.calculator, R.drawable.ic_baseline_calculate_24, CalculatorActivity::class.java),
        Mode(CalcView.CONVERTER, R.string.converter, R.drawable.ic_baseline_cyclone_24, UnitConvActivity::class.java),
        Mode(CalcView.PROGRAMMER, R.string.programmer, R.drawable.ic_baseline_code_24, ProgramCalcActivity::class.java),
        Mode(CalcView.DATE, R.string.date_mode, R.drawable.ic_date_24, DateCalcActivity::class.java),
        Mode(CalcView.GRAPH, R.string.graph_mode, R.drawable.ic_graph_24, GraphActivity::class.java),
        Mode(CalcView.TOOLS, R.string.tools_mode, R.drawable.ic_tools_24, ToolsActivity::class.java)
    )

    /** The mode of an extension that is open, if it is one. */
    protected var currentExtensionMode: String? = null

    private class ModeChoice(val name: String, val icon: Int, val isCurrent: Boolean, val intent: Intent)

    /** The extensions that the list of modes was made with. */
    private var listedExtensions: ActiveExtensions? = null

    override fun onResume() {
        super.onResume()
        // Extensions can be added, removed and turned off in the settings
        if (listedExtensions != null && listedExtensions !== ExtensionStore.get(this)) setupModeSelector()
    }

    fun setupModeSelector(){
        listedExtensions = ExtensionStore.get(this)
        val choices = modes.map {
            ModeChoice(getString(it.name), it.icon, it.view == currentView && currentExtensionMode == null, Intent(applicationContext, it.activity))
        } + ExtensionStore.get(this).modes.map {
            val intent = Intent(applicationContext, ToolsActivity::class.java).putExtra(ToolsActivity.EXTENSION_MODE, it.id)
            ModeChoice(it.name, extensionIcon(it.icon), it.id == currentExtensionMode, intent)
        }
        val current = choices.first { it.isCurrent }
        val others = choices - current

        val adapter = ModeSelectAdapter(this, others.map { Pair(it.name, it.icon) })
        val modeTV = (modeSelector.editText as? AutoCompleteTextView)

        modeTV?.setAdapter(adapter)
        modeTV?.setText(current.name, false)
        modeSelector.setStartIconDrawable(current.icon)

        val colorStateList = ColorStateList.valueOf(getThemeColor(R.attr.calcTextDefaultColor))
        modeSelector.setStartIconTintList(colorStateList)

        modeTV?.setOnItemClickListener { _, _, position, _ ->
            val selected = others[position]

            // This screen can be seen again with the back gesture, so it keeps its own name
            modeTV.setText(current.name, false)
            startActivity(selected.intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
        }
    }
}
