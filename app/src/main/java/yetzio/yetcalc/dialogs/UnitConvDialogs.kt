package yetzio.yetcalc.dialogs

import android.content.Context
import android.content.DialogInterface
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textview.MaterialTextView
import yetzio.yetcalc.R
import yetzio.yetcalc.adapters.PickerItem
import yetzio.yetcalc.adapters.UnitPickerAdapter
import yetzio.yetcalc.adapters.UnitPinAdapter
import yetzio.yetcalc.component.City
import yetzio.yetcalc.component.CustomUnit
import yetzio.yetcalc.component.INGREDIENTS
import yetzio.yetcalc.component.LinearUnit
import yetzio.yetcalc.component.UNITS
import yetzio.yetcalc.component.convertUnit
import yetzio.yetcalc.component.deleteCustomUnit
import yetzio.yetcalc.component.getPins
import yetzio.yetcalc.component.newCustomUnitId
import yetzio.yetcalc.component.saveCustomUnit
import yetzio.yetcalc.component.savePins
import yetzio.yetcalc.component.unitsOf
import yetzio.yetcalc.component.withKey
import yetzio.yetcalc.component.countryFlag
import yetzio.yetcalc.enums.UnitType
import yetzio.yetcalc.utils.getThemeColor
import yetzio.yetcalc.utils.getUnitsList
import yetzio.yetcalc.widget.CalcText
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun pickerItems(context: Context, type: UnitType): List<PickerItem> {
    val units = context.unitsOf(type)
    // The user's own units are first, since they were added to be used
    return units.sortedBy { it.custom == null }.map { unit ->
        val subtitle = unit.custom?.let { context.getString(R.string.custom_unit_equals, "1", it.name, it.size, units[it.reference].name) }
        PickerItem(unit.id.toString(), unit.name, subtitle, custom = unit.custom)
    }
}

/**
 * Shows the units of [type] to pick one. [onPicked] gets the id of the selected unit, and
 * [onUnitsChanged] is called after a unit was edited or deleted.
 */
fun showUnitPicker(context: Context, type: UnitType, onUnitsChanged: () -> Unit = {}, onPicked: (String) -> Unit): AlertDialog {
    val view = LayoutInflater.from(context).inflate(R.layout.uc_dropsearchdialog, null)
    val searchField: CalcText = view.findViewById(R.id.unitSearchField)
    val searchContainer: TextInputLayout = view.findViewById(R.id.unitSearchFieldContainer)
    val pinList: RecyclerView = view.findViewById(R.id.unitPinsContainer)
    val unitList: RecyclerView = view.findViewById(R.id.unitsContainer)
    val emptyText: MaterialTextView = view.findViewById(R.id.noUnitsFound)
    val addButton: MaterialButton = view.findViewById(R.id.addUnitButton)

    val dialog = createPicker(context, view)

    var items = pickerItems(context, type)
    lateinit var refresh: () -> Unit

    fun pick(item: PickerItem) {
        dialog.dismiss()
        onPicked(item.key)
    }

    fun changePins(change: (List<String>) -> List<String>) {
        context.savePins(type, change(context.getPins(type)))
        refresh()
    }

    val pinAdapter = UnitPinAdapter(::pick) { item -> changePins { it - item.key } }
    val adapter = UnitPickerAdapter(::pick, { item -> changePins { (it + item.key).distinct() } }) { unit ->
        showCustomUnitDialog(context, type, unit) {
            onUnitsChanged()
            items = pickerItems(context, type)
            refresh()
        }
    }

    refresh = {
        val query = searchField.text.toString().trim()
        val found = items.filter { it.title.contains(query, true) || it.subtitle?.contains(query, true) == true }
        adapter.show(found)
        emptyText.isVisible = found.isEmpty()
        pinAdapter.show(context.getPins(type).mapNotNull { pin -> items.find { it.key == pin } })
    }

    unitList.layoutManager = LinearLayoutManager(context)
    unitList.adapter = adapter
    pinList.layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
    pinList.adapter = pinAdapter

    searchField.doAfterTextChanged { text ->
        refresh()
        unitList.scrollToPosition(0)
    }
    setupSearchIcon(searchField, searchContainer)

    addButton.setOnClickListener {
        showCustomUnitDialog(context, type, null) { unit ->
            // It was added to be used in the field the picker was opened for
            dialog.dismiss()
            onUnitsChanged()
            unit?.let { onPicked(it.id.toString()) }
        }
    }

    refresh()
    dialog.show()
    return dialog
}


