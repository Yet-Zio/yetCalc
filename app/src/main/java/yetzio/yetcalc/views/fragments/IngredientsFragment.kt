package yetzio.yetcalc.views.fragments

import android.content.SharedPreferences
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AutoCompleteTextView
import androidx.core.content.edit
import androidx.core.view.isInvisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textview.MaterialTextView
import yetzio.yetcalc.R
import yetzio.yetcalc.component.INGREDIENTS
import yetzio.yetcalc.component.NamedUnit
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.parseDensities
import yetzio.yetcalc.component.unitsOf
import yetzio.yetcalc.component.volumeToWeight
import yetzio.yetcalc.component.weightToVolume
import yetzio.yetcalc.component.writeDensities
import yetzio.yetcalc.dialogs.showIngredientPicker
import yetzio.yetcalc.dialogs.showUnitPicker
import yetzio.yetcalc.enums.UnitType
import yetzio.yetcalc.models.UnitConvViewModel
import yetzio.yetcalc.utils.copyToClipboard
import yetzio.yetcalc.views.UnitConvActivity
import yetzio.yetcalc.widget.CalcText

// Positions of cups and grams
private const val DEFAULT_VOLUME = 7
private const val DEFAULT_WEIGHT = 8
private const val DEFAULT_INGREDIENT = 10

/** Converts between the volume and the weight of an ingredient. */
class IngredientsFragment : Fragment() {

    private lateinit var viewModel: UnitConvViewModel
    private lateinit var preferences: SharedPreferences

    private lateinit var volumeText: CalcText
    private lateinit var weightText: CalcText
    private lateinit var densityText: CalcText
    private lateinit var resetButton: MaterialButton

    private var ingredient = DEFAULT_INGREDIENT
    private lateinit var volume: NamedUnit
    private lateinit var weight: NamedUnit

