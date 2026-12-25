package yetzio.yetcalc.views.fragments

import android.content.SharedPreferences
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AutoCompleteTextView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textview.MaterialTextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import yetzio.yetcalc.R
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.dialogs.showUnitConvSearchDialog
import yetzio.yetcalc.enums.UnitType
import yetzio.yetcalc.models.UnitConvViewModel
import yetzio.yetcalc.utils.copyToClipboard
import yetzio.yetcalc.utils.isNetworkAvailable
import yetzio.yetcalc.views.UnitConvActivity
import yetzio.yetcalc.widget.CalcText
import java.net.URL
import java.util.Calendar
import java.util.Currency
import java.util.Locale
import java.util.TimeZone
import android.widget.LinearLayout
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import yetzio.yetcalc.component.currencyFlag
import yetzio.yetcalc.component.currencyName
import yetzio.yetcalc.component.formatAmount
import java.math.BigDecimal
import java.math.MathContext

class CurrencyFragment : Fragment() {

    // Text Container - First
    private lateinit var firstConvField: TextInputLayout
    private lateinit var firstConvTV: CalcText

    // Dropdown Container - First
    private lateinit var firstConvDropField: TextInputLayout
    private lateinit var firstConvDropDownField: AutoCompleteTextView

    // Text Container - Second
    private lateinit var secondConvField: TextInputLayout
    private lateinit var secondConvTV: CalcText

    // Dropdown Container - Second
    private lateinit var secondConvDropField: TextInputLayout
    private lateinit var secondConvDropDownField: AutoCompleteTextView

    private lateinit var switchUnitsButton: MaterialButton

    private lateinit var pViewModel: UnitConvViewModel

    private lateinit var p_preferences: SharedPreferences
    private lateinit var p_editor: SharedPreferences.Editor

    private lateinit var selectedDateFormat: String
    var unitConvDialog: AlertDialog? = null

    private var tryAgainBT: MaterialButton? = null

    private lateinit var firstTextWatcher: TextWatcher
    private lateinit var secondTextWatcher: TextWatcher
    private var dateConvWatcher: TextWatcher? = null

    private val mCoroutineScope = CoroutineScope(Dispatchers.Main)

    private var dateText: TextView? = null

    private val ratesMutex = Mutex()
    private var loadedRates: Pair<String, JSONObject>? = null

    // More currencies
    private lateinit var currencyList: LinearLayout
    private lateinit var currencyListInfo: MaterialTextView
    private var listJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {

        pViewModel = (activity as? UnitConvActivity)?.mViewModel!!
        p_preferences = (activity as? UnitConvActivity)?.preferences!!
        p_editor = (activity as? UnitConvActivity)?.editor!!

        selectedDateFormat = p_preferences.getString(SharedPrefs.DATEFMTKEY, "YYYY-MM-DD").toString()

        val view: View?
        if(isNetworkAvailable(context?.applicationContext)){
            view = createConv(inflater, container)
        }
        else{
            view = inflater.inflate(R.layout.no_internet, container, false)

            tryAgainBT = view.findViewById(R.id.tryAgainIntBt)
            tryAgainBT?.setOnClickListener {
                refreshFragment()
            }
        }

        return view
    }

    private fun refreshFragment(){
        (activity as? UnitConvActivity)?.refreshCurrentFragment()
    }

    private fun formatDate(dayormonth: String): String {
        return if (dayormonth.length > 1) dayormonth else "0$dayormonth"
    }

    private fun restoreDateConf(){
        if(pViewModel.current_date.value != ""){
            println("Date changed: ${pViewModel.current_date}")
            dateText?.text = pViewModel.current_date.value
        }
    }

