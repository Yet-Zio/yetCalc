package yetzio.yetcalc.views

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.addCallback
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputLayout
import java.text.DecimalFormatSymbols
import java.util.Currency
import java.util.Locale
import yetzio.yetcalc.R
import yetzio.yetcalc.config.CalcBaseActivity
import yetzio.yetcalc.config.CalcView
import yetzio.yetcalc.dialogs.ListSheet
import yetzio.yetcalc.dialogs.colorButtons
import yetzio.yetcalc.engine.MathError
import yetzio.yetcalc.extension.ActiveExtensions
import yetzio.yetcalc.extension.ExtensionStore
import yetzio.yetcalc.extension.FieldType
import yetzio.yetcalc.extension.Tool
import yetzio.yetcalc.extension.ToolField
import yetzio.yetcalc.extension.calculate
import yetzio.yetcalc.extension.extensionIcon
import yetzio.yetcalc.extension.fieldNumber
import yetzio.yetcalc.models.ToolsViewModel
import yetzio.yetcalc.tools.Ask
import yetzio.yetcalc.tools.Asked
import yetzio.yetcalc.tools.Findable
import yetzio.yetcalc.tools.FoundTools
import yetzio.yetcalc.tools.SavedTool
import yetzio.yetcalc.tools.SavedTools
import yetzio.yetcalc.tools.TEMPLATES
import yetzio.yetcalc.tools.askWords
import yetzio.yetcalc.tools.customTool
import yetzio.yetcalc.tools.findTools
import yetzio.yetcalc.tools.parseTools
import yetzio.yetcalc.tools.wordList
import yetzio.yetcalc.tools.writeTools
import yetzio.yetcalc.utils.getThemeColor

/** Small calculations with names: templates, tools made from a sentence or a formula, and the tools of extensions. */
class ToolsActivity : CalcBaseActivity() {
    private lateinit var viewModel: ToolsViewModel
    private lateinit var extensions: ActiveExtensions
    private lateinit var saved: SavedTools
    private lateinit var content: LinearLayout
    private lateinit var scroll: NestedScrollView
    private lateinit var askText: EditText
    private val back by lazy { onBackPressedDispatcher.addCallback(this, false) { close() } }