    // Changes made by the app are not typed
    private var updating = true

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_ingredients, container, false)
        val activity = requireActivity() as UnitConvActivity
        viewModel = activity.mViewModel
        preferences = activity.preferences
        updating = true

        volumeText = view.findViewById(R.id.volumeField)
        weightText = view.findViewById(R.id.weightField)
        densityText = view.findViewById(R.id.densityField)
        resetButton = view.findViewById(R.id.resetDensity)

        val remember = preferences.getBoolean(SharedPrefs.SAVE_RECENT_UNITKEY, true)
        ingredient = (if (remember) preferences.getInt(SharedPrefs.INGREDIENT, DEFAULT_INGREDIENT) else DEFAULT_INGREDIENT)
            .takeIf { it in INGREDIENTS.indices } ?: DEFAULT_INGREDIENT
        volume = findUnit(UnitType.VOLUME, if (remember) preferences.getInt(SharedPrefs.INGREDIENT_VOLUME, DEFAULT_VOLUME) else DEFAULT_VOLUME)
        weight = findUnit(UnitType.WEIGHT, if (remember) preferences.getInt(SharedPrefs.INGREDIENT_WEIGHT, DEFAULT_WEIGHT) else DEFAULT_WEIGHT)

        view.findViewById<View>(R.id.ingredientCard).setOnClickListener {
            showIngredientPicker(requireContext(), densities()) { position ->
                ingredient = position
                preferences.edit { putInt(SharedPrefs.INGREDIENT, position) }
                showIngredient()
                convert()
            }
        }

        setupAmount(volumeText, view.findViewById(R.id.volumeFieldContainer), false)
        setupAmount(weightText, view.findViewById(R.id.weightFieldContainer), true)
        setupUnit(view.findViewById(R.id.volumeUnit), view.findViewById(R.id.volumeUnitField), UnitType.VOLUME)
        setupUnit(view.findViewById(R.id.weightUnit), view.findViewById(R.id.weightUnitField), UnitType.WEIGHT)

        densityText.doAfterTextChanged {
            if (!updating) {
                val typed = it.toString().trim()
                saveDensity(typed.takeIf { typed != INGREDIENTS[ingredient].density })
                convert()
            }
        }
        resetButton.setOnClickListener {
            saveDensity(null)
            showIngredient()
            convert()
        }
        return view
    }

    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        updating = true
        val (text, isWeight) = viewModel.typedIngredient
        (if (isWeight) weightText else volumeText).setText(text)
        showIngredient()
        convert()
    }

    /** Selects an ingredient directly from the converter-wide search. */
    fun selectIngredient(id: Int) {
        if (id !in INGREDIENTS.indices || !this::preferences.isInitialized) return
        ingredient = id
        preferences.edit { putInt(SharedPrefs.INGREDIENT, id) }
        showIngredient()
        convert()
    }

    private fun findUnit(type: UnitType, id: Int): NamedUnit {
        val units = requireContext().unitsOf(type)
        val default = if (type == UnitType.VOLUME) DEFAULT_VOLUME else DEFAULT_WEIGHT
        return units.find { it.id == id } ?: units[default]
    }

    private fun densities() = parseDensities(preferences.getString(SharedPrefs.INGREDIENT_DENSITIES, "").orEmpty())

    /** Wrong input is not saved, and null brings back the usual density. */
    private fun saveDensity(density: String?) {
        val changed = if (density == null) densities() - ingredient else densities() + (ingredient to density)
        // Leaves out what can't be used
        val text = writeDensities(parseDensities(writeDensities(changed)))
        preferences.edit { putString(SharedPrefs.INGREDIENT_DENSITIES, text) }
        resetButton.isInvisible = density == null
    }

    private fun showIngredient() {
        val view = view ?: return
        val changed = densities()[ingredient]

        val icon = view.findViewById<MaterialTextView>(R.id.ingredientIcon)
        val name = resources.getStringArray(R.array.ingredients)[ingredient]
        icon.text = INGREDIENTS[ingredient].icon.takeIf { icon.paint.hasGlyph(it) } ?: name.take(1)
        view.findViewById<MaterialTextView>(R.id.ingredientName).text = name

        updating = true
        densityText.setText(changed ?: INGREDIENTS[ingredient].density)
        updating = false
        resetButton.isInvisible = changed == null
    }

    private fun setupAmount(field: CalcText, container: TextInputLayout, isWeight: Boolean) {
        container.setStartIconOnClickListener {
            context?.applicationContext?.copyToClipboard(field.text.toString())
        }
        field.doAfterTextChanged {
            if (!updating) {
                viewModel.typedIngredient = Pair(field.text.toString(), isWeight)
                convert()
            }
        }
    }

    private fun setupUnit(container: TextInputLayout, field: AutoCompleteTextView, type: UnitType) {
        val isVolume = type == UnitType.VOLUME
        val key = if (isVolume) SharedPrefs.INGREDIENT_VOLUME else SharedPrefs.INGREDIENT_WEIGHT

        fun select(id: Int) {
            val unit = findUnit(type, id)
            if (isVolume) volume = unit else weight = unit
            preferences.edit { putInt(key, unit.id) }
            field.setText(unit.name)
            convert()
        }

        val pick = View.OnClickListener {
            val reload = { select(if (isVolume) volume.id else weight.id) }
            showUnitPicker(requireContext(), type, reload) { select(it.toInt()) }
        }
        container.setEndIconOnClickListener(pick)
        field.setOnClickListener(pick)
        field.setText((if (isVolume) volume else weight).name)
    }

    private fun convert() {
        if (updating) return

        val density = densityText.text.toString().trim()
        updating = true
        if (viewModel.typedIngredient.second) {
            volumeText.setText(weightToVolume(weightText.text.toString(), weight.unit, volume.unit, density))
        } else {
            weightText.setText(volumeToWeight(volumeText.text.toString(), volume.unit, weight.unit, density))
        }
        updating = false
    }
}
