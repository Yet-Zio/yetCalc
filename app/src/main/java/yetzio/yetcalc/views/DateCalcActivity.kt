package yetzio.yetcalc.views

import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.core.view.children
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.google.android.material.textview.MaterialTextView
import yetzio.yetcalc.R
import yetzio.yetcalc.component.DateCalculator
import yetzio.yetcalc.component.DateDifference
import yetzio.yetcalc.config.CalcBaseActivity
import yetzio.yetcalc.config.CalcView
import yetzio.yetcalc.models.DateCalcViewModel
import yetzio.yetcalc.views.fragments.TimeZonesFragment
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Period
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class DateCalcActivity : CalcBaseActivity() {
    private lateinit var viewModel: DateCalcViewModel

    private lateinit var tabs: ChipGroup
    private lateinit var firstLabel: MaterialTextView
    private lateinit var firstDate: MaterialTextView
    private lateinit var secondLabel: MaterialTextView
    private lateinit var secondDate: MaterialTextView
    private lateinit var signChips: ChipGroup
    private lateinit var yearsField: EditText
    private lateinit var monthsField: EditText
    private lateinit var daysField: EditText
    private lateinit var hoursField: EditText
    private lateinit var minutesField: EditText
    private lateinit var resultTitle: MaterialTextView
    private lateinit var resultText: MaterialTextView
    private lateinit var detailText: MaterialTextView
    private var shareText = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        currentView = CalcView.DATE
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_date_calc)

        modeSelector = findViewById(R.id.modeselector)
        setupModeSelector()

        viewModel = ViewModelProvider(this)[DateCalcViewModel::class.java]

        findViewById<MaterialButton>(R.id.settingsButton).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        tabs = findViewById(R.id.dateTabs)
        firstLabel = findViewById(R.id.firstDateLabel)
        firstDate = findViewById(R.id.firstDateValue)
        secondLabel = findViewById(R.id.secondDateLabel)
        secondDate = findViewById(R.id.secondDateValue)
        signChips = findViewById(R.id.signChips)
        yearsField = findViewById(R.id.yearsField)
        monthsField = findViewById(R.id.monthsField)
        daysField = findViewById(R.id.daysField)
        hoursField = findViewById(R.id.hoursField)
        minutesField = findViewById(R.id.minutesField)
        resultTitle = findViewById(R.id.resultTitle)
        resultText = findViewById(R.id.dateResult)
        detailText = findViewById(R.id.dateDetail)

        findViewById<MaterialButton>(R.id.shareButton).setOnClickListener { share() }

        findViewById<View>(R.id.firstDateRow).setOnClickListener {
            if (tabs.checkedChipId == R.id.addChip) {
                pickDate(viewModel.start) { viewModel.start = it }
            } else {
                pickDate(viewModel.from) { viewModel.from = it }
            }
        }
        findViewById<View>(R.id.secondDateRow).setOnClickListener {
            pickDate(viewModel.to) { viewModel.to = it }
        }
        findViewById<MaterialButton>(R.id.firstTimeButton).setOnClickListener {
            if (tabs.checkedChipId == R.id.addChip) {
                pickTime(viewModel.start) { viewModel.start = it }
            } else {
                pickTime(viewModel.from) { viewModel.from = it }
            }
        }
        findViewById<MaterialButton>(R.id.secondTimeButton).setOnClickListener {
            pickTime(viewModel.to) { viewModel.to = it }
        }

        tabs.setOnCheckedStateChangeListener { _, _ ->
            update()
            findViewById<View>(R.id.dateScroll).scrollTo(0, 0)
        }
        signChips.setOnCheckedStateChangeListener { _, _ -> update() }
        for(field in listOf(yearsField, monthsField, daysField, hoursField, minutesField)){
            field.doAfterTextChanged { update() }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val setIntent = Intent(Intent.ACTION_MAIN)
                setIntent.addCategory(Intent.CATEGORY_HOME)
                setIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                startActivity(setIntent)
            }
        })
    }

    // Runs after the chips and fields are restored
    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        update()
        tabs.doOnLayout { showSelectedTab() }
    }

    private fun pickDate(current: LocalDateTime, onPicked: (LocalDateTime) -> Unit) {
        val selection = current.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTheme(R.style.DatePickerTheme)
            .setSelection(selection)
            .setPositiveButtonText(R.string.date_save)
            .setNegativeButtonText(android.R.string.cancel)
            .build()

        picker.addOnPositiveButtonClickListener { selected ->
            val selectedDate = Instant.ofEpochMilli(selected).atZone(ZoneOffset.UTC).toLocalDate()
            onPicked(LocalDateTime.of(selectedDate, current.toLocalTime()))
            update()
        }
        picker.show(supportFragmentManager, "DATE_CALC_PICKER")
    }

    /** MaterialTimePicker supplies working hour/minute controls and visible OK/Cancel actions. */
    private fun pickTime(current: LocalDateTime, onPicked: (LocalDateTime) -> Unit) {
        val format = if (DateFormat.is24HourFormat(this)) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H
        val picker = MaterialTimePicker.Builder()
            .setTheme(R.style.TimePickerTheme)
            .setTimeFormat(format)
            .setInputMode(MaterialTimePicker.INPUT_MODE_KEYBOARD)
            .setHour(current.hour)
            .setMinute(current.minute)
            .setTitleText(getString(R.string.date_choose_time))
            .setPositiveButtonText(R.string.date_save)
            .setNegativeButtonText(android.R.string.cancel)
            .build()

        picker.addOnPositiveButtonClickListener {
            onPicked(current.withHour(picker.hour).withMinute(picker.minute))
            update()
        }
        picker.show(supportFragmentManager, "DATE_CALC_TIME_PICKER")
    }

    private fun showSelectedTab(){
        val tab = findViewById<View>(tabs.checkedChipId) ?: return
        val scroll = findViewById<HorizontalScrollView>(R.id.dateTabsScroll)
        scroll.smoothScrollTo(tab.left - (scroll.width - tab.width) / 2, 0)
    }

    private fun update(){
        val isZones = tabs.checkedChipId == R.id.zonesChip
        findViewById<View>(R.id.dateContent).isVisible = !isZones
        findViewById<View>(R.id.zonesContent).isVisible = isZones
        showSelectedTab()
        if(isZones){
            // Only made when it is needed, because it reads the list of cities
            if(supportFragmentManager.findFragmentById(R.id.zonesContent) == null)
                supportFragmentManager.beginTransaction().replace(R.id.zonesContent, TimeZonesFragment()).commit()
            currentFocus?.clearFocus()
            return
        }

        val isAdd = tabs.checkedChipId == R.id.addChip
        findViewById<View>(R.id.dateCard).isVisible = true
        findViewById<View>(R.id.dateRowDivider).isVisible = !isAdd
        findViewById<View>(R.id.secondDateRow).isVisible = !isAdd
        signChips.isVisible = isAdd
        findViewById<View>(R.id.amountContainer).isVisible = isAdd

        if(tabs.checkedChipId == R.id.addChip) showAdd() else showDifference()
    }

    /** Shows up to three amounts as large numbers. The names of the units are below them. */
    private fun showColumns(@StringRes title: Int, detail: String, vararg columns: Pair<Int, Long>){
        showResult(title, detail, hasColumns = true)
        val views = listOf(R.id.number1 to R.id.unit1, R.id.number2 to R.id.unit2, R.id.number3 to R.id.unit3)
        for((ids, column) in views.zip(columns)){
            findViewById<TextView>(ids.first).text = NumberFormat.getIntegerInstance().format(column.second)
            findViewById<TextView>(ids.second).setText(column.first)
        }
    }

    /** Shows a date, or why there is no result. */
    private fun showText(@StringRes title: Int, text: String, detail: String = ""){
        resultText.text = text
        showResult(title, detail, hasColumns = false)
    }

    private fun showResult(@StringRes title: Int, detail: String, hasColumns: Boolean){
        resultTitle.setText(title)
        detailText.text = detail
        findViewById<View>(R.id.detailContainer).isVisible = detail.isNotEmpty()
        findViewById<View>(R.id.resultColumns).isVisible = hasColumns
        resultText.isVisible = !hasColumns
    }

    private fun showPeriod(@StringRes title: Int, period: Period, detail: String) = showColumns(
        title, detail, R.string.date_years_hint to period.years.toLong(),
        R.string.date_months_hint to period.months.toLong(), R.string.date_days_hint to period.days.toLong()
    )

    private fun share(){
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText)
        startActivity(Intent.createChooser(intent, null))
    }

    private fun showDifference(){
        firstLabel.setText(R.string.date_from)
        firstDate.text = format(viewModel.from)
        secondLabel.setText(R.string.date_to)
        secondDate.text = format(viewModel.to)

        val difference = DateCalculator.difference(viewModel.from, viewModel.to)
        val detail = listOfNotNull(
            if(difference.weeks > 0) joinAmounts(
                R.plurals.date_weeks to difference.weeks, R.plurals.date_days to difference.daysAfterWeeks
            ) else null,
            totalDays(difference),
            if(difference.hours > 0 || difference.minutes > 0) joinAmounts(
                R.plurals.date_hours to difference.hours,
                R.plurals.date_minutes to difference.minutes,
                zero = R.plurals.date_minutes
            ) else null
        ).joinToString("\n")
        showPeriod(R.string.date_difference, difference.period, detail)
        shareText = "${firstDate.text} – ${secondDate.text}\n${format(difference.period)}\n$detail".trim()
    }

    private fun showAdd(){
        firstLabel.setText(R.string.date_start)
        firstDate.text = format(viewModel.start)

        val result = DateCalculator.addDateTime(
            viewModel.start, number(yearsField), number(monthsField), number(daysField),
            number(hoursField), number(minutesField),
            subtract = signChips.checkedChipId == R.id.subtractTimeChip
        )
        val formatted = result?.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM))
        showText(R.string.date_result, formatted ?: getString(R.string.error_too_large))
        shareText = resultText.text.toString()
    }

    // Not needed if the result is already in days only
    private fun totalDays(difference: DateDifference): String? {
        return if(difference.period.toTotalMonths() == 0L) null else amount(R.plurals.date_days, difference.totalDays)
    }

    private fun number(field: EditText): Long = field.text.toString().toLongOrNull() ?: 0

    private fun format(date: LocalDateTime): String {
        return date.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM))
    }

    private fun format(period: Period): String = joinAmounts(
        R.plurals.date_years to period.years.toLong(),
        R.plurals.date_months to period.months.toLong(),
        R.plurals.date_days to period.days.toLong()
    )

    // Leaves out zeros, "0 days" if there is nothing else
    private fun joinAmounts(vararg amounts: Pair<Int, Long>, @PluralsRes zero: Int = R.plurals.date_days): String {
        return amounts.filter { it.second != 0L }.joinToString(", ") { amount(it.first, it.second) }
            .ifEmpty { amount(zero, 0) }
    }

    private fun amount(@PluralsRes unit: Int, count: Long): String {
        return resources.getQuantityString(unit, count.toInt(), count)
    }
}
