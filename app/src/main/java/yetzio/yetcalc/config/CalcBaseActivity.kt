package yetzio.yetcalc.config

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.util.TypedValue
import android.widget.AutoCompleteTextView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.widget.TextViewCompat
import com.google.android.material.textfield.TextInputLayout
import yetzio.yetcalc.R
import yetzio.yetcalc.adapters.ModeSelectAdapter
import yetzio.yetcalc.component.Calculator
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.models.HistoryViewModel
import yetzio.yetcalc.views.CalculatorActivity
import yetzio.yetcalc.views.DateCalcActivity
import yetzio.yetcalc.views.UnitConvActivity
import yetzio.yetcalc.utils.getThemeColor
import yetzio.yetcalc.widget.CalcText
import kotlin.math.min

private const val LINE_HEIGHT = 1.4f

open class CalcBaseActivity : AppCompatActivity() {
    val Calc = Calculator()
    val preferences: SharedPreferences by lazy { getDefSharedPrefs() }
    val editor: SharedPreferences.Editor by lazy { preferences.edit() }
    lateinit var historyViewModel: HistoryViewModel
    lateinit var modeSelector: TextInputLayout
    var currentView: CalcView = CalcView.CALCULATOR

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        setTheme(R.style.Theme_YetCalc)

        Calc.m_history.ctx = applicationContext
        historyViewModel = HistoryViewModel.getInstance()
        Calc.m_history.histViewModel = historyViewModel

        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content)) { view, insets ->
            val systemBarsInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, systemBarsInsets.top, 0, systemBarsInsets.bottom)
            insets
        }
    }

    /** Keeps the expression and result readable on small screens and with large system fonts. */
    protected fun setupDisplay(expression: CalcText, result: TextView) {
        val isLandscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val factor = when (getDefTextSize()) {
            "small" -> 0.75f
            "large" -> 1.3f
            else -> 1f
        }
        val metrics = resources.displayMetrics
        fun sizeOf(sp: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp * factor, metrics)
        val space = if (isLandscape) (resources.configuration.screenHeightDp / 400f).coerceIn(1f, 1.6f) else 1f
        val expressionSize = min(sizeOf(if (isLandscape) 28f * space else 52f), metrics.heightPixels * 0.085f)
        val resultSize = min(sizeOf(if (isLandscape) 16f * space else 18f), metrics.heightPixels * 0.045f)

        expression.setPadding(expression.paddingLeft, 0, expression.paddingRight, 0)
        expression.updateLayoutParams { height = (expressionSize * LINE_HEIGHT).toInt() }
        expression.maxTextSize = expressionSize
        result.maxLines = 1
        result.updateLayoutParams { height = (resultSize * LINE_HEIGHT).toInt() }
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
            result, (resultSize * 0.5f).toInt(), resultSize.toInt(), 1, TypedValue.COMPLEX_UNIT_PX
        )
    }

    private fun getDefTextSize(): String =
        getSharedPreferences("CalcPrefs", MODE_PRIVATE).getString("textsizekey", "normal").orEmpty()

    private class Mode(val view: CalcView, val name: Int, val icon: Int, val activity: Class<out CalcBaseActivity>)

    private val modes = listOf(
        Mode(CalcView.CALCULATOR, R.string.calculator, R.drawable.ic_baseline_calculate_24, CalculatorActivity::class.java),
        Mode(CalcView.CONVERTER, R.string.converter, R.drawable.ic_baseline_cyclone_24, UnitConvActivity::class.java),
        Mode(CalcView.DATE, R.string.date_mode, R.drawable.ic_date_24, DateCalcActivity::class.java)
    )

    fun setupModeSelector() {
        val current = modes.first { it.view == currentView }
        val others = modes.filter { it.view != currentView }
        val adapter = ModeSelectAdapter(this, others.map { Pair(getString(it.name), it.icon) })
        val modeTV = modeSelector.editText as? AutoCompleteTextView
        modeTV?.setAdapter(adapter)
        modeTV?.setText(getString(current.name), false)
        modeSelector.setStartIconDrawable(current.icon)
        modeSelector.setStartIconTintList(android.content.res.ColorStateList.valueOf(getThemeColor(R.attr.calcTextDefaultColor)))

        modeTV?.setOnItemClickListener { _, _, position, _ ->
            val selected = others[position]
            modeTV.setText(getString(selected.name), false)
            modeSelector.setStartIconDrawable(selected.icon)
            startActivity(Intent(applicationContext, selected.activity).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
        }
    }
}
