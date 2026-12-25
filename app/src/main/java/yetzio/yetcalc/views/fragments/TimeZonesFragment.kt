package yetzio.yetcalc.views.fragments

import android.content.SharedPreferences
import android.os.Bundle
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import androidx.core.content.edit
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.button.MaterialButton
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textview.MaterialTextView
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yetzio.yetcalc.R
import yetzio.yetcalc.component.City
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.cities
import yetzio.yetcalc.component.forZone
import yetzio.yetcalc.component.formatOffset
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.component.minutesAhead
import yetzio.yetcalc.component.plusRounded
import yetzio.yetcalc.component.withKey
import yetzio.yetcalc.dialogs.showCityPicker
import yetzio.yetcalc.dialogs.timeFormatter
import yetzio.yetcalc.models.DateCalcViewModel
import yetzio.yetcalc.widget.HourStripView
import yetzio.yetcalc.widget.TimeScrubber
import yetzio.yetcalc.widget.WorldClockView
import yetzio.yetcalc.widget.WorldMapView
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val TIME_PICKER = "ZONE_TIME_PICKER"
private const val DATE_PICKER = "ZONE_DATE_PICKER"
private const val PLACE = "place"
private val FIRST_PLACES = listOf("Europe/London|London", "America/New_York|New York", "Asia/Tokyo|Tokyo")

/** The same moment in several time zones: a clock with a hand for each, a map to swipe through the day, and a card for each place. */
class TimeZonesFragment : Fragment(R.layout.fragment_time_zones) {
    private val viewModel: DateCalcViewModel by activityViewModels()
    private lateinit var preferences: SharedPreferences
    private lateinit var allCities: List<City>
    private lateinit var deviceCity: City
    private lateinit var home: City
    private var places = listOf<City>()

    private lateinit var homeTime: MaterialTextView
    private lateinit var homeDate: MaterialTextView
    private lateinit var nowButton: MaterialButton
    private lateinit var clock: WorldClockView
    private lateinit var map: WorldMapView
    private lateinit var placeList: LinearLayout

    private lateinit var timeFormat: DateTimeFormatter
    private lateinit var dateFormat: DateTimeFormatter

    private val time: Instant get() = viewModel.zoneTime ?: Instant.now()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        preferences = requireContext().getDefSharedPrefs()

        homeTime = view.findViewById(R.id.homeTime)
        homeDate = view.findViewById(R.id.homeDate)
        nowButton = view.findViewById(R.id.nowButton)
        clock = view.findViewById(R.id.worldClock)
        map = view.findViewById(R.id.worldMap)
        placeList = view.findViewById(R.id.placeList)