    private fun setupDatePicker(){
        dateText?.setOnClickListener {
            val datePicker = MaterialDatePicker.Builder.datePicker()
                .setTheme(R.style.DatePickerTheme)
                .setSelection(MaterialDatePicker.todayInUtcMilliseconds())
                .build()

            datePicker.show(parentFragmentManager, "MATERIAL_DATE_PICKER")

            datePicker.addOnPositiveButtonClickListener { selection ->
                val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
                calendar.timeInMillis = selection

                val mYear = calendar.get(Calendar.YEAR)
                val mMonth = calendar.get(Calendar.MONTH) + 1
                val mDay = calendar.get(Calendar.DAY_OF_MONTH)

                // Format and set the selected date
                pViewModel.current_date.value = "$mYear-${formatDate(mMonth.toString())}-${formatDate(mDay.toString())}"
                println("Date pick: ${pViewModel.current_date}")

                dateText?.text = when (selectedDateFormat) {
                    "DD-MM-YYYY" -> "${formatDate(mDay.toString())}-${formatDate(mMonth.toString())}-$mYear"
                    "DD-YYYY-MM" -> "${formatDate(mDay.toString())}-$mYear-${formatDate(mMonth.toString())}"
                    "YYYY-DD-MM" -> "$mYear-${formatDate(mDay.toString())}-${formatDate(mMonth.toString())}"
                    "MM-DD-YYYY" -> "${formatDate(mMonth.toString())}-${formatDate(mDay.toString())}-$mYear"
                    "MM-YYYY-DD" -> "${formatDate(mMonth.toString())}-$mYear-${formatDate(mDay.toString())}"
                    else -> "$mYear-${formatDate(mMonth.toString())}-${formatDate(mDay.toString())}"
                }
            }
        }
    }

    // The locale has no country when the app language is set to e.g. just "French"
    private fun defaultCurrencyCode(): String {
        return try {
            Currency.getInstance(Locale.getDefault())?.currencyCode ?: "EUR"
        }
        catch (e: IllegalArgumentException){
            "EUR"
        }
    }

    private fun createConv(inflater: LayoutInflater, container: ViewGroup?): View?{
        val view = inflater.inflate(R.layout.fragment_currency, container, false)

        val currencyCode = defaultCurrencyCode()

        val saveRecentUnitPref = p_preferences.getBoolean(SharedPrefs.SAVE_RECENT_UNITKEY, true)
        val initFirst = p_preferences.getString(SharedPrefs.CURRENCY_FIRST, currencyCode).toString()
        val initSecond = p_preferences.getString(SharedPrefs.CURRENCY_SECOND, "USD").toString()

        if(saveRecentUnitPref){
            pViewModel._firstcur.value = initFirst
            pViewModel._secondcur.value = initSecond
        }
        else{
            pViewModel._firstcur.value = currencyCode
            pViewModel._secondcur.value = "USD"
        }

        firstConvField = view.findViewById(R.id.firstConvFieldContainer)
        firstConvTV = view.findViewById(R.id.firstConvField)

        firstConvDropField = view.findViewById(R.id.firstConvDropDown)
        firstConvDropDownField = view.findViewById(R.id.firstConvDropDownField)

        secondConvField = view.findViewById(R.id.secondConvFieldContainer)
        secondConvTV = view.findViewById(R.id.secondConvField)

        secondConvDropField = view.findViewById(R.id.secondConvDropDown)
        secondConvDropDownField = view.findViewById(R.id.secondConvDropDownField)

        dateText = view.findViewById(R.id.datecurrencyconv)

        switchUnitsButton = view.findViewById(R.id.switchUnitsButton)

        firstConvDropDownField.setText(initFirst)
        secondConvDropDownField.setText(initSecond)

        restoreDateConf()

        setupClipboardEvent()
        setupSelections()
        setupDatePicker()
        textChanged()
        setupCurrencyList(view)

        return view
    }

    private fun readUrl(url: String): String {
        val connection = URL(url).openConnection()
        connection.connectTimeout = 5000
        connection.readTimeout = 10000
        return connection.getInputStream().bufferedReader().use { it.readText() }
    }

    private fun requestedVersion(): String {
        val date = pViewModel.current_date.value
        return if(dateText?.text.isNullOrBlank() || date.isNullOrBlank()) "latest" else date
    }