/** Searches every unit group from one list, including user-defined units. */
sealed class GlobalUnitSelection {
    data class UnitItem(val type: UnitType, val id: Int) : GlobalUnitSelection()
    data class IngredientItem(val id: Int) : GlobalUnitSelection()
}

fun showGlobalUnitPicker(context: Context, onPicked: (GlobalUnitSelection) -> Unit) {
    val view = LayoutInflater.from(context).inflate(R.layout.uc_dropsearchdialog, null)
    val searchField: CalcText = view.findViewById(R.id.unitSearchField)
    val searchContainer: TextInputLayout = view.findViewById(R.id.unitSearchFieldContainer)
    val pinList: RecyclerView = view.findViewById(R.id.unitPinsContainer)
    val unitList: RecyclerView = view.findViewById(R.id.unitsContainer)
    val emptyText: MaterialTextView = view.findViewById(R.id.noUnitsFound)
    val addButton: MaterialButton = view.findViewById(R.id.addUnitButton)

    pinList.isVisible = false
    addButton.isVisible = false
    emptyText.setText(R.string.no_units_found)

    fun groupName(type: UnitType) = when (type) {
        UnitType.LENGTH -> "Length"
        UnitType.VOLUME -> "Volume"
        UnitType.AREA -> "Area"
        UnitType.WEIGHT -> "Weight/Mass"
        UnitType.TEMPERATURE -> "Temperature"
        UnitType.SPEED -> "Speed"
        UnitType.POWER -> "Power"
        UnitType.ENERGY -> "Energy"
        UnitType.PRESSURE -> "Pressure"
        UnitType.TIME -> "Time"
        UnitType.ANGLE -> "Angle"
        UnitType.DATA -> "Data"
    }

    val unitItems = UnitType.values().flatMap { type ->
        context.unitsOf(type).map { unit ->
            PickerItem("${type.name}:${unit.id}", unit.name, groupName(type))
        }
    }
    val ingredientItems = context.resources.getStringArray(R.array.ingredients).mapIndexed { index, name ->
        PickerItem("INGREDIENT:$index", name, "Ingredients")
    }
    val items = (unitItems + ingredientItems)
        .sortedWith(compareBy<PickerItem> { it.subtitle.orEmpty() }.thenBy { it.title.lowercase(Locale.getDefault()) })

    val dialog = createPicker(context, view)
    val adapter = UnitPickerAdapter({ item ->
        val parts = item.key.split(':', limit = 2)
        val id = parts.getOrNull(1)?.toIntOrNull() ?: return@UnitPickerAdapter
        dialog.dismiss()
        if (parts[0] == "INGREDIENT") {
            onPicked(GlobalUnitSelection.IngredientItem(id))
        } else {
            onPicked(GlobalUnitSelection.UnitItem(UnitType.valueOf(parts[0]), id))
        }
    })

    fun refresh(query: String = searchField.text.toString()) {
        val term = query.trim()
        val found = items.filter {
            term.isEmpty() || it.title.contains(term, true) || it.subtitle?.contains(term, true) == true
        }
        adapter.show(found)
        emptyText.isVisible = found.isEmpty()
    }

    unitList.layoutManager = LinearLayoutManager(context)
    unitList.adapter = adapter
    searchField.doAfterTextChanged { refresh(it?.toString().orEmpty()) }
    setupSearchIcon(searchField, searchContainer)
    refresh()
    dialog.show()
}

private fun createPicker(context: Context, view: View) = MaterialAlertDialogBuilder(context, R.style.UnitConvDialogTheme)
    .setView(view)
    .setBackgroundInsetStart(24)
    .setBackgroundInsetEnd(24)
    .setBackgroundInsetTop(32)
    .setBackgroundInsetBottom(32)
    .create()