        homeTime.setOnClickListener { pickTime(home) }
        homeDate.setOnClickListener { pickDate() }
        nowButton.setOnClickListener { setTime(null) }
        setupScrubber(map.scrubber)
        setupMapActions()
        view.findViewById<MaterialButton>(R.id.addPlaceButton).setOnClickListener {
            showCityPicker(requireContext(), allCities, time) { city -> savePlaces(places.filter { it.key != city.key } + city) }
        }
        view.isInvisible = true
        viewLifecycleOwner.lifecycleScope.launch {
            val context = requireContext().applicationContext
            withContext(Dispatchers.Default) {
                allCities = context.cities()
                deviceCity = allCities.forZone(ZoneId.systemDefault())
            }
            reconnectPickers()
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                // The zone, the clock format or the places can have changed while the app was in the background
                timeFormat = timeFormatter(requireContext())
                dateFormat = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM"))
                if (deviceCity.zone != ZoneId.systemDefault()) deviceCity = allCities.forZone(ZoneId.systemDefault())
                loadPlaces()
                view.isInvisible = false
                while (true) {
                    if (viewModel.zoneTime == null) showTime()
                    delay(60_000 - System.currentTimeMillis() % 60_000)
                }
            }
        }
    }

    private fun loadPlaces() {
        home = preferences.getString(SharedPrefs.TIME_HOME, null)?.let { allCities.withKey(it) }
            ?: deviceCity
        val saved = preferences.getString(SharedPrefs.TIME_PLACES, null)
        val chosen = saved?.lines() ?: FIRST_PLACES.filter { !it.startsWith("${home.zoneId}|") }
        places = chosen.mapNotNull { allCities.withKey(it) }.filter { it.key != home.key }
        buildCards()
        showTime()
    }

    private fun savePlaces(changed: List<City>, newHome: City? = null) {
        preferences.edit {
            putString(SharedPrefs.TIME_PLACES, changed.joinToString("\n") { it.key })
            if (newHome != null) putString(SharedPrefs.TIME_HOME, newHome.key)
        }
        loadPlaces()
    }

    private fun setTime(changed: Instant?) {
        viewModel.zoneTime = changed
        showTime()
    }

    private fun setupScrubber(scrubber: TimeScrubber) {
        var start = time
        scrubber.onStart = { start = time }
        scrubber.onMove = { minutes -> setTime(start.plusRounded(minutes)) }
    }

    // Swiping is not possible with TalkBack, so the map can be moved like a slider
    private fun setupMapActions() {
        fun move(hours: Long) = true.also { setTime(time.plusSeconds(hours * 3600)) }
        ViewCompat.replaceAccessibilityAction(
            map, AccessibilityActionCompat.ACTION_SCROLL_FORWARD, getString(R.string.time_zones_later)
        ) { _, _ -> move(1) }
        ViewCompat.replaceAccessibilityAction(
            map, AccessibilityActionCompat.ACTION_SCROLL_BACKWARD, getString(R.string.time_zones_earlier)
        ) { _, _ -> move(-1) }
    }

    private class Card(val city: City, view: View) {
        val zone: MaterialTextView = view.findViewById(R.id.placeZone)
        val time: MaterialTextView = view.findViewById(R.id.placeTime)
        val date: MaterialTextView = view.findViewById(R.id.placeDate)
        val hours: HourStripView = view.findViewById(R.id.placeHours)
    }

    private var cards = listOf<Card>()

    private fun buildCards() {
        placeList.removeAllViews()
        cards = (listOf(home) + places).map { city ->
            val view = LayoutInflater.from(requireContext()).inflate(R.layout.item_time_zone, placeList, false)
            if (city === home) view.setBackgroundResource(R.drawable.home_place_bg)
            view.findViewById<MaterialTextView>(R.id.placeName).text = city.name
            view.findViewById<View>(R.id.placeRow).setOnClickListener { pickTime(city) }
            view.findViewById<MaterialButton>(R.id.placeOptions).apply {
                contentDescription = getString(R.string.time_zones_options, city.name)
                setOnClickListener { showOptions(city) }
            }
            placeList.addView(view)
            Card(city, view).also { setupScrubber(it.hours.scrubber) }
        }
    }

    private fun showTime() {
        val now = time
        val local = now.atZone(home.zone)
        val localMinute = local.hour * 60 + local.minute
        homeTime.text = timeFormat.format(local)
        homeDate.text = listOf(home.name, dateFormat.format(local)).joinToString(" · ")
        nowButton.isVisible = viewModel.zoneTime != null

        for (card in cards) {
            val there = now.atZone(card.city.zone)
            val ahead = now.minutesAhead(card.city.zone, home.zone)
            val difference = when {
                card.city === home -> getString(R.string.time_zones_my_place)
                ahead == 0 -> getString(R.string.time_zones_same_time)
                else -> getString(R.string.time_zones_offset, formatOffset(ahead))
            }
            val utc = "UTC" + formatOffset(there.offset.totalSeconds / 60).takeIf { it != "+0" }.orEmpty()
            card.zone.text = listOf(difference, card.city.countryName(), utc).filter { it.isNotEmpty() }.joinToString("\u00A0· ")
            card.time.text = timeFormat.format(there)
            card.date.text = dateFormat.format(there)
            card.hours.show(localMinute, ahead)
        }

        clock.hands = (listOf(home) + places).map { city ->
            val there = now.atZone(city.zone)
            WorldClockView.Hand(city.name, there.hour * 60 + there.minute, city === home)
        }
        map.show(now, listOf(home) + places, home)
        map.contentDescription = getString(R.string.time_zones_map, "${homeTime.text}, ${homeDate.text}")
    }

    private fun showOptions(city: City) {
        val options = mutableListOf<Pair<Int, () -> Unit>>(R.string.time_zones_set_time to { pickTime(city) })
        if (city !== home) {
            options += R.string.time_zones_make_home to {
                // They change places, so that the old one is not lost
                savePlaces(places.map { if (it === city) home else it }, newHome = city)
            }
            options += R.string.time_zones_remove to { savePlaces(places - city) }
        }
        MaterialAlertDialogBuilder(requireContext(), R.style.UnitConvDialogTheme)
            .setTitle(city.name)
            .setItems(options.map { getString(it.first) }.toTypedArray()) { _, index -> options[index].second() }
            .show()
    }

    private fun pickTime(city: City) {
        val there = time.atZone(city.zone)
        val picker = MaterialTimePicker.Builder()
            .setTheme(R.style.TimePickerTheme)
            .setTimeFormat(if (DateFormat.is24HourFormat(requireContext())) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H)
            .setHour(there.hour)
            .setMinute(there.minute)
            .setTitleText(city.name)
            .build()
        // Kept with the dialog, which survives a rotation
        picker.requireArguments().putAll(bundleOf(PLACE to city.key))
        listen(picker)
        picker.show(childFragmentManager, TIME_PICKER)
    }

    private fun listen(picker: MaterialTimePicker) = picker.addOnPositiveButtonClickListener {
        val key = picker.requireArguments().getString(PLACE).orEmpty()
        val city = allCities.withKey(key) ?: home
        val date = time.atZone(city.zone).toLocalDate()
        setTime(ZonedDateTime.of(date, LocalTime.of(picker.hour, picker.minute), city.zone).toInstant())
    }

    private fun pickDate() {
        val selection = time.atZone(home.zone).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTheme(R.style.DatePickerTheme)
            .setTitleText(R.string.time_zones_set_date)
            .setSelection(selection)
            .build()
        listen(picker)
        picker.show(childFragmentManager, DATE_PICKER)
    }

    private fun listen(picker: MaterialDatePicker<Long>) = picker.addOnPositiveButtonClickListener {
        val date: LocalDate = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
        setTime(ZonedDateTime.of(date, time.atZone(home.zone).toLocalTime(), home.zone).toInstant())
    }

    @Suppress("UNCHECKED_CAST")
    private fun reconnectPickers() {
        (childFragmentManager.findFragmentByTag(TIME_PICKER) as? MaterialTimePicker)?.let(::listen)
        (childFragmentManager.findFragmentByTag(DATE_PICKER) as? MaterialDatePicker<Long>)?.let(::listen)
    }
}