    /** The mode of an extension that this screen shows, or null for all tools. */
    private val extensionMode get() = extensions.modes.find { it.id == intent.getStringExtra(EXTENSION_MODE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        currentView = CalcView.TOOLS
        super.onCreate(savedInstanceState)
        extensions = ExtensionStore.get(this)
        currentExtensionMode = extensionMode?.id
        setContentView(R.layout.activity_tools)
        modeSelector = findViewById(R.id.modeselector)
        setupModeSelector()
        findViewById<View>(R.id.settingsButton).setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }

        viewModel = ViewModelProvider(this)[ToolsViewModel::class.java]
        saved = SavedTools(preferences, extensions.definitions)
        content = findViewById(R.id.toolsContent)
        scroll = findViewById(R.id.toolsScroll)
        askText = findViewById(R.id.askText)

        findViewById<View>(R.id.askModel).setOnClickListener { askModel() }
        findViewById<View>(R.id.askButton).setOnClickListener { ask() }
        askText.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_GO || action == EditorInfo.IME_NULL) ask()
            true
        }
        // The keyboard shows its own key instead of a line break, but long sentences still get several lines
        askText.setRawInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        askText.doAfterTextChanged {
            // Typing a word shows the tools it fits
            if (viewModel.tool == null && extensionMode == null && find().tools.map { it.name } != shownNames) show()
        }
        back
        observeModel()
    }

    override fun onResume() {
        // Extensions can change in the settings. The list of modes is made after this, and needs to know which one is open
        val now = ExtensionStore.get(this)
        if (now !== extensions) {
            extensions = now
            saved = SavedTools(preferences, now.definitions)
            currentExtensionMode = extensionMode?.id
        }
        super.onResume()
        show()
    }

    override fun onPause() {
        super.onPause()
        if (viewModel.isSaved) viewModel.tool?.let { saved.save(SavedTool(it, viewModel.values)) }
    }

    private fun show() {
        val tool = viewModel.tool
        findViewById<View>(R.id.askBar).isVisible = tool == null && extensionMode == null
        back.isEnabled = tool != null
        content.removeAllViews()
        if (tool == null) showList() else showTool(tool)
    }

    private fun open(tool: Tool, values: Map<String, String> = emptyMap(), isSaved: Boolean = false, question: String? = null, isFromModel: Boolean = false) {
        hideKeyboard()
        viewModel.scroll = scroll.scrollY
        viewModel.tool = tool
        viewModel.values = values
        viewModel.isSaved = isSaved
        viewModel.question = question
        viewModel.isFromModel = isFromModel
        show()
        scroll.scrollTo(0, 0)
    }

    private fun close() {
        hideKeyboard()
        if (viewModel.isSaved) viewModel.tool?.let { saved.save(SavedTool(it, viewModel.values)) }
        viewModel.tool = null
        show()
        scroll.post { scroll.scrollTo(0, viewModel.scroll) }
    }

    private fun hideKeyboard() {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(content.windowToken, 0)
        askText.clearFocus()
    }

    // ---- The list ----

    private val ownCards get() = saved.all.map { item ->
        val first = item.tool.calculate(item.values, extensions.definitions).firstOrNull()
        val text = first?.text?.let { "${first.result.label}: ${withUnit(it, first.result.unit)}" } ?: item.tool.description
        Card(item.tool.name, text, extensionIcon(item.tool.icon, R.drawable.ic_bookmark_24)) { open(item.tool, item.values, true) }
    }

    private val extensionCards get() = extensions.tools.map { Card(it.name, it.description, extensionIcon(it.icon)) { open(it) } }

    private val templateCards: List<Card> get() {
        val usesMiles = Locale.getDefault().country in listOf("US", "GB", "LR", "MM")
        return TEMPLATES.filter { it.isImperial == null || it.isImperial == usesMiles }.map { template ->
            Card(getString(template.name), getString(template.description), template.icon, wordList(getString(template.words))) { open(template.tool(currency, ::getString)) }
        }
    }

    /** The names of the tools that the text above the list found. */
    private var shownNames = emptyList<String>()

    /** Tools for the words above the list. */
    private fun find(): FoundTools<Card> {
        val text = askText.text.toString()
        return findTools(text, (ownCards + extensionCards + templateCards).map { Findable(it, it.name, it.text, it.words) }, commonWords)
    }

    /** Words like "of" and "cost" say little about what a question is about. */
    private val commonWords by lazy {
        listOf(R.string.ask_hint_from, R.string.ask_hint_to, R.string.ask_hint_of, R.string.ask_hint_people, R.string.ask_hint_cost).flatMap { wordList(getString(it)) } +
            askWords().math.filterValues { it.isEmpty() }.keys
    }

    private fun showList() {
        val mode = extensionMode
        if (mode != null) return cards(mode.tools.map { Card(it.name, it.description, extensionIcon(it.icon)) { open(it) } })

        val found = find().tools
        shownNames = found.map { it.name }
        if (found.isNotEmpty()) {
            title(R.string.tool_found)
            return cards(found + Card(getString(R.string.tool_show_all), "", R.drawable.round_close_24) { askText.setText("") })
        }
        val own = ownCards
        if (own.isNotEmpty()) {
            title(R.string.tool_mine)
            cards(own)
        }
        if (extensions.tools.isNotEmpty()) {
            title(R.string.tool_from_extensions)
            cards(extensionCards)
        }
        title(R.string.tool_templates)
        cards(listOf(Card(getString(R.string.tool_own), getString(R.string.tool_own_about), R.drawable.ic_plus_24) { edit(null) }, aiCard) + templateCards)
    }

    private val aiCard get() = Card(getString(R.string.ask_ai), getString(if (viewModel.hasModel) R.string.ask_ai_about else R.string.ask_ai_optional), R.drawable.ic_spark_24) { askModel() }

    private class Card(val name: String, val text: String, @DrawableRes val icon: Int, val words: List<String> = emptyList(), val onClick: () -> Unit)

    private fun title(@StringRes text: Int) {
        val view = layoutInflater.inflate(R.layout.item_tool_title, content, false) as TextView
        view.setText(text)
        content.addView(view)
    }

    private fun cards(cards: List<Card>) {
        val config = resources.configuration
        // Cards need more space with a large font
        val columns = (config.screenWidthDp / (175 * config.fontScale)).toInt().coerceIn(1, 4)
        val gap = (4 * resources.displayMetrics.density).toInt()
        for (group in cards.chunked(columns)) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false }
            for (card in group) {
                val view = layoutInflater.inflate(R.layout.item_tool_card, row, false)
                view.findViewById<TextView>(R.id.cardName).text = card.name
                view.findViewById<TextView>(R.id.cardText).apply { text = card.text; isVisible = card.text.isNotEmpty() }
                view.findViewById<ImageView>(R.id.cardIcon).setImageResource(card.icon)
                view.setOnClickListener { card.onClick() }
                row.addView(view, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { setMargins(gap, gap, gap, gap) })
            }
            repeat(columns - group.size) { row.addView(View(this), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { setMargins(gap, 0, gap, 0) }) }
            content.addView(row)
        }
    }

    // ---- Questions ----

    private val currency get() = currencySymbol(this)

    /** Looks for a calculation or a tool. The model is only asked when the user wants it. */
    private fun ask() {
        val sentence = askText.text.toString().trim()
        if (sentence.isEmpty()) return
        val asked = reader().read(sentence)
        val found = if (asked == null) find() else FoundTools(emptyList(), false)
        when {
            asked != null -> answer(asked, sentence, false)
            found.isSure && (found.tools.size == 1 || found.tools[0].name.equals(sentence, ignoreCase = true)) -> found.tools[0].onClick()
            // The list already shows them. If they are only a guess, the model can be asked as well
            found.tools.isNotEmpty() -> {
                hideKeyboard()
                scroll.scrollTo(0, 0)
                if (!found.isSure) offerModel(R.string.ask_related)
            }
            else -> { hideKeyboard(); offerModel(R.string.ask_unknown) }
        }
    }

    private fun offerModel(@StringRes text: Int) {
        Snackbar.make(content, text, 8000).setTextMaxLines(5).setAction(R.string.ask_ai) { askModel() }.show()
    }

    /** Gives the text to the model, or opens the page where one can be added. The text is still there after coming back. */
    private fun askModel() {
        val sentence = askText.text.toString().trim()
        when {
            !viewModel.hasModel -> startActivity(Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.OPEN_MODEL, true))
            sentence.isEmpty() -> {
                scroll.scrollTo(0, 0)
                askText.requestFocus()
                (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(askText, 0)
                Snackbar.make(content, R.string.ask_ai_empty, 5000).show()
            }
            else -> { hideKeyboard(); viewModel.think(sentence) }
        }
    }

    private var thinking: AlertDialog? = null

    private fun observeModel() {
        viewModel.writing.observe(this) { text ->
            if (text == null) {
                thinking?.dismiss()
                thinking = null
                return@observe
            }
            val dialog = thinking ?: MaterialAlertDialogBuilder(this, R.style.UnitConvDialogTheme)
                .setTitle(R.string.ask_thinking)
                .setMessage(R.string.ask_thinking_note)
                .setNegativeButton(android.R.string.cancel) { _, _ -> viewModel.stopThinking() }
                .setCancelable(false)
                .show().also { it.colorButtons(); thinking = it }
            if (text.isNotEmpty()) dialog.setMessage(text.replace("; ", "\n"))
        }
        viewModel.outcome.observe(this) { outcome ->
            if (outcome == null) return@observe
            viewModel.outcome.value = null
            if (outcome.asked != null) answer(outcome.asked, outcome.question, true) else Snackbar.make(content, outcome.problem, 8000).setTextMaxLines(5).show()
        }
    }

    override fun onDestroy() {
        thinking?.dismiss()
        super.onDestroy()
    }

    private fun reader() = Ask(askWords(), sentenceCurrency(askText.text.toString()), DecimalFormatSymbols.getInstance().decimalSeparator == ',', ::getString)
    private fun sentenceCurrency(sentence: String) = sentence.find { it in "$€£¥₹₽₺₩₴₫₦₱฿" }?.toString() ?: currency
    private fun answer(asked: Asked, question: String, isFromModel: Boolean) = open(asked.tool, asked.values, question = question, isFromModel = isFromModel)

    // ---- One tool ----

    private fun showTool(tool: Tool) {
        val view = layoutInflater.inflate(R.layout.view_tool, content, false)
        content.addView(view)
        view.findViewById<View>(R.id.toolBack).setOnClickListener { close() }
        view.findViewById<TextView>(R.id.toolName).text = tool.name
        view.findViewById<TextView>(R.id.toolDescription).apply { text = tool.description; isVisible = tool.description.isNotEmpty() }
        view.findViewById<View>(R.id.toolSave).apply {
            isVisible = !viewModel.isSaved
            setOnClickListener { askName(tool) }
        }
        view.findViewById<View>(R.id.toolMenu).apply {
            isVisible = viewModel.isSaved
            setOnClickListener { showMenu(tool) }
        }
        val question = viewModel.question.takeIf { !viewModel.isSaved }
        view.findViewById<View>(R.id.toolModelNote).isVisible = question != null && viewModel.isFromModel
        view.findViewById<View>(R.id.toolAskModel).apply {
            isVisible = question != null && !viewModel.isFromModel && viewModel.hasModel
            setOnClickListener { hideKeyboard(); question?.let(viewModel::think) }
        }
        val fields = view.findViewById<ViewGroup>(R.id.toolFields)
        val results = view.findViewById<ViewGroup>(R.id.toolResults)
        for (field in tool.fields) addField(fields, field) { value ->
            viewModel.values = viewModel.values + (field.name to value)
            showResults(tool, results)
        }
        showResults(tool, results)
    }

    private fun addField(parent: ViewGroup, field: ToolField, onChange: (String) -> Unit) {
        val value = viewModel.values[field.name] ?: field.default
        if (field.type == FieldType.NUMBER) {
            val box = layoutInflater.inflate(R.layout.item_tool_field, parent, false) as TextInputLayout
            box.hint = field.label
            box.suffixText = field.unit.ifEmpty { null }
            val input = box.findViewById<EditText>(R.id.fieldText)
            // All fields have the same id, so the system would give every one the text of the last
            input.isSaveEnabled = false
            input.setText(value)
            // The number keyboard of some languages only has a comma
            input.keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789.,-")
            input.imeOptions = if (field == viewModel.tool?.fields?.last { it.type == FieldType.NUMBER }) EditorInfo.IME_ACTION_DONE else EditorInfo.IME_ACTION_NEXT
            input.doAfterTextChanged {
                box.error = if (it.isNullOrBlank() || fieldNumber(it.toString()) != null) null else getString(R.string.extension_no_number)
                onChange(it.toString().trim())
            }
            parent.addView(box)
            return
        }
        val row = layoutInflater.inflate(R.layout.item_tool_card, parent, false)
        val text = row.findViewById<TextView>(R.id.cardText)
        val icon = row.findViewById<ImageView>(R.id.cardIcon)
        row.findViewById<TextView>(R.id.cardName).text = field.label
        fun show(now: String) {
            text.text = if (field.type == FieldType.SWITCH) getString(if (now == "1") R.string.tool_yes else R.string.tool_no) else field.options.find { it.value == now }?.label
            icon.setImageResource(if (field.type == FieldType.CHOICE) R.drawable.dropdownicon else if (now == "1") R.drawable.round_check_circle_24 else R.drawable.ic_circle_48)
        }
        show(value)
        row.setOnClickListener {
            val now = viewModel.values[field.name] ?: field.default
            if (field.type == FieldType.SWITCH) {
                val new = if (now == "1") "0" else "1"
                show(new)
                onChange(new)
            } else {
                val sheet = ListSheet(this, field.label)
                for (option in field.options) sheet.action(option.label, if (option.value == now) R.drawable.round_check_circle_24 else R.drawable.ic_circle_48) {
                    show(option.value)
                    onChange(option.value)
                }
                sheet.show()
            }
        }
        parent.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = (10 * resources.displayMetrics.density).toInt() })
    }

    private fun showResults(tool: Tool, parent: ViewGroup) {
        val values = tool.calculate(viewModel.values, extensions.definitionsOf(tool))
        for ((i, value) in values.withIndex()) {
            val row = parent.getChildAt(i) ?: layoutInflater.inflate(R.layout.item_tool_result, parent, false).also {
                parent.addView(it)
                it.findViewById<TextView>(R.id.resultValue).textSize = if (i == 0) 30f else 19f
            }
            row.findViewById<TextView>(R.id.resultLabel).text = value.result.label
            val text = value.text?.let { withUnit(it, value.result.unit) } ?: when (value.error) {
                null -> "–"
                MathError.Reason.INVALID -> getString(R.string.error_invalid_expression)
                else -> getString(R.string.tool_impossible)
            }
            row.findViewById<TextView>(R.id.resultValue).text = text
            row.isClickable = value.text != null
            if (value.text != null) row.setOnClickListener {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("yetCalc", value.text))
                Snackbar.make(content, R.string.tool_copied, Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    private fun withUnit(number: String, unit: String) = when {
        unit.isEmpty() -> number
        // Where the sign goes depends on the currency
        unit.length == 1 && unit[0] in "$£¥₹₩₱฿₦" -> if (number.startsWith("-")) "-$unit${number.drop(1)}" else unit + number
        unit == "%" -> number + unit
        else -> "$number\u00A0$unit"
    }

    // ---- Saving and changing ----

    private fun askName(tool: Tool) {
        val sheet = ListSheet(this, R.string.tool_save_title)
        val name = sheet.field(R.string.graph_name, tool.name.take(60), isNumber = false)
        sheet.text(R.string.tool_save_note)
        sheet.action(getString(R.string.tool_save), R.drawable.round_check_circle_24, closes = false) {
            val text = name.text.toString().trim().take(60)
            if (text.isEmpty()) return@action
            val isRenamed = viewModel.isSaved
            val new = tool.copy(id = if (isRenamed) tool.id else saved.newId(), name = text)
            saved.save(SavedTool(new, viewModel.values))
            viewModel.tool = new
            viewModel.isSaved = true
            sheet.dismiss()
            show()
        }
        sheet.show()
    }

    private fun showMenu(tool: Tool) {
        val sheet = ListSheet(this, tool.name)
        sheet.action(R.string.tool_rename, R.drawable.round_edit_24) { askName(tool) }
        sheet.action(R.string.tool_edit, R.drawable.ic_text_snippet_24) { edit(tool) }
        sheet.action(R.string.graph_duplicate, R.drawable.ic_content_copy_24) {
            val copy = tool.copy(id = saved.newId(), name = getString(R.string.tool_copy_of, tool.name).take(60))
            saved.save(SavedTool(copy, viewModel.values))
            open(copy, viewModel.values, true)
        }
        sheet.action(R.string.theme_delete, R.drawable.round_delete_24) {
            val before = SavedTool(tool, viewModel.values)
            saved.delete(tool.id)
            viewModel.isSaved = false
            close()
            Snackbar.make(content, getString(R.string.tool_deleted, tool.name), Snackbar.LENGTH_LONG)
                .setAction(R.string.graph_undo) { saved.save(before); if (viewModel.tool == null) show() }.show()
        }
        sheet.show()
    }

    /** Makes a tool from formulas, or changes the formulas of [tool]. */
    private fun edit(tool: Tool?) {
        val sheet = ListSheet(this, if (tool == null) R.string.tool_own else R.string.tool_edit)
        sheet.text(R.string.tool_formula_note)
        val name = sheet.field(R.string.graph_name, tool?.name.orEmpty(), isNumber = false)
        val formulas = sheet.field(R.string.tool_formulas, tool?.results?.joinToString("\n") { "${it.name.ifEmpty { it.label }} = ${it.expression}" }.orEmpty(), isNumber = false)
        formulas.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        formulas.maxLines = 8
        val problem = sheet.text("").apply { isVisible = false; setTextColor(getThemeColor(R.attr.dangerColor)) }
        sheet.action(getString(R.string.tool_save), R.drawable.round_check_circle_24, closes = false) {
            val title = name.text.toString().trim().take(60).ifEmpty { getString(R.string.tool_own_name) }
            val library = extensions.library
            val new = customTool(title, formulas.text.toString(), library, tool, tool?.id ?: saved.newId())
            // Reading it back checks every formula the same way as the saved tools are checked
            val checked = new?.let { parseTools(writeTools(listOf(SavedTool(it, emptyMap()))), extensions.definitions).firstOrNull()?.tool }
            if (checked == null) {
                problem.setText(R.string.tool_formula_wrong)
                problem.isVisible = true
                return@action
            }
            val values = if (tool == null) emptyMap() else viewModel.values
            saved.save(SavedTool(checked, values))
            sheet.dismiss()
            open(checked, values, true)
        }
        sheet.show()
    }

    companion object {
        const val EXTENSION_MODE = "extensionMode"

        fun currencySymbol(context: Context): String = try {
            val locale = context.resources.configuration.locales[0]
            Currency.getInstance(locale).getSymbol(locale)
        } catch (_: IllegalArgumentException) {
            // A language without a country has no currency
            "$"
        }
    }
}
