package yetzio.yetcalc.widget

import android.content.Context
import android.util.AttributeSet
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.google.android.material.slider.Slider
import com.google.android.material.textview.MaterialTextView
import yetzio.yetcalc.R
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.getDefSharedPrefs
import java.util.Locale

class PrecisionPreference(context: Context, attrs: AttributeSet) : Preference(context, attrs) {
    private val sharedPrefs = context.getDefSharedPrefs()

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val example = holder.findViewById(R.id.precisonExampleText) as MaterialTextView
        val slider = holder.findViewById(R.id.precisionSlider) as Slider
        val selected = holder.findViewById(R.id.selectedPrecisionText) as MaterialTextView
        val saved = sharedPrefs.getInt(SharedPrefs.DISPLAY_PRECISION_KEY, 6).coerceIn(3, 15)

        slider.valueFrom = 3f
        slider.valueTo = 15f
        slider.stepSize = 1f
        slider.value = saved.toFloat()

        fun show(places: Int) {
            selected.text = context.getString(R.string.precision_decimal_places, places)
            example.text = context.getString(
                R.string.precision_example,
                String.format(Locale.US, "%." + places + "f", Math.PI)
            )
        }
        show(saved)
        slider.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                val places = value.toInt().coerceIn(3, 15)
                sharedPrefs.edit().putInt(SharedPrefs.DISPLAY_PRECISION_KEY, places).apply()
                show(places)
            }
        }
    }
}
