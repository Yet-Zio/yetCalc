package yetzio.yetcalc.widget

import android.content.Context
import android.util.AttributeSet
import androidx.core.content.edit
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.google.android.material.slider.Slider
import com.google.android.material.textview.MaterialTextView
import yetzio.yetcalc.R
import yetzio.yetcalc.component.DIGIT_CHOICES
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.component.readDigits
import yetzio.yetcalc.engine.BigMath
import java.math.MathContext

class PrecisionPreference(context: Context, attrs: AttributeSet) : Preference(context, attrs) {

    private lateinit var precisionExampleText: MaterialTextView
    private lateinit var precisionSlider: Slider
    private lateinit var selectedPrecisionText: MaterialTextView

    private val sharedPrefs = context.getDefSharedPrefs()

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)

        precisionExampleText = holder.findViewById(R.id.precisonExampleText) as MaterialTextView
        precisionSlider = holder.findViewById(R.id.precisionSlider) as Slider
        selectedPrecisionText = holder.findViewById(R.id.selectedPrecisionText) as MaterialTextView

        val current = readDigits(sharedPrefs.getString(SharedPrefs.PRECKEY, null))
        show(current)
        precisionSlider.clearOnChangeListeners()
        precisionSlider.value = DIGIT_CHOICES.indexOf(current).toFloat()

        precisionSlider.addOnChangeListener { _, value, _ ->
            val digits = DIGIT_CHOICES[value.toInt()]
            show(digits)
            sharedPrefs.edit { putString(SharedPrefs.PRECKEY, digits.toString()) }
        }
    }

    // Pi shows best what the setting does
    private fun show(digits: Int) {
        selectedPrecisionText.text = context.resources.getQuantityString(R.plurals.precision_digits, digits, digits)
        precisionExampleText.text = BigMath(digits + 5).pi.round(MathContext(digits)).toPlainString()
    }
}
