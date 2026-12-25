package yetzio.yetcalc.views

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import androidx.activity.OnBackPressedCallback
import androidx.annotation.PluralsRes
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.textview.MaterialTextView
import yetzio.yetcalc.R
import yetzio.yetcalc.component.DateCalculator
import yetzio.yetcalc.component.DateDifference
import yetzio.yetcalc.component.playbackDuration
import yetzio.yetcalc.config.CalcBaseActivity
import yetzio.yetcalc.config.CalcView
import yetzio.yetcalc.models.DateCalcViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class DateCalcActivity : CalcBaseActivity() {
    private lateinit var viewModel: DateCalcViewModel

    private lateinit var tabs: ChipGroup
    private lateinit var firstLabel: MaterialTextView
    private lateinit var firstDate: MaterialButton
    private lateinit var secondLabel: MaterialTextView
    private lateinit var secondDate: MaterialButton
    private lateinit var signChips: ChipGroup
    private lateinit var yearsField: EditText
    private lateinit var monthsField: EditText
    private lateinit var daysField: EditText
    private lateinit var hoursField: EditText
    private lateinit var minutesField: EditText
    private lateinit var secondsField: EditText
    private lateinit var speedField: EditText
    private lateinit var resultText: MaterialTextView
    private lateinit var detailText: MaterialTextView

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
        firstDate = findViewById(R.id.firstDateButton)
        secondLabel = findViewById(R.id.secondDateLabel)
        secondDate = findViewById(R.id.secondDateButton)
        signChips = findViewById(R.id.signChips)
        yearsField = findViewById(R.id.yearsField)
        monthsField = findViewById(R.id.monthsField)
        daysField = findViewById(R.id.daysField)
        hoursField = findViewById(R.id.hoursField)
        minutesField = findViewById(R.id.minutesField)
        secondsField = findViewById(R.id.secondsField)
        speedField = findViewById(R.id.speedField)
        resultText = findViewById(R.id.dateResult)
        detailText = findViewById(R.id.dateDetail)

        firstDate.setOnClickListener {
            when(tabs.checkedChipId){
                R.id.ageChip -> pickDate(viewModel.birth){ viewModel.birth = it }
                R.id.addChip -> pickDate(viewModel.start){ viewModel.start = it }
                else -> pickDate(viewModel.from){ viewModel.from = it }
            }
        }
        secondDate.setOnClickListener {
            if(tabs.checkedChipId == R.id.ageChip) pickDate(viewModel.ageOn){ viewModel.ageOn = it }
            else pickDate(viewModel.to){ viewModel.to = it }
        }

        tabs.setOnCheckedStateChangeListener { _, _ -> update() }
        signChips.setOnCheckedStateChangeListener { _, _ -> update() }
        for(field in listOf(yearsField, monthsField, daysField, hoursField, minutesField, secondsField, speedField)){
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
    }

    private fun pickDate(current: LocalDate?, onPicked: (LocalDate) -> Unit){
        val selection = (current ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTheme(R.style.DatePickerTheme)
            .setSelection(selection)
            .build()

        picker.addOnPositiveButtonClickListener {
            onPicked(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
            update()
        }
        picker.show(supportFragmentManager, "DATE_CALC_PICKER")
    }

    private fun update(){
        val isAdd = tabs.checkedChipId == R.id.addChip
        val isPlayback = tabs.checkedChipId == R.id.playbackChip
        firstLabel.isVisible = !isPlayback
        firstDate.isVisible = !isPlayback
        secondLabel.isVisible = !isAdd && !isPlayback
        secondDate.isVisible = !isAdd && !isPlayback
        signChips.isVisible = isAdd
        findViewById<View>(R.id.amountContainer).isVisible = isAdd
        findViewById<View>(R.id.durationContainer).isVisible = isPlayback
        findViewById<View>(R.id.speedContainer).isVisible = isPlayback

        when(tabs.checkedChipId){
            R.id.ageChip -> showAge()
            R.id.addChip -> showAdd()
            R.id.playbackChip -> showPlayback()
            else -> showDifference()
        }
        detailText.isVisible = detailText.text.isNotEmpty()
    }

    private fun showDifference(){
        firstLabel.setText(R.string.date_from)
        firstDate.text = format(viewModel.from)
        secondLabel.setText(R.string.date_to)
        secondDate.text = format(viewModel.to)

        val difference = DateCalculator.difference(viewModel.from, viewModel.to)
        resultText.text = format(difference.period)
        detailText.text = listOfNotNull(
            if(difference.weeks > 0) joinAmounts(
                R.plurals.date_weeks to difference.weeks, R.plurals.date_days to difference.daysAfterWeeks
            ) else null,
            totalDays(difference)
        ).joinToString("\n")
    }

    private fun showAge(){
        val birth = viewModel.birth
        firstLabel.setText(R.string.date_birth)
        firstDate.text = birth?.let { format(it) } ?: getString(R.string.date_select)
        secondLabel.setText(R.string.date_age_on)
        secondDate.text = format(viewModel.ageOn)

        if(birth == null || birth.isAfter(viewModel.ageOn)){
            resultText.text = if(birth == null) "" else getString(R.string.date_not_born)
            detailText.text = ""
            return
        }

        val age = DateCalculator.difference(birth, viewModel.ageOn)
        val birthday = DateCalculator.nextBirthday(birth, viewModel.ageOn)
        val daysLeft = DateCalculator.difference(viewModel.ageOn, birthday).totalDays

        resultText.text = format(age.period)
        detailText.text = listOfNotNull(
            totalDays(age),
            getString(R.string.date_next_birthday, format(birthday), amount(R.plurals.date_days, daysLeft))
        ).joinToString("\n")
    }

    private fun showAdd(){
        firstLabel.setText(R.string.date_start)
        firstDate.text = format(viewModel.start)

        val result = DateCalculator.add(
            viewModel.start, number(yearsField), number(monthsField), number(daysField),
            subtract = signChips.checkedChipId == R.id.subtractTimeChip
        )
        resultText.text = result?.let { format(it, FormatStyle.FULL) } ?: getString(R.string.error_too_large)
        detailText.text = ""
    }

    private fun showPlayback(){
        val original = number(hoursField) * 3600 + number(minutesField) * 60 + number(secondsField)
        val speed = speedField.text.toString().toBigDecimalOrNull()
        val duration = speed?.let { playbackDuration(original, it) }

        resultText.text = duration?.let { formatDuration(it) } ?: getString(R.string.playback_invalid_speed)
        detailText.text = when {
            duration == null || duration == original -> ""
            duration < original -> getString(R.string.playback_saved, formatDuration(original - duration))
            else -> getString(R.string.playback_longer, formatDuration(duration - original))
        }
    }

    private fun formatDuration(seconds: Long): String = joinAmounts(
        R.plurals.time_hours to seconds / 3600,
        R.plurals.time_minutes to seconds / 60 % 60,
        R.plurals.time_seconds to seconds % 60,
        zero = R.plurals.time_seconds
    )

    // Not needed if the result is already in days only
    private fun totalDays(difference: DateDifference): String? {
        return if(difference.period.toTotalMonths() == 0L) null else amount(R.plurals.date_days, difference.totalDays)
    }

    private fun number(field: EditText): Long = field.text.toString().toLongOrNull() ?: 0

    private fun format(date: LocalDate, style: FormatStyle = FormatStyle.LONG): String {
        return date.format(DateTimeFormatter.ofLocalizedDate(style))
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