    /**
     * All rates of [base], from the last request if it was for the same currency and day. The mutex lets
     * calls that come in meanwhile wait for that request instead of starting their own.
     */
    private suspend fun loadRates(base: String, version: String, needed: String? = null): JSONObject = ratesMutex.withLock {
        val key = "$base $version"
        loadedRates?.let { (loadedKey, rates) ->
            if(loadedKey == key && (needed == null || rates.has(needed))) return@withLock rates
        }

        // Tried in order until one returns the requested rate: jsDelivr, then the
        // pages.dev mirror recommended by the exchange-api README, then
        // allratestoday.com, which serves the same JSON (latest and dated) for
        // ~30 ECB currencies and returns 404 for the rest.
        // thanks to https://github.com/fawazahmed0/exchange-api
        val apiUrls = listOf(
            "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@${version}/v1/currencies/${base}.json",
            "https://${version}.currency-api.pages.dev/v1/currencies/${base}.json",
            "https://allratestoday.com/api/compat/currency-api/${version}/v1/currencies/${base}.json"
        )

        // withContext, not async: a failed async would cancel mCoroutineScope
        // and block every later conversion
        withContext(Dispatchers.IO){
            var lastError: Exception? = null
            for (url in apiUrls) {
                try {
                    val rates = JSONObject(readUrl(url)).getJSONObject(base)
                    if(needed != null) rates.getDouble(needed)

                    loadedRates = Pair(key, rates)
                    return@withContext rates
                }
                catch (e: Exception){
                    Log.w("yetCalc", "Currency API failed: $url", e)
                    lastError = e
                }
            }
            throw lastError ?: Exception("No currency API available")
        }
    }

    // Rates have about 8 digits, more would only look exact
    private fun formatConverted(value: BigDecimal): String {
        return value.round(MathContext(12)).stripTrailingZeros().toPlainString()
    }

    private fun fetchApiResults(id: Int){
        val lowerConv = pViewModel._secondcur.value?.lowercase() ?: return
        val baseCur = pViewModel._firstcur.value?.lowercase() ?: return
        val version = requestedVersion()

        mCoroutineScope.launch {
            try {
                val rate = BigDecimal.valueOf(loadRates(baseCur, version, lowerConv).getDouble(lowerConv))

                when(id){
                    R.id.firstConvField -> {
                        val res = formatConverted(BigDecimal(firstConvTV.text.toString()) * rate)

                        if(res != secondConvTV.text.toString()){
                            secondConvTV.removeTextChangedListener(secondTextWatcher)
                            dateText?.removeTextChangedListener(dateConvWatcher)
                            secondConvTV.setText(res)
                            secondConvTV.addTextChangedListener(secondTextWatcher)
                            dateText?.addTextChangedListener(dateConvWatcher)
                        }
                    }
                    R.id.secondConvField -> {
                        val res = formatConverted(BigDecimal(secondConvTV.text.toString()).divide(rate, MathContext.DECIMAL64))
                        if(res != firstConvTV.text.toString()){
                            firstConvTV.removeTextChangedListener(firstTextWatcher)
                            dateText?.removeTextChangedListener(dateConvWatcher)
                            firstConvTV.setText(res)
                            firstConvTV.addTextChangedListener(firstTextWatcher)
                            dateText?.addTextChangedListener(dateConvWatcher)
                        }
                    }
                }
            }
            catch (e: Exception){
                println("yetCalc: Currency conversion failed")
            }
        }
    }

    private fun getApiResults(id: Int){
        when(id){
            R.id.firstConvField -> {
                if(firstConvTV.text!!.isNotEmpty() && firstConvTV.text!!.isNotBlank()){
                    if(pViewModel._firstcur.value != pViewModel._secondcur.value){
                        fetchApiResults(id)
                    }
                }
            }
            R.id.secondConvField -> {
                if(secondConvTV.text!!.isNotEmpty() && secondConvTV.text!!.isNotBlank()){
                    if(pViewModel._firstcur.value != pViewModel._secondcur.value){
                        fetchApiResults(id)
                    }
                }
            }
        }
    }

    private fun setupClipboardEvent(){
        firstConvField.setStartIconOnClickListener {
            parentFragment?.activity?.applicationContext?.copyToClipboard(firstConvTV.text.toString())
        }

        secondConvField.setStartIconOnClickListener {
            parentFragment?.activity?.applicationContext?.copyToClipboard(secondConvTV.text.toString())
        }
    }

