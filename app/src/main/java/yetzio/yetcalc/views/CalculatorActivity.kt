package yetzio.yetcalc.views

import android.animation.ObjectAnimator
import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.View
import yetzio.yetcalc.adapters.ChoiceAdapter
import android.widget.AutoCompleteTextView
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.edit
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textview.MaterialTextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import yetzio.yetcalc.R
import yetzio.yetcalc.component.CalcResult
import yetzio.yetcalc.component.KEY_MODES
import yetzio.yetcalc.component.ResultLoader
import yetzio.yetcalc.component.argumentHint
import yetzio.yetcalc.component.continueResult
import yetzio.yetcalc.component.loadSettings
import yetzio.yetcalc.extension.ActiveExtensions
import yetzio.yetcalc.extension.ExtensionStore
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.changeSign
import yetzio.yetcalc.component.startsNewCalculation
import yetzio.yetcalc.config.CalcBaseActivity
import yetzio.yetcalc.dialogs.showSolutions
import yetzio.yetcalc.enums.AngleMode
import yetzio.yetcalc.models.CalcViewModel
import yetzio.yetcalc.utils.getScreenOrientation
import yetzio.yetcalc.utils.hideLayoutWithAnimationF
import yetzio.yetcalc.utils.setVibOnClick
import yetzio.yetcalc.utils.showLayoutWithAnimationF
import yetzio.yetcalc.widget.CalcText
import yetzio.yetcalc.widget.CalcTextListener
import kotlin.math.abs

class CalculatorActivity : CalcBaseActivity(), View.OnClickListener {
    private lateinit var mviewModel: CalcViewModel
    private lateinit var extensions: ActiveExtensions
    private val mCoroutineScope = CoroutineScope(Dispatchers.Main)
    private val IOCoroutineScope = CoroutineScope(Dispatchers.IO)
    private var variable_charlist = ArrayList<String>()

    private lateinit var settingsButton: MaterialButton

    private lateinit var histLauncher: ActivityResultLauncher<Intent>
    private var settingsOnPause: Map<String, *>? = null

    private lateinit var textexpression: CalcText
    private lateinit var textres: MaterialTextView
    private var result: String = ""
    private var solutions: CalcResult.Solutions? = null
    private val resultLoader = ResultLoader(mCoroutineScope){ Calc.evaluate(it) }

    // Buttons list
    private var button_list = ArrayList<MaterialButton>()

    // Buttons - All
    private lateinit var gradbt: MaterialButton
    private lateinit var lambertW0bt: MaterialButton
    private lateinit var histOthBt: MaterialButton

    private lateinit var anglebt: MaterialButton
    private lateinit var othconstbt: MaterialButton
    private lateinit var varBt: MaterialButton

    private lateinit var varSelector: TextInputLayout
    private lateinit var calcModeSelector: TextInputLayout

    private lateinit var angleconvbt: MaterialButton
    private lateinit var factbt: MaterialButton
    private lateinit var sinbt: MaterialButton
    private lateinit var cosbt: MaterialButton
    private lateinit var tanbt: MaterialButton
    private lateinit var ebt: MaterialButton
    private lateinit var lnbt: MaterialButton
    private lateinit var logbt: MaterialButton

    // Buttons - Normal Buttons
    private lateinit var sqrootbt: MaterialButton
    private lateinit var pibt: MaterialButton
    private lateinit var leftbracbt: MaterialButton
    private lateinit var rightbracbt: MaterialButton
    private lateinit var commabt: MaterialButton
    private lateinit var spacebt: MaterialButton
    private lateinit var acbt: MaterialButton
    private lateinit var powerbt: MaterialButton
    private lateinit var percentbt: MaterialButton
    private lateinit var dividebt: MaterialButton
    private lateinit var mulbt: MaterialButton
    private lateinit var minusbt: MaterialButton
    private lateinit var plusbt: MaterialButton
    private lateinit var equalbt: MaterialButton
    private lateinit var bkspacebt: MaterialButton
    private lateinit var num7bt: MaterialButton
    private lateinit var num8bt: MaterialButton
    private lateinit var num9bt: MaterialButton
    private lateinit var num4bt: MaterialButton
    private lateinit var num5bt: MaterialButton
    private lateinit var num6bt: MaterialButton
    private lateinit var num1bt: MaterialButton
    private lateinit var num2bt: MaterialButton
    private lateinit var num3bt: MaterialButton
    private lateinit var num0bt: MaterialButton
    private lateinit var pointbt: MaterialButton