/** The icon clears the text while something is typed. */
private fun setupSearchIcon(field: CalcText, container: TextInputLayout) = field.doAfterTextChanged { text ->
    if (text.isNullOrEmpty()) {
        container.setStartIconDrawable(R.drawable.uc_search)
        container.setStartIconOnClickListener(null)
    } else {
        container.setStartIconDrawable(R.drawable.uc_back)
        container.setStartIconOnClickListener { field.setText("") }
    }
}

/** Shows the ingredients to pick one, with the [densities] changed by the user. */
fun showIngredientPicker(context: Context, densities: Map<Int, String>, onPicked: (Int) -> Unit) {
    val view = LayoutInflater.from(context).inflate(R.layout.uc_dropsearchdialog, null)
    val searchField: CalcText = view.findViewById(R.id.unitSearchField)
    val list: RecyclerView = view.findViewById(R.id.unitsContainer)
    view.findViewById<View>(R.id.unitPinsContainer).isVisible = false
    view.findViewById<View>(R.id.addUnitButton).isVisible = false

    val items = context.resources.getStringArray(R.array.ingredients).mapIndexed { position, name ->
        val ingredient = INGREDIENTS[position]
        PickerItem(position.toString(), name, "${densities[position] ?: ingredient.density} g/ml", ingredient.icon)
    }

    val dialog = createPicker(context, view)
    val adapter = UnitPickerAdapter({ item ->
        dialog.dismiss()
        onPicked(item.key.toInt())
    })
    list.layoutManager = LinearLayoutManager(context)
    list.adapter = adapter
    adapter.show(items)

    searchField.doAfterTextChanged { text ->
        val found = items.filter { it.title.contains(text.toString().trim(), true) }
        adapter.show(found)
        view.findViewById<View>(R.id.noUnitsFound).isVisible = found.isEmpty()
    }
    setupSearchIcon(searchField, view.findViewById(R.id.unitSearchFieldContainer))
    dialog.show()
}

/** Shows the [cities] to pick one, with the time at [time]. Names are also found by country or time zone. */
fun showCityPicker(context: Context, cities: List<City>, time: Instant, onPicked: (City) -> Unit) {
    val view = LayoutInflater.from(context).inflate(R.layout.uc_dropsearchdialog, null)
    val searchField: CalcText = view.findViewById(R.id.unitSearchField)
    val list: RecyclerView = view.findViewById(R.id.unitsContainer)
    val emptyText: MaterialTextView = view.findViewById(R.id.noUnitsFound)
    view.findViewById<View>(R.id.unitPinsContainer).isVisible = false
    view.findViewById<View>(R.id.addUnitButton).isVisible = false
    emptyText.setText(R.string.time_zones_search_empty)

    val timeFormat = timeFormatter(context)
    val dialog = createPicker(context, view)
    var found = cities
    val adapter = UnitPickerAdapter({ item ->
        dialog.dismiss()
        cities.withKey(item.key)?.let(onPicked)
    })
    fun show() = adapter.show(found.map { city ->
        PickerItem(city.key, city.name, "${city.countryName()} · ${timeFormat.format(time.atZone(city.zone))}", countryFlag(city.country))
    })
    list.layoutManager = LinearLayoutManager(context)
    list.adapter = adapter
    show()

    searchField.doAfterTextChanged { text ->
        val query = text.toString().trim()
        // Names that start with the text are what was most likely meant
        found = cities.filter { it.matches(query) }.sortedBy { !it.name.startsWith(query, true) }
        show()
        list.scrollToPosition(0)
        emptyText.isVisible = found.isEmpty()
    }
    setupSearchIcon(searchField, view.findViewById(R.id.unitSearchFieldContainer))
    dialog.show()
}

/** The time of day, with 12 or 24 hours as set on the device. */
fun timeFormatter(context: Context): DateTimeFormatter {
    val skeleton = if (DateFormat.is24HourFormat(context)) "Hmm" else "hmma"
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton))
}

/** Adds a unit, or edits [unit]. [onChanged] gets the saved unit, or null if it was deleted. */
private fun showCustomUnitDialog(context: Context, type: UnitType, unit: CustomUnit?, onChanged: (CustomUnit?) -> Unit) {
    val view = LayoutInflater.from(context).inflate(R.layout.dialog_custom_unit, null)
    val nameField: EditText = view.findViewById(R.id.customUnitName)
    val sizeField: EditText = view.findViewById(R.id.customUnitSize)
    val offsetField: EditText = view.findViewById(R.id.customUnitOffset)
    val referenceField: AutoCompleteTextView = view.findViewById(R.id.customUnitReference)
    val sizeLabel: MaterialTextView = view.findViewById(R.id.customUnitSizeLabel)
    val offsetLabel: MaterialTextView = view.findViewById(R.id.customUnitOffsetLabel)
    val preview: MaterialTextView = view.findViewById(R.id.customUnitPreview)

    // Only units that are a multiple of another can be the size of a new one, which leaves out dBm
    val names = context.getUnitsList(type)
    val references = UNITS.getValue(type).indices.filter { UNITS.getValue(type)[it] is LinearUnit }
    var reference = unit?.reference
        ?: references.first { (UNITS.getValue(type)[it] as LinearUnit).factor.let { size -> size.isWhole && size.num.bitLength() == 1 } }

    fun unnamed() = nameField.text.toString().trim().ifEmpty { context.getString(R.string.custom_unit_unnamed) }

    fun entered() = CustomUnit(
        unit?.id ?: newCustomUnitId(), type, nameField.text.toString().trim(),
        sizeField.text.toString().trim(), reference, offsetField.text.toString().trim().ifEmpty { "0" }
    )

    fun update() {
        sizeLabel.text = context.getString(R.string.custom_unit_size, "1", unnamed())
        offsetLabel.text = context.getString(R.string.custom_unit_size, "0", unnamed())

        val example = entered().toConvUnit()?.let { convertUnit("10", it, UNITS.getValue(type)[reference]) }
        preview.isVisible = !example.isNullOrEmpty()
        preview.text = context.getString(R.string.custom_unit_equals, "10", unnamed(), example, names[reference])
    }

    nameField.setText(unit?.name)
    sizeField.setText(unit?.size)
    offsetField.setText(unit?.offset)
    referenceField.setText(names[reference], false)
    referenceField.setAdapter(ArrayAdapter(context, R.layout.list_item_unitconv, references.map { names[it] }))
    referenceField.setOnItemClickListener { _, _, position, _ ->
        reference = references[position]
        update()
    }
    listOf(nameField, sizeField, offsetField).forEach { field -> field.doAfterTextChanged { (field.parent.parent as? TextInputLayout)?.error = null; update() } }
    view.findViewById<View>(R.id.customUnitOffsetContainer).isVisible = type == UnitType.TEMPERATURE
    update()

    val builder = MaterialAlertDialogBuilder(context, R.style.UnitConvDialogTheme)
        .setTitle(if (unit == null) R.string.custom_unit_add else R.string.custom_unit_edit)
        .setView(view)
        .setPositiveButton(R.string.custom_unit_save, null)
        .setNegativeButton(android.R.string.cancel, null)
    if (unit != null) {
        builder.setNeutralButton(R.string.custom_unit_delete) { _, _ ->
            context.deleteCustomUnit(unit)
            onChanged(null)
        }
    }

    val dialog = builder.show()
    dialog.colorButtons()
    // Set here, since the dialog would close for wrong input too
    dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
        val new = entered()
        val taken = context.unitsOf(type).any { it.id != new.id && it.name.equals(new.name, true) }
        val nameError = when {
            new.name.isEmpty() -> R.string.custom_unit_no_name
            taken -> R.string.custom_unit_name_taken
            else -> null
        }

        view.findViewById<TextInputLayout>(R.id.customUnitNameContainer).error = nameError?.let(context::getString)
        view.findViewById<TextInputLayout>(R.id.customUnitSizeContainer).error =
            if (new.toConvUnit() == null) context.getString(R.string.custom_unit_no_size) else null

        if (nameError == null && new.toConvUnit() != null) {
            context.saveCustomUnit(new)
            dialog.dismiss()
            onChanged(new)
        }
    }
}

/** Apply the accent color to dialog actions. */
fun AlertDialog.colorButtons() {
    for (button in listOf(DialogInterface.BUTTON_POSITIVE, DialogInterface.BUTTON_NEGATIVE, DialogInterface.BUTTON_NEUTRAL)) {
        getButton(button)?.setTextColor(context.getThemeColor(R.attr.calcTextDefaultColor))
    }
}