    private fun pickCurrency(first: Boolean, onPicked: ((String) -> Unit)? = null){
        pViewModel.currentUnit.value = UnitType.CURRENCY
        pViewModel.first.value = first
        pViewModel.onUnitPicked = onPicked
        unitConvDialog = showUnitConvSearchDialog(requireContext(), requireActivity().applicationContext, resources.getStringArray(R.array.currencies_one).toCollection(ArrayList()), pViewModel, viewLifecycleOwner)
    }

    private fun savedCurrencies(): List<String> {
        return p_preferences.getString(SharedPrefs.CURRENCY_LIST, "").orEmpty().split(",").filter { it.isNotEmpty() }
    }

    private fun saveCurrencies(codes: List<String>){
        p_editor.putString(SharedPrefs.CURRENCY_LIST, codes.joinToString(","))
        p_editor.apply()
    }

    private fun setupCurrencyList(view: View){
        currencyList = view.findViewById(R.id.currencyList)
        currencyListInfo = view.findViewById(R.id.currencyListInfo)
        savedCurrencies().forEach { addCurrencyRow(it) }

        view.findViewById<MaterialButton>(R.id.addCurrencyButton).setOnClickListener {
            pickCurrency(first = false){ code ->
                unitConvDialog?.dismiss()
                pViewModel.onUnitPicked = null

                if(code !in savedCurrencies()){
                    saveCurrencies(savedCurrencies() + code)
                    addCurrencyRow(code)
                    updateCurrencyList()
                }
            }
        }

        // Also follows amounts that are calculated from the second field
        firstConvTV.doAfterTextChanged { updateCurrencyList() }
        dateText?.doAfterTextChanged { updateCurrencyList() }
        pViewModel._firstcur.observe(viewLifecycleOwner) { updateCurrencyList() }
    }

    private fun addCurrencyRow(code: String){
        val row = layoutInflater.inflate(R.layout.item_currency, currencyList, false)
        val badge = row.findViewById<MaterialTextView>(R.id.currencyBadge)
        val name = currencyName(code)

        badge.text = currencyFlag(code)?.takeIf { badge.paint.hasGlyph(it) } ?: code.take(1)
        row.findViewById<MaterialTextView>(R.id.currencyCode).text = code
        row.findViewById<MaterialTextView>(R.id.currencyName).apply {
            text = name
            isVisible = name != null
        }

        row.tag = code
        row.setOnClickListener {
            (row.getTag(R.id.currencyAmount) as? String)?.let { amount -> context?.applicationContext?.copyToClipboard(amount) }
        }
        row.findViewById<MaterialButton>(R.id.removeCurrency).apply {
            contentDescription = getString(R.string.remove_currency, code)
            setOnClickListener {
                saveCurrencies(savedCurrencies() - code)
                currencyList.removeView(row)
                updateCurrencyList()
            }
        }
        currencyList.addView(row)
    }

    private fun updateCurrencyList(){
        listJob?.cancel()

        val base = pViewModel._firstcur.value
        if(currencyList.childCount == 0 || base == null){
            currencyListInfo.setText(R.string.more_currencies_hint)
            return
        }

        // Shows the rates for 1 while nothing is typed
        val amount = firstConvTV.text.toString().toBigDecimalOrNull() ?: BigDecimal.ONE
        currencyListInfo.text = getString(R.string.currency_equals, formatAmount(amount), base)

        listJob = viewLifecycleOwner.lifecycleScope.launch {
            val rates = try {
                loadRates(base.lowercase(), requestedVersion())
            }
            catch (e: CancellationException){
                throw e
            }
            catch (e: Exception){
                null
            }

            for(row in currencyList.children){
                val rate = rates?.optDouble((row.tag as String).lowercase())?.takeIf { !it.isNaN() }
                val converted = rate?.let { amount.multiply(BigDecimal.valueOf(it)) }

                row.findViewById<MaterialTextView>(R.id.currencyAmount).text = converted?.let { formatAmount(it) } ?: "–"
                row.setTag(R.id.currencyAmount, converted?.let { formatConverted(it) })
            }
        }
    }

    private fun setupSelections(){
        firstConvDropField.setEndIconOnClickListener { pickCurrency(first = true) }
        firstConvDropDownField.setOnClickListener { pickCurrency(first = true) }
        secondConvDropField.setEndIconOnClickListener { pickCurrency(first = false) }
        secondConvDropDownField.setOnClickListener { pickCurrency(first = false) }

        switchUnitsButton.setOnClickListener {
            val temp = pViewModel._firstcur.value
            pViewModel._firstcur.value = pViewModel._secondcur.value
            pViewModel._secondcur.value = temp
        }

        pViewModel._firstcur.observe(viewLifecycleOwner) { newValue ->
            p_editor.putString(SharedPrefs.CURRENCY_FIRST, newValue)
            p_editor.apply()

            firstConvDropDownField.setText(newValue)
            unitConvDialog?.dismiss()

            if(isNetworkAvailable(context?.applicationContext)){
                firstConvTV.id.let { getApiResults(it) }
                secondConvTV.id.let { getApiResults(it) }
            }
            else{
                Toast.makeText(context?.applicationContext, "No Internet!", Toast.LENGTH_SHORT).show()
            }
        }

        pViewModel._secondcur.observe(viewLifecycleOwner) { newValue ->
            p_editor.putString(SharedPrefs.CURRENCY_SECOND, newValue)
            p_editor.apply()

            secondConvDropDownField.setText(newValue)
            unitConvDialog?.dismiss()

            if(isNetworkAvailable(context?.applicationContext)){
                firstConvTV.id.let { getApiResults(it) }
            }
            else{
                Toast.makeText(context?.applicationContext, "No Internet!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun textChanged(){
        firstTextWatcher = object: TextWatcher{
            override fun beforeTextChanged(p0: CharSequence?, p1: Int, p2: Int, p3: Int) {
                Log.d("Main", "beforeTextChanged")
            }

            override fun onTextChanged(p0: CharSequence?, p1: Int, p2: Int, p3: Int) {
                if(!isNetworkAvailable(context?.applicationContext)){
                    refreshFragment()
                }
                Log.d("Main", "onTextChanged")
            }

            override fun afterTextChanged(p0: Editable?) {
                try{
                    firstConvTV.id.let { getApiResults(it) }
                }catch (e: Exception){
                    Log.e("Main:", "$e")
                }
            }

        }


        secondTextWatcher = object: TextWatcher{
            override fun beforeTextChanged(p0: CharSequence?, p1: Int, p2: Int, p3: Int) {
                Log.d("Main", "beforeTextChanged")
            }

            override fun onTextChanged(p0: CharSequence?, p1: Int, p2: Int, p3: Int) {
                if(!isNetworkAvailable(context?.applicationContext)){
                    refreshFragment()
                }
                Log.d("Main", "onTextChanged")
            }

            override fun afterTextChanged(p0: Editable?) {
                try{
                    getApiResults(secondConvTV.id)
                }catch (e: Exception){
                    Log.e("Main:", "$e")
                }
            }
        }

        dateConvWatcher = object: TextWatcher{
            override fun beforeTextChanged(p0: CharSequence?, p1: Int, p2: Int, p3: Int) {
                Log.d("Main", "beforeTextChanged")
            }

            override fun onTextChanged(p0: CharSequence?, p1: Int, p2: Int, p3: Int) {
                if(!isNetworkAvailable(context?.applicationContext)){
                    refreshFragment()
                }
                Log.d("Main", "onTextChanged")
            }

            override fun afterTextChanged(p0: Editable?) {
                try{
                    getApiResults(firstConvTV.id)
                    getApiResults(secondConvTV.id)
                }catch (e: Exception){
                    Log.e("Main:", "$e")
                }
            }
        }

        firstConvTV.addTextChangedListener(firstTextWatcher)
        secondConvTV.addTextChangedListener(secondTextWatcher)
        dateText?.addTextChangedListener(dateConvWatcher)
    }
}