    private lateinit var angleViewbt: MaterialButton

    // Drop Misc Buttons
    private lateinit var num0second: MaterialButton
    private lateinit var point0second: MaterialButton
    private lateinit var equalbtsecond: MaterialButton

    // Drop Container
    private lateinit var dropContainer: FrameLayout
    private lateinit var dropLineContainer: LinearLayout
    private lateinit var dropImgView: ImageView

    // Main Containers - Portrait
    private lateinit var droppedBtnLyt: FrameLayout
    private lateinit var mainbuttonlyt: FrameLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        initCalculationPrefs()

        mviewModel = ViewModelProvider(this)[CalcViewModel::class.java]
        mviewModel.hapticPref = preferences.getBoolean(SharedPrefs.HAPTICKEY, true)

        modeSelector = findViewById(R.id.modeselector)
        setupModeSelector()

        angleViewbt = findViewById(R.id.currentAngleView)
        settingsButton = findViewById(R.id.settingsButton)

        textexpression = findViewById(R.id.textexpression)
        textexpression.showSoftInputOnFocus = false

        textexpression.addListener(object: CalcTextListener{
            // evaluates expression on paste event
            override fun onUpdate() {
                evaluate_expr()
            }

            override fun onCutText() {
                if(textexpression.text?.isNotEmpty()!!){
                    evaluate_expr()
                }
                else{
                    textres.setText("")
                    result = textres.text.toString()
                }
            }

            override fun onSolve(selectedText: String): String {
                return runBlocking {
                    val result = withContext(Dispatchers.Default) {
                        Calc.evaluate(selectedText)
                    }
                    result.shown ?: getString((result as CalcResult.Error).message)
                }
            }
        })

        val fontPref = preferences.getBoolean(SharedPrefs.SYSFONTCALCKEY, false)
        if(fontPref){
            textexpression.typeface = Typeface.DEFAULT
        }

        textres = findViewById(R.id.textres)
        setupDisplay(textexpression, textres)
        textres.setOnClickListener { solutions?.let(::openSolutions) }

        if(getScreenOrientation(applicationContext) == Configuration.ORIENTATION_PORTRAIT){
            dropContainer = findViewById(R.id.dropContainer)
            dropImgView = findViewById(R.id.dropArrow)
            droppedBtnLyt = findViewById(R.id.altButtonContainer)
            mainbuttonlyt = findViewById(R.id.buttonContainer)

            dropLineContainer = findViewById(R.id.dropLineContainer)

            var rotAnimator = ObjectAnimator()
            rotAnimator.setDuration(1000)

            dropContainer.setOnClickListener { view ->

                if (!droppedBtnLyt.isVisible) {
                    rotAnimator = ObjectAnimator.ofFloat(dropImgView, "rotation", 0f, 180f)
                    rotAnimator.start()
                    hideLayoutWithAnimationF(mainbuttonlyt, dropLineContainer, mainbuttonlyt, droppedBtnLyt)
                    showLayoutWithAnimationF(droppedBtnLyt, dropLineContainer)
                } else {
                    rotAnimator = ObjectAnimator.ofFloat(dropImgView, "rotation", 180f, 0f)
                    rotAnimator.start()
                    hideLayoutWithAnimationF(droppedBtnLyt, dropLineContainer, mainbuttonlyt, droppedBtnLyt)
                    showLayoutWithAnimationF(mainbuttonlyt, dropLineContainer)
                }
            }

            num0second = findViewById(R.id.numberzerosecond)
            point0second = findViewById(R.id.pointbuttonsecond)
            equalbtsecond = findViewById(R.id.equalopsecond)

            button_list.addAll(arrayListOf(num0second, point0second, equalbtsecond))
        }

        anglebt = findViewById(R.id.anglebutton)
        othconstbt = findViewById(R.id.otherconstbutton)

        gradbt = findViewById(R.id.gradbutton)
        lambertW0bt = findViewById(R.id.lambertWzerobutton)

        setupVarModeSelector()

        // Register buttons
        sqrootbt = findViewById(R.id.sqrtbutton)
        pibt = findViewById(R.id.pibutton)
        leftbracbt = findViewById(R.id.leftbracbutton)
        rightbracbt = findViewById(R.id.rightbracbutton)
        acbt = findViewById(R.id.acbutton)
        powerbt = findViewById(R.id.powerbutton)
        percentbt = findViewById(R.id.percentbutton)
        dividebt = findViewById(R.id.divideop)
        mulbt = findViewById(R.id.mulop)
        minusbt = findViewById(R.id.minusop)
        plusbt = findViewById(R.id.plusop)
        equalbt = findViewById(R.id.equalop)
        bkspacebt = findViewById(R.id.backspacebutton)

        num7bt = findViewById(R.id.numberseven)
        num8bt = findViewById(R.id.numbereight)
        num9bt = findViewById(R.id.numbernine)
        num4bt = findViewById(R.id.numberfour)
        num5bt = findViewById(R.id.numberfive)
        num6bt = findViewById(R.id.numbersix)
        num1bt = findViewById(R.id.numberone)
        num2bt = findViewById(R.id.numbertwo)
        num3bt = findViewById(R.id.numberthree)
        num0bt = findViewById(R.id.numberzero)
        pointbt = findViewById(R.id.pointbutton)
        histOthBt = findViewById(R.id.histOthBt)

        commabt = findViewById(R.id.commabutton)
        spacebt = findViewById(R.id.spacebutton)
        angleconvbt = findViewById(R.id.angleconvbutton)
        factbt = findViewById(R.id.factbutton)
        sinbt = findViewById(R.id.sinbutton)
        cosbt = findViewById(R.id.cosbutton)
        tanbt = findViewById(R.id.tanbutton)
        ebt = findViewById(R.id.eulernumbutton)
        lnbt = findViewById(R.id.naturallogbt)
        logbt = findViewById(R.id.commonlogbt)

        // Add buttons to button list
        button_list.addAll(arrayListOf(sqrootbt, pibt, leftbracbt,
            rightbracbt, acbt, powerbt,
            percentbt, dividebt, mulbt,
            minusbt, plusbt, equalbt,
            bkspacebt, num7bt, num8bt,
            num9bt, num4bt, num5bt,
            num6bt, num1bt, num2bt,
            num3bt, num0bt, pointbt,
            angleViewbt, settingsButton, commabt, spacebt,
            varBt, anglebt, gradbt,
            lambertW0bt, angleconvbt, factbt,
            sinbt, cosbt, tanbt,
            ebt, othconstbt, lnbt,
            logbt, histOthBt, findViewById(R.id.signbutton)))

        setupCalcModeSelector()
        calcModeSelector.editText?.let(::fitModeName)

        // Set on click listener for every button
        setOnClickListeners()

        setOnLongClickListeners()

        restoreModesAndConfiguration(savedInstanceState)

        histLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val data: Intent? = result.data
                if (data != null) {
                    if(data.hasExtra("expression")){
                        addExpression(data.getStringExtra("expression").toString())
                        evaluate_expr()
                    }
                    else if(data.hasExtra("result")){
                        addExpression(data.getStringExtra("result").toString())
                        evaluate_expr()
                    }
                }
            }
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

    override fun onPause() {
        super.onPause()
        val expression = textexpression.text.toString()

        preferences.edit {
            putString(SharedPrefs.CALCEXPR, expression)
            putBoolean(SharedPrefs.CALCEXPRISRESULT, expression == mviewModel.lastResult)
            putString(SharedPrefs.CALCANGLEMODE, mviewModel.angleMode.name)
        }
        settingsOnPause = preferences.all
    }

    // Settings and extensions can also be changed from another mode, while this screen waits behind it
    override fun onResume() {
        super.onResume()
        if(settingsOnPause != null && settingsOnPause != preferences.all) applySettings()
    }

    private fun applySettings(){
        val newFontPref = preferences.getBoolean(SharedPrefs.SYSFONTCALCKEY, false)
        if(newFontPref){
            textexpression.typeface = Typeface.DEFAULT
        }
        else{
            val customFont = ResourcesCompat.getFont(this, R.font.nunitosans)
            textexpression.typeface = customFont
        }
        setupDisplay(textexpression, textres)

        mviewModel.hapticPref = preferences.getBoolean(SharedPrefs.HAPTICKEY, true)
        initCalculationPrefs()
        setupCalcModeSelector()

        if(textexpression.text!!.isNotEmpty())
            evaluate_expr()
    }

    // Every mode switch creates a new activity, so the expression has to be brought back
    private fun restoreExpression(){
        val expression = preferences.getString(SharedPrefs.CALCEXPR, "").toString()
        if(expression.isEmpty()) return

        if(preferences.getString(SharedPrefs.CALCANGLEMODE, null) == AngleMode.RADIAN.name){
            mviewModel.angleMode = AngleMode.RADIAN
        }

        textexpression.setText(expression)
        textexpression.setSelection(expression.length)

        if(preferences.getBoolean(SharedPrefs.CALCEXPRISRESULT, false)){
            mviewModel.lastResult = expression
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(getString(R.string.text_res), textres.text.toString())

        super.onSaveInstanceState(outState)
    }

    private fun restoreModesAndConfiguration(savedInstanceState: Bundle?){
        if(savedInstanceState != null){
            textres.text = savedInstanceState.getString(getString(R.string.text_res))
            result = textres.text.toString()
        }
        else{
            restoreExpression()
        }
        Calc.angleMode = mviewModel.angleMode

        if(mviewModel.angleMode == AngleMode.DEGREE){
            angleViewbt.setText(R.string.degreetext)
            setAngleButtonsFirstMode()
        }
        else if(mviewModel.angleMode == AngleMode.RADIAN){
            angleViewbt.setText(R.string.radiantext)
            setAngleButtonsSecondMode()
        }

    }

    // Only the texts are brought back, not what was calculated from them
    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        val expression = textexpression.text.toString()
        if(expression.isEmpty() || expression == mviewModel.lastResult) return

        if(savedInstanceState == null) evaluate_expr()
        else resultLoader.load(expression){ solutions = it as? CalcResult.Solutions }
    }

    private fun setAngleButtonsFirstMode(){
        anglebt.setText(AngleMode.RADIAN.str)
        angleconvbt.setText(getString(R.string.radconvtext))
    }

    private fun setAngleButtonsSecondMode(){
        anglebt.setText(AngleMode.DEGREE.str)
        angleconvbt.setText(getString(R.string.degconvtext))
    }

    private fun initCalculationPrefs(){
        extensions = ExtensionStore.get(this)
        Calc.library = extensions.library
        Calc.loadSettings(preferences)
    }

    private fun setupVarModeSelector(){
        varBt = findViewById(R.id.varbutton)

        varSelector = findViewById(R.id.varModeDropdown)
        variable_charlist.addAll(getString(R.string.alphabets).split(",") as ArrayList<String>)
        val specialSymList = getString(R.string.specialsym).split(",") as ArrayList<String>

        variable_charlist.addAll(specialSymList)

        val varTV = (varSelector.editText as? AutoCompleteTextView)

        val varadapter = ChoiceAdapter(this, R.layout.list_item_alt, variable_charlist)
        varTV?.setAdapter(varadapter)

        varTV?.setOnItemClickListener { parent, view, position, id ->
            val selectedItem = varadapter.getItem(position)

            varBt.text = selectedItem
            mviewModel.varModePos = position
            varTV.setText(selectedItem, false)
        }

        if(mviewModel.varModePos != null){
            varBt.text = variable_charlist[mviewModel.varModePos!!]
            varTV?.setText(variable_charlist[mviewModel.varModePos!!], false)
        }
        else{
            varTV?.setText("x", false)
        }
    }

    private fun setupCalcModeSelector(){
        calcModeSelector = findViewById(R.id.calcmodeDropdown)
        val calcModeTV = calcModeSelector.editText as? AutoCompleteTextView

        // The list says what each mode is for, there is no space for that in the closed box
        val titles = keyModes.map { "${it.name}  ${it.title ?: getString(it.titleId)}" }
        calcModeTV?.setAdapter(ChoiceAdapter(this, R.layout.list_item_alt, titles))
        calcModeTV?.dropDownWidth = (280 * resources.displayMetrics.density).toInt()

        calcModeTV?.setOnItemClickListener { _, _, position, _ ->
            mviewModel.keyMode = position
            calcModeTV.setText(keyModes[position].name, false)
            setFunctionKeys()
        }

        if(mviewModel.keyMode !in keyModes.indices) mviewModel.keyMode = 0
        calcModeTV?.setText(keyModes[mviewModel.keyMode].name, false)
        setFunctionKeys()
    }

    // Small phones have little space next to the arrow, and names like 10TH must not break
    private fun fitModeName(name: TextView){
        // Not setSingleLine(), which sets the text again
        name.maxLines = 1
        name.setHorizontallyScrolling(true)
        val size = name.textSize
        name.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val space = name.width - name.compoundPaddingLeft - name.compoundPaddingRight
            val needed = TextPaint(name.paint).apply { textSize = size }.measureText(name.text.toString())
            val fitting = if(needed > space && space > 0) size * space / needed * 0.98f else size
            if(abs(fitting - name.textSize) > 0.5f) name.post { name.setTextSize(TypedValue.COMPLEX_UNIT_PX, fitting) }
        }
    }

    // Extensions can add modes to the ones of the app
    private val keyModes get() = KEY_MODES + extensions.keyModes

    private val functionKeys get() = listOf(sqrootbt, othconstbt, factbt, sinbt, cosbt, tanbt, ebt, lnbt, logbt)

    private fun setFunctionKeys(){
        for((button, key) in functionKeys.zip(keyModes[mviewModel.keyMode].keys)) button.text = key.label
    }

    fun setOnClickListeners(){
        for (bt in button_list){
            bt.setOnClickListener(this)
        }
    }

    private fun setOnLongClickListeners() {
        bkspacebt.setOnLongClickListener {
            if(mviewModel.hapticPref){
                bkspacebt.isHapticFeedbackEnabled = true
            }
            else{
                bkspacebt.isHapticFeedbackEnabled = false
            }
            clearFields()
            true
        }

        // Between several equations
        commabt.setOnLongClickListener {
            it.isHapticFeedbackEnabled = mviewModel.hapticPref
            addExpression(";")
            evaluate_expr()
            true
        }

        // = calculates, so the sign for equations needs another way
        for(button in listOf(R.id.equalop, R.id.equalopsecond)) findViewById<View>(button)?.setOnLongClickListener {
            it.isHapticFeedbackEnabled = mviewModel.hapticPref
            addExpression(getString(R.string.equalop))
            evaluate_expr()
            true
        }
    }

    private fun clearFields() {
        resultLoader.cancel()
        mviewModel.lastResult = null
        textexpression.setText("")
        textres.setText("")
        result = textres.text.toString()
        solutions = null
    }

    private fun evaluate_expr(){
        val expression = textexpression.text.toString()
        resultLoader.load(expression){ res ->
            // Unfinished input is usually invalid, errors are only shown on =
            val isNew = res.shown?.replace(" ", "") != expression.replace(" ", "")
            solutions = res as? CalcResult.Solutions
            result = if(isNew) res.shown ?: "" else ""
            textres.text = result.ifEmpty { hint() ?: "" }
        }
    }

    // The arguments of the function that is being typed, with the current one in bold
    private fun hint(): CharSequence? {
        val hint = argumentHint(textexpression.text.toString(), textexpression.selectionEnd) ?: return null
        val text = SpannableStringBuilder("${hint.function}(")
        for((i, argument) in hint.arguments.withIndex()){
            if(i > 0) text.append(", ")
            val start = text.length
            text.append(argument)
            if(i == hint.current) text.setSpan(StyleSpan(Typeface.BOLD), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return text.append(")")
    }

    private fun openSolutions(solutions: CalcResult.Solutions){
        showSolutions(this, textexpression.text.toString(), solutions){ value ->
            textexpression.setText(value)
            textexpression.setSelection(value.length)
            mviewModel.lastResult = null
            evaluate_expr()
        }
    }

    override fun onClick(view: View?) {
        val buttonId = view?.id

        if(buttonId!= null){
            if(getScreenOrientation(this) == Configuration.ORIENTATION_PORTRAIT){
                portraitButtonHandler(buttonId)
            }
            else{
                normalButtonHandler(buttonId)
            }
        }

        setVibOnClick(applicationContext)
    }

    private fun angleModeSetter(){
        if(mviewModel.angleMode == AngleMode.DEGREE){
            mviewModel.angleMode= AngleMode.RADIAN
            Calc.angleMode = mviewModel.angleMode
            angleViewbt.setText(mviewModel.angleMode.str)

            setAngleButtonsSecondMode()
        }
        else{
            mviewModel.angleMode = AngleMode.DEGREE
            Calc.angleMode = mviewModel.angleMode
            angleViewbt.setText(mviewModel.angleMode.str)

            setAngleButtonsFirstMode()
        }

        if(textexpression.text!!.isNotEmpty())
            evaluate_expr()
    }

    private fun addExpression(ex: String){
        val expression = textexpression.text.toString()
        val continued = if(isUntouchedResult()) continueResult(expression, ex) else null
        if(continued != null){
            mviewModel.lastResult = null
            textexpression.setText(continued)
            textexpression.setSelection(continued.length)
            return
        }

        if(shouldStartNewCalculation(ex)){
            textexpression.setText("")
        }
        mviewModel.lastResult = null

        val start = Math.max(textexpression.selectionStart, 0)
        val end = Math.max(textexpression.selectionEnd, 0)
        textexpression.text?.replace(Math.min(start, end), Math.max(start, end), ex, 0, ex.length)
    }

    private fun shouldStartNewCalculation(ex: String): Boolean {
        return isUntouchedResult()
                && startsNewCalculation(ex)
                && !preferences.getBoolean(SharedPrefs.APPENDTORESULTKEY, false)
    }

    private fun isUntouchedResult(): Boolean {
        val expression = textexpression.text.toString()
        return expression.isNotEmpty() && expression == mviewModel.lastResult && textexpression.selectionStart == expression.length
    }

    private fun switchSign(){
        val expression = textexpression.text.toString()
        val isResult = expression.isNotEmpty() && expression == mviewModel.lastResult
        val changed = changeSign(expression, if(isResult) expression.length else textexpression.selectionEnd)

        textexpression.setText(changed.text)
        textexpression.setSelection(changed.cursor)

        if(isResult){
            // Still a result, so a number typed next starts a new calculation
            mviewModel.lastResult = changed.text
            result = changed.text
            textres.text = textres.text.toString().let { if(it.isEmpty()) it else changeSign(it, 1).text }
        }
        else{
            mviewModel.lastResult = null
            evaluate_expr()
        }
    }

    private fun setResult(){
        val expression = textexpression.text.toString()
        if(expression.isEmpty() || expression == mviewModel.lastResult) return

        resultLoader.loadNow(expression){ res ->
            when(res){
                is CalcResult.Value -> commitResult(expression, res.text, res.fraction)
                is CalcResult.Formula -> commitResult(expression, res.text, null)
                is CalcResult.Solutions -> {
                    IOCoroutineScope.launch { Calc.addToHistory(expression, res.shown) }
                    solutions = res
                    result = res.shown
                    textres.text = result
                    if(res.lines.sumOf { it.size } > 1) openSolutions(res)
                }
                is CalcResult.Error -> {
                    textres.setText(res.message)
                    result = ""
                }
            }
        }
    }

    private fun commitResult(expression: String, resultText: String, fraction: String?){
        IOCoroutineScope.launch {
            Calc.addToHistory(expression, resultText)
        }

        val showFraction = preferences.getBoolean(SharedPrefs.SHOWFRACTIONKEY, true)

        textexpression.setText(resultText)
        textres.text = if(showFraction) fraction ?: "" else ""
        textexpression.setSelection(textexpression.text!!.length)

        val leftjustres = preferences.getBoolean(SharedPrefs.LEFTJUSTRES, true)

        if (leftjustres) {
            textexpression.scrollToStart()
        }

        result = resultText
        mviewModel.lastResult = resultText
    }

    private fun portraitButtonHandler(id: Int){
        when(id){
            R.id.numberzerosecond -> {
                addExpression(getString(R.string.zero_text))
                evaluate_expr()
            }
            R.id.pointbuttonsecond -> {
                addExpression(getString(R.string.point_text))
                evaluate_expr()
            }
            R.id.equalopsecond -> {
                setResult()
            }
            else -> {
                normalButtonHandler(id)
            }
        }
    }

    private fun normalButtonHandler(id: Int){
        handleNormalButtons(id)
        handleGeneralButtons(id)
        handleNumberButtons(id)
    }

    private fun handleNormalButtons(id: Int){
        when(id){
            R.id.anglebutton -> {
                angleModeSetter()
            }
            R.id.commabutton -> {
                addExpression(getString(R.string.commachar))
                evaluate_expr()
            }
            R.id.spacebutton -> {
                addExpression(getString(R.string.spacechar))
                evaluate_expr()
            }
            R.id.varbutton -> {
                addExpression(varBt.text.toString())
                evaluate_expr()
            }
            R.id.sqrtbutton, R.id.otherconstbutton, R.id.factbutton, R.id.sinbutton, R.id.cosbutton, R.id.tanbutton,
            R.id.eulernumbutton, R.id.naturallogbt, R.id.commonlogbt -> {
                val place = functionKeys.indexOfFirst { it.id == id }
                addExpression(keyModes[mviewModel.keyMode].keys[place].input)
                evaluate_expr()
            }
            R.id.angleconvbutton -> {
                if(mviewModel.angleMode == AngleMode.DEGREE){
                    addExpression(getString(R.string.rad_func))
                    evaluate_expr()
                }
                else{
                    addExpression(getString(R.string.deg_func))
                    evaluate_expr()
                }
            }
            R.id.gradbutton -> {
                addExpression(getString(R.string.grad_func))
                evaluate_expr()
            }
            R.id.lambertWzerobutton -> {
                addExpression(getString(R.string.lambwzero_func))
                evaluate_expr()
            }
        }
    }

    fun handleGeneralButtons(id: Int){
        when(id){
            R.id.histOthBt -> {
                val hisintent = Intent(this, HistoryActivity::class.java)
                histLauncher.launch(hisintent)
            }
            R.id.currentAngleView -> {
                angleModeSetter()
            }
            R.id.settingsButton -> {
                val settingsIntent = Intent(this, SettingsActivity::class.java)
                startActivity(settingsIntent)
            }
            R.id.leftbracbutton -> {
                addExpression(getString(R.string.leftbracket))
                evaluate_expr()
            }
            R.id.rightbracbutton -> {
                addExpression(getString(R.string.rightbracket))
                evaluate_expr()
            }
            R.id.signbutton -> {
                switchSign()
            }
            R.id.pibutton -> {
                addExpression(getString(R.string.pi_text))
                evaluate_expr()
            }
            R.id.acbutton -> {
                clearFields()
            }
            R.id.powerbutton -> {
                addExpression(getString(R.string.power_text))
                evaluate_expr()
            }
            R.id.percentbutton -> {
                addExpression(getString(R.string.percent_bttext))
                evaluate_expr()
            }
            R.id.divideop -> {
                addExpression(getString(R.string.divide_expr))
                evaluate_expr()
            }
            R.id.mulop -> {
                addExpression(getString(R.string.mul_expr))
                evaluate_expr()
            }
            R.id.minusop -> {
                addExpression(getString(R.string.minusop))
                evaluate_expr()
            }
            R.id.plusop -> {
                addExpression(getString(R.string.plusop))
                evaluate_expr()
            }
            R.id.pointbutton -> {
                addExpression(getString(R.string.point_text))
                evaluate_expr()
            }
            R.id.equalop -> {
                setResult()
            }
            R.id.backspacebutton -> {
                val cursorPos = textexpression.selectionStart - 1
                val textexprstr = textexpression.text.toString()
                mviewModel.lastResult = null

                if(textexprstr.isNotEmpty()){
                    try {
                        if(textexpression.hasSelection()){
                            addExpression("")
                        }
                        else{
                            val rem1 = textexprstr.substring(0, cursorPos)
                            val rem2 = textexprstr.substring(cursorPos+1)
                            textexpression.setText(rem1 + rem2)
                            textexpression.setSelection(cursorPos)
                        }

                        if(textexpression.text.toString().isNotEmpty()){
                            evaluate_expr()
                        }
                        else{
                            textres.setText("")
                            result = textres.text.toString()
                        }
                    }catch (e: Exception){
                        println("LOG: ATBKSPACE ${e.message}")
                    }
                }
            }
        }
    }

    private fun handleNumberButtons(id: Int){
        when(id){
            R.id.numberseven -> {
                addExpression(getString(R.string.numberseven))
                evaluate_expr()
            }
            R.id.numbereight -> {
                addExpression(getString(R.string.numbereight))
                evaluate_expr()
            }
            R.id.numbernine -> {
                addExpression(getString(R.string.numbernine))
                evaluate_expr()
            }
            R.id.numberfour -> {
                addExpression(getString(R.string.numberfour))
                evaluate_expr()
            }
            R.id.numberfive -> {
                addExpression(getString(R.string.numberfive))
                evaluate_expr()
            }
            R.id.numbersix -> {
                addExpression(getString(R.string.numbersix))
                evaluate_expr()
            }
            R.id.numberone -> {
                addExpression(getString(R.string.numberone))
                evaluate_expr()
            }
            R.id.numbertwo -> {
                addExpression(getString(R.string.numbertwo))
                evaluate_expr()
            }
            R.id.numberthree -> {
                addExpression(getString(R.string.numberthree))
                evaluate_expr()
            }
            R.id.numberzero -> {
                addExpression(getString(R.string.zero_text))
                evaluate_expr()
            }
        }
    }
}