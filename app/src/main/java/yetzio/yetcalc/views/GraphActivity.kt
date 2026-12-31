package yetzio.yetcalc.views

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import androidx.activity.addCallback
import androidx.core.content.FileProvider
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.NestedScrollView
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.slider.Slider
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textview.MaterialTextView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yetzio.yetcalc.R
import yetzio.yetcalc.component.FunctionKey
import yetzio.yetcalc.component.GRAPH_EDIT_KEYS
import yetzio.yetcalc.component.GRAPH_KEY_GROUPS
import yetzio.yetcalc.component.GRAPH_NUMBER_KEYS
import yetzio.yetcalc.component.KEY_CLEAR
import yetzio.yetcalc.component.KEY_DELETE
import yetzio.yetcalc.component.KEY_ENTER
import yetzio.yetcalc.component.KEY_FUNCTIONS
import yetzio.yetcalc.component.KEY_LEFT
import yetzio.yetcalc.component.KEY_NUMBERS
import yetzio.yetcalc.component.KEY_RIGHT
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.deleteLength
import yetzio.yetcalc.config.CalcBaseActivity
import yetzio.yetcalc.config.CalcView
import yetzio.yetcalc.dialogs.ListSheet
import yetzio.yetcalc.dialogs.lineStyle
import yetzio.yetcalc.dialogs.showAnalysis
import yetzio.yetcalc.dialogs.showSliderSettings
import yetzio.yetcalc.dialogs.showTable
import yetzio.yetcalc.extension.ExtensionStore
import yetzio.yetcalc.extension.extensionIcon
import yetzio.yetcalc.graph.Analyzer
import yetzio.yetcalc.graph.Fit
import yetzio.yetcalc.graph.GRAPH_EXAMPLES
import yetzio.yetcalc.graph.Graph
import yetzio.yetcalc.graph.GraphLine
import yetzio.yetcalc.graph.GraphSlider
import yetzio.yetcalc.graph.Labels
import yetzio.yetcalc.graph.Plot
import yetzio.yetcalc.graph.PlotResult
import yetzio.yetcalc.graph.Sampler
import yetzio.yetcalc.graph.SavedGraph
import yetzio.yetcalc.graph.Scene
import yetzio.yetcalc.graph.formulaOf
import yetzio.yetcalc.models.GraphViewModel
import yetzio.yetcalc.utils.getThemeColor
import yetzio.yetcalc.widget.GraphView
import yetzio.yetcalc.widget.KeypadLayout
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// How long a slider needs from one end to the other when it moves on its own
private const val PLAY_SECONDS = 6.0

class GraphActivity : CalcBaseActivity() {
    private lateinit var viewModel: GraphViewModel
    private lateinit var graphView: GraphView
    private lateinit var split: LinearLayout
    private lateinit var scroll: NestedScrollView
    private lateinit var list: LinearLayout
    private lateinit var keys: LinearLayout
    private lateinit var numbers: KeypadLayout
    private lateinit var functions: View

    private var isHaptic = false
    private var isLandscape = false
    private val rows = LinkedHashMap<Int, Row>()
    private val sliderRows = HashMap<String, SliderRow>()
    private var fitsNextScene = false

    private var graph: Graph
        get() = viewModel.graph
        set(value) {
            viewModel.graph = value
            draw()
        }

    private class Row(val view: View) {
        val dot: ImageButton = view.findViewById(R.id.lineDot)
        val text: EditText = view.findViewById(R.id.lineText)
        val value: MaterialTextView = view.findViewById(R.id.lineValue)
        val menu: MaterialButton = view.findViewById(R.id.lineMenu)
        val sliders: LinearLayout = view.findViewById(R.id.lineSliders)
    }

    private class SliderRow(val view: View) {
        val play: MaterialButton = view.findViewById(R.id.sliderPlay)
        val value: MaterialTextView = view.findViewById(R.id.sliderValue)
        val bar: Slider = view.findViewById(R.id.sliderBar)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        currentView = CalcView.GRAPH
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_graph)
        modeSelector = findViewById(R.id.modeselector)
        setupModeSelector()
        findViewById<MaterialButton>(R.id.settingsButton).setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }

        viewModel = ViewModelProvider(this)[GraphViewModel::class.java]
        graphView = findViewById(R.id.graphView)
        split = findViewById(R.id.graphSplit)
        scroll = findViewById(R.id.graphScroll)
        list = findViewById(R.id.graphList)
        keys = findViewById(R.id.graphKeys)
        numbers = findViewById(R.id.graphNumbers)
        functions = findViewById(R.id.graphFunctions)
        isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        setupGraph()
        setupPanel()
        setupKeys()
        buildRows()
        showOptions()
        viewModel.scene.observe(this, ::showScene)

        val back = onBackPressedDispatcher.addCallback(this, keys.isVisible) { closeKeys() }
        list.viewTreeObserver.addOnGlobalFocusChangeListener { _, _ -> back.isEnabled = keys.isVisible }
        split.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom -> if (bottom - top != oldBottom - oldTop) split.post(::layoutPanel) }

        // A new graph starts with typing
        if (graph.isEmpty) split.doOnLayout { rows.values.firstOrNull()?.text?.requestFocus() }
    }

    override fun onResume() {
        super.onResume()
        // Extensions can change in the settings
        val library = ExtensionStore.get(this).library
        if (library !== viewModel.library) {
            viewModel.library = library
            draw()
        }
        isHaptic = preferences.getBoolean(SharedPrefs.HAPTICKEY, true)
        if (viewModel.playing.isNotEmpty()) startPlaying()
    }

    override fun onPause() {
        super.onPause()
        Choreographer.getInstance().removeFrameCallback(player)
        viewModel.save()
    }

    // ---- Drawing ----

    private fun draw() {
        viewModel.draw(graphView.widthDp, graphView.heightDp)
    }

    private fun setupGraph() {
        graphView.camera = graph.camera
        graphView.keepsRatio = graph.camera.unitX == graph.camera.unitY
        graphView.onCamera = { graph = graph.copy(camera = it) }
        graphView.onSelect = { line ->
            if (line == null) closeKeys()
            select(line)
        }
        graphView.onTrace = { trace ->
            graphView.contentDescription = trace?.let { graphView.traceTexts(it).joinToString(", ") } ?: getString(R.string.graph_view)
        }
        graphView.contentDescription = getString(R.string.graph_view)
        findViewById<View>(R.id.graphZoomIn).setOnClickListener { graphView.zoomBy(1.6) }
        findViewById<View>(R.id.graphZoomOut).setOnClickListener { graphView.zoomBy(1 / 1.6) }
        findViewById<View>(R.id.graphFit).setOnClickListener { fit() }
    }

    private fun fit() {
        graphView.keepsRatio = true
        val camera = graphView.fitted()
        graphView.keepsRatio = camera.unitX == camera.unitY
        graphView.moveTo(camera)
    }

    private fun select(line: Int?) {
        viewModel.selected = line
        for ((id, row) in rows) row.view.setBackgroundColor(if (id == line) getThemeColor(R.attr.numberButtonClickedColor) and 0x44FFFFFF else 0)
        draw()
    }

    private fun showScene(scene: Scene) {
        graphView.scene = scene
        for ((id, row) in rows) showResult(row, scene.results[id])
        showSliders(scene)
        if (fitsNextScene) {
            fitsNextScene = false
            fit()
        }
    }

    private fun showResult(row: Row, result: PlotResult?) {
        val value = result?.plot as? Plot.Value
        val isTyping = row.text.hasFocus()
        row.value.text = when {
            row.text.text.isBlank() || result == null -> ""
            // Half of an expression is always wrong
            result.error != null -> if (isTyping) "" else getString(R.string.error_invalid_expression)
            value?.value == null -> ""
            value.name != null && row.text.text.toString().substringAfter("=").trim().toDoubleOrNull() != null -> ""
            else -> "= ${Labels.number(value.value)}"
        }
        row.value.setTextColor(getThemeColor(if (result?.error != null) R.attr.dangerColor else R.attr.textResultColor))
        row.value.isVisible = row.value.text.isNotEmpty()
    }

    // ---- The list ----

    private fun buildRows() {
        list.removeAllViews()
        rows.clear()
        sliderRows.clear()
        for (line in graph.lines) addRow(line)
        select(viewModel.selected)
        list.post(::layoutPanel)
    }

    private fun line(id: Int) = graph.lines.find { it.id == id }
    private fun change(id: Int, change: (GraphLine) -> GraphLine) {
        graph = graph.copy(lines = graph.lines.map { if (it.id == id) change(it) else it })
        line(id)?.let { showDot(rows[id] ?: return, it) }
    }

    private fun showDot(row: Row, line: GraphLine) {
        row.dot.setImageResource(if (line.isShown) R.drawable.dot else R.drawable.ring)
        row.dot.imageTintList = ColorStateList.valueOf(graphView.colors[line.color])
    }

    private fun addRow(line: GraphLine, position: Int = -1) {
        val row = Row(layoutInflater.inflate(R.layout.item_graph_line, list, false))
        rows[line.id] = row
        showDot(row, line)
        row.text.showSoftInputOnFocus = false
        // All lines have the same id, so Android would restore the last text into each of them
        row.text.isSaveEnabled = false
        row.text.setText(line.text)
        row.text.hint = getString(R.string.graph_hint)
        row.text.doAfterTextChanged { text ->
            // Hardware keyboards and pasted text have these
            val cleaned = text.toString().replace("\n", "")
            if (cleaned != line(line.id)?.text) change(line.id) { it.copy(text = cleaned.take(Graph.MAX_TEXT)) }
        }
        row.text.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                if (viewModel.selected != line.id) { graphView.clearTrace(); select(line.id) }
                openKeys()
            }
            viewModel.scene.value?.let { showResult(row, it.results[line.id]) }
        }
        row.text.setOnEditorActionListener { _, _, _ -> enter(); true }
        row.dot.setOnClickListener { change(line.id) { it.copy(isShown = !it.isShown) } }
        row.menu.setOnClickListener { showLineMenu(line.id) }
        list.addView(row.view, position)
    }

    private fun insertLine(text: String, after: Int?, focuses: Boolean) {
        if (graph.lines.size >= Graph.MAX_LINES) {
            message(getString(R.string.graph_too_many, Graph.MAX_LINES))
            return
        }
        val new = viewModel.newLine(text)
        val index = graph.lines.indexOfFirst { it.id == after }.let { if (it < 0) graph.lines.size else it + 1 }
        graph = graph.copy(lines = graph.lines.toMutableList().apply { add(index, new) })
        addRow(new, index)
        list.post {
            layoutPanel()
            if (focuses) rows[new.id]?.text?.requestFocus()
            scroll.post { rows[new.id]?.view?.let { scroll.smoothScrollTo(0, max(it.bottom - scroll.height, 0)) } }
        }
    }

    private fun deleteLine(id: Int, offersUndo: Boolean) {
        val before = graph
        val index = graph.lines.indexOfFirst { it.id == id }
        if (index < 0) return
        val rest = graph.lines.filter { it.id != id }
        if (viewModel.selected == id) { graphView.clearTrace(); viewModel.selected = null }
        graph = graph.copy(lines = rest.ifEmpty { listOf(GraphLine(id + 1, "", 0)) })
        buildRows()
        if (offersUndo && before.lines[index].text.isNotBlank()) {
            message(getString(R.string.graph_deleted)) {
                graph = graph.copy(lines = before.lines)
                buildRows()
            }
        }
    }

    private fun message(text: String, onUndo: (() -> Unit)? = null) {
        val snackbar = Snackbar.make(graphView, text, Snackbar.LENGTH_LONG)
        if (!isLandscape) snackbar.setAnchorView(R.id.graphPanel)
        if (onUndo != null) snackbar.setAction(R.string.graph_undo) { onUndo() }
        snackbar.show()
    }

    private fun load(new: Graph, fits: Boolean) {
        viewModel.playing.clear()
        viewModel.selected = null
        graphView.clearTrace()
        closeKeys()
        fitsNextScene = fits
        graphView.keepsRatio = new.camera.unitX == new.camera.unitY
        graphView.camera = new.camera
        graph = new
        showOptions()
        buildRows()
    }

    // ---- Sliders ----

    private fun showSliders(scene: Scene) {
        val needed = LinkedHashMap<String, Int>()
        for (line in graph.lines) for (name in scene.results[line.id]?.parameters.orEmpty()) needed.putIfAbsent(name, line.id)
        val gone = sliderRows.keys - needed.keys
        for (name in gone) {
            sliderRows.remove(name)?.view?.let { (it.parent as? ViewGroup)?.removeView(it) }
            viewModel.playing -= name
        }
        var isChanged = gone.isNotEmpty()
        for ((name, id) in needed) {
            val parent = rows[id]?.sliders ?: continue
            val row = sliderRows.getOrPut(name) { newSlider(name, parent) }
            if (row.view.parent !== parent) {
                (row.view.parent as? ViewGroup)?.removeView(row.view)
                parent.addView(row.view)
                isChanged = true
            }
            showSlider(name)
        }
        if (isChanged) list.post(::layoutPanel)
    }

    private fun slider(name: String) = graph.sliders[name] ?: GraphSlider()
    private fun setSlider(name: String, slider: GraphSlider) {
        graph = graph.copy(sliders = graph.sliders + (name to slider))
        showSlider(name)
    }

    private fun newSlider(name: String, parent: ViewGroup): SliderRow {
        val row = SliderRow(layoutInflater.inflate(R.layout.item_graph_slider, parent, false))
        row.bar.contentDescription = name
        row.bar.isSaveEnabled = false
        row.bar.addOnChangeListener { _, value, fromUser ->
            if (!fromUser) return@addOnChangeListener
            val old = slider(name)
            val new = onStep(old, old.min + (old.max - old.min) * value)
            if (new != old.value) setSlider(name, old.copy(value = new))
        }
        row.value.setOnClickListener { showSliderSettings(this, name, slider(name)) { setSlider(name, it) } }
        row.play.setOnClickListener {
            if (viewModel.playing.remove(name) == null) {
                viewModel.playing[name] = 1
                startPlaying()
                showSlider(name)
            } else {
                // The numbers between two steps were only for the movement
                slider(name).let { setSlider(name, it.copy(value = onStep(it, it.value))) }
            }
        }
        return row
    }

    private fun onStep(slider: GraphSlider, value: Double): Double {
        val steps = Math.rint((value - slider.min) / slider.step)
        return min(slider.min + steps * slider.step, slider.max).let { Math.rint(it * 1e9) / 1e9 }.coerceIn(slider.min, slider.max)
    }

    private fun showSlider(name: String) {
        val row = sliderRows[name] ?: return
        val slider = slider(name)
        val isPlaying = name in viewModel.playing
        row.value.text = getString(R.string.graph_equals, name, if (isPlaying) Labels.tick(slider.value, slider.step) else Labels.number(slider.value))
        val place = ((slider.value - slider.min) / (slider.max - slider.min)).toFloat().coerceIn(0f, 1f)
        if (abs(row.bar.value - place) > 1e-4f && !row.bar.isPressed) row.bar.value = place
        row.play.setIconResource(if (isPlaying) R.drawable.ic_pause_24 else R.drawable.ic_play_24)
        row.play.contentDescription = getString(if (isPlaying) R.string.graph_pause else R.string.graph_play, name)
    }

    private var lastFrame = 0L
    private val player = Choreographer.FrameCallback(::playFrame)

    private fun startPlaying() {
        lastFrame = 0
        Choreographer.getInstance().removeFrameCallback(player)
        Choreographer.getInstance().postFrameCallback(player)
    }

    private fun playFrame(time: Long) {
        val seconds = if (lastFrame == 0L) 0.0 else ((time - lastFrame) / 1e9).coerceAtMost(0.1)
        lastFrame = time
        var sliders = graph.sliders
        for ((name, direction) in viewModel.playing.toMap()) {
            val slider = slider(name)
            var value = slider.value + direction * seconds * (slider.max - slider.min) / PLAY_SECONDS
            if (value >= slider.max || value <= slider.min) {
                value = value.coerceIn(slider.min, slider.max)
                viewModel.playing[name] = if (value == slider.max) -1 else 1
            }
            sliders = sliders + (name to slider.copy(value = value))
        }
        if (viewModel.playing.isEmpty()) return
        graph = graph.copy(sliders = sliders)
        viewModel.playing.keys.forEach(::showSlider)
        Choreographer.getInstance().postFrameCallback(player)
    }

    // ---- The panel ----

    @SuppressLint("ClickableViewAccessibility") // A tap calls performClick
    private fun setupPanel() {
        val panel = findViewById<LinearLayout>(R.id.graphPanel)
        val handle = findViewById<View>(R.id.graphHandle)
        findViewById<View>(R.id.graphAdd).setOnClickListener { insertLine("", null, true) }
        findViewById<View>(R.id.graphMenu).setOnClickListener { showMenu() }

        if (isLandscape) {
            split.orientation = LinearLayout.HORIZONTAL
            findViewById<View>(R.id.graphGrip).isVisible = false
            findViewById<View>(R.id.graphArea).updateLayoutParams<LinearLayout.LayoutParams> { width = 0; height = ViewGroup.LayoutParams.MATCH_PARENT; weight = 1f }
            panel.updateLayoutParams<LinearLayout.LayoutParams> { width = 0; height = ViewGroup.LayoutParams.MATCH_PARENT; weight = 1f }
            scroll.updateLayoutParams<LinearLayout.LayoutParams> { height = 0; weight = 1f }
            // The keys are on the same side as on a phone that is held in both hands
            return
        }

        var startY = 0f
        var startHeight = 0
        var isMoved = false
        handle.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { startY = event.rawY; startHeight = scroll.height; isMoved = false }
                MotionEvent.ACTION_MOVE -> {
                    val distance = startY - event.rawY
                    if (abs(distance) > ViewConfiguration.get(this).scaledTouchSlop) isMoved = true
                    if (isMoved) {
                        viewModel.listHeight = ((startHeight + distance) / split.height).coerceIn(0f, 0.7f)
                        layoutPanel()
                    }
                }
                MotionEvent.ACTION_UP -> if (!isMoved) view.performClick()
            }
            true
        }
        handle.setOnClickListener {
            if (keys.isVisible) closeKeys() else {
                viewModel.listHeight = if (scroll.height == 0) null else 0f
                layoutPanel()
            }
        }
    }

    // The list is as high as its lines, up to a part of the screen
    private fun layoutPanel() {
        val total = split.height
        if (total == 0) return
        val density = resources.displayMetrics.density
        val keysHeight = min(total * (if (isLandscape) 0.62f else 0.36f), 300 * density)
        if (keys.layoutParams.height != keysHeight.toInt()) keys.updateLayoutParams { height = keysHeight.toInt() }
        if (isLandscape) return

        list.measure(View.MeasureSpec.makeMeasureSpec(split.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val chosen = viewModel.listHeight?.let { it * total }
        val limit = if (keys.isVisible) min(max(chosen ?: 0f, 104 * density), total * 0.3f) else chosen ?: (total * 0.36f)
        val height = min(list.measuredHeight.toFloat(), limit).roundToInt()
        if (scroll.layoutParams.height != height) scroll.updateLayoutParams { this.height = height }
    }

    private fun openKeys() {
        if (!keys.isVisible) {
            keys.isVisible = true
            layoutPanel()
        }
        scroll.postDelayed({
            val row = list.focusedChild ?: return@postDelayed
            if (row.top < scroll.scrollY || row.top + 48 * resources.displayMetrics.density > scroll.scrollY + scroll.height) scroll.smoothScrollTo(0, row.top)
        }, 60)
    }

    private fun closeKeys() {
        if (!keys.isVisible) return
        keys.isVisible = false
        currentFocus?.clearFocus()
        layoutPanel()
    }

    // ---- Keys ----

    private fun setupKeys() {
        fill(numbers, GRAPH_NUMBER_KEYS)
        val groups = findViewById<ChipGroup>(R.id.graphGroups)
        GRAPH_KEY_GROUPS.forEachIndexed { i, group ->
            val chip = layoutInflater.inflate(R.layout.item_graph_chip, groups, false) as Chip
            chip.setText(group.titleId)
            groups.addView(chip)
            chip.isChecked = i == viewModel.group
            chip.setOnClickListener { showGroup(i) }
        }
        showGroup(viewModel.group)
        showPage(viewModel.showsFunctions)
    }

    private fun showGroup(index: Int) {
        viewModel.group = index
        fill(findViewById(R.id.graphFunctionKeys), GRAPH_KEY_GROUPS[index].keys + GRAPH_EDIT_KEYS)
    }

    private fun showPage(isFunctions: Boolean) {
        viewModel.showsFunctions = isFunctions
        numbers.isVisible = !isFunctions
        functions.isVisible = isFunctions
    }

    private fun fill(keypad: KeypadLayout, all: List<FunctionKey>) {
        keypad.removeAllViews()
        for (key in all) {
            val isNumber = key.input.length == 1 && key.input[0] in "0123456789."
            val layout = when {
                key.input == KEY_ENTER -> R.layout.key_graph_equals
                key.input.startsWith("#") || key.input in listOf("+", "-", "*", "/") -> R.layout.key_graph_operator
                keypad === numbers && !isNumber -> R.layout.key_graph_operator
                else -> R.layout.key_graph_number
            }
            val button = layoutInflater.inflate(layout, keypad, false) as MaterialButton
            button.text = key.label
            val (icon, description) = when (key.input) {
                KEY_DELETE -> Pair(R.drawable.ic_backspace_24, R.string.graph_backspace)
                KEY_LEFT -> Pair(R.drawable.ic_chevron_left_24, R.string.graph_left)
                KEY_RIGHT -> Pair(R.drawable.ic_chevron_right_24, R.string.graph_right)
                KEY_ENTER -> Pair(R.drawable.ic_return_24, R.string.graph_next_line)
                KEY_FUNCTIONS -> Pair(0, R.string.graph_more_keys)
                KEY_NUMBERS -> Pair(0, R.string.graph_number_keys)
                else -> Pair(0, 0)
            }
            if (icon != 0) {
                button.setIconResource(icon)
                button.iconTint = button.textColors
                button.iconPadding = 0
                button.iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            }
            if (description != 0) button.contentDescription = getString(description)
            button.setOnClickListener {
                if (isHaptic) it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                press(key.input)
            }
            if (key.input == KEY_DELETE) button.setOnLongClickListener { press(KEY_CLEAR); true }
            keypad.addView(button)
        }
    }

    private fun press(input: String) {
        when (input) {
            KEY_FUNCTIONS -> return showPage(true)
            KEY_NUMBERS -> return showPage(false)
            KEY_ENTER -> return enter()
        }
        val field = currentFocus as? EditText ?: return
        val start = min(field.selectionStart, field.selectionEnd).coerceAtLeast(0)
        val end = max(field.selectionStart, field.selectionEnd).coerceAtLeast(0)
        when (input) {
            KEY_LEFT -> field.setSelection(max(if (start < end) start else start - 1, 0))
            KEY_RIGHT -> field.setSelection(min(if (start < end) end else end + 1, field.length()))
            KEY_CLEAR -> field.setText("")
            KEY_DELETE -> when {
                start < end -> field.text.delete(start, end)
                start > 0 -> field.text.delete(start - deleteLength(field.text.substring(0, start)), start)
                field.length() == 0 && graph.lines.size > 1 -> {
                    val id = rows.entries.find { it.value.text === field }?.key ?: return
                    val index = graph.lines.indexOfFirst { it.id == id }
                    deleteLine(id, false)
                    rows[graph.lines[max(index - 1, 0)].id]?.text?.run { requestFocus(); setSelection(length()) }
                }
            }
            else -> field.text.replace(start, end, input)
        }
    }

    private fun enter() {
        val id = rows.entries.find { it.value.text.hasFocus() }?.key ?: return
        val next = graph.lines.getOrNull(graph.lines.indexOfFirst { it.id == id } + 1)
        when {
            next != null && next.text.isBlank() -> rows[next.id]?.text?.requestFocus()
            line(id)?.text.isNullOrBlank() -> closeKeys()
            else -> insertLine("", id, true)
        }
    }

    // ---- Menus ----

    private fun showOptions() {
        graphView.options = graph.options
    }

    private fun changeOptions(change: (yetzio.yetcalc.graph.GraphOptions) -> yetzio.yetcalc.graph.GraphOptions) {
        graph = graph.copy(options = change(graph.options))
        showOptions()
    }

    private fun showMenu() {
        val sheet = ListSheet(this, R.string.graph_mode)
        val options = graph.options
        sheet.toggle(R.string.graph_degrees, options.degrees) { on ->
            changeOptions { it.copy(degrees = on, piLabels = it.piLabels && !on) }
            // A wave looks the same afterwards
            val factor = if (on) 180 / Math.PI else Math.PI / 180
            val camera = graphView.camera
            graphView.keepsRatio = false
            graphView.camera = camera.copy(x = camera.x * factor, unitX = camera.unitX * factor)
            graphView.keepsRatio = graphView.camera.unitX == graphView.camera.unitY
            graph = graph.copy(camera = graphView.camera)
        }
        sheet.toggle(R.string.graph_pi_labels, options.piLabels) { on -> changeOptions { it.copy(piLabels = on) } }
        sheet.toggle(R.string.graph_grid, options.grid) { on -> changeOptions { it.copy(grid = on) } }
        sheet.toggle(R.string.graph_axes, options.axes) { on -> changeOptions { it.copy(axes = on) } }
        sheet.toggle(R.string.graph_labels, options.labels) { on -> changeOptions { it.copy(labels = on) } }
        sheet.toggle(R.string.graph_points, options.points) { on -> changeOptions { it.copy(points = on) } }
        sheet.toggle(R.string.graph_keep_ratio, graphView.keepsRatio) { on ->
            graphView.keepsRatio = on
            if (on) graphView.moveTo(graphView.camera.let { it.copy(unitY = it.unitX) })
        }
        sheet.action(R.string.graph_my_graphs, R.drawable.ic_bookmark_24, ::showSaved)
        sheet.action(R.string.graph_examples, R.drawable.ic_graph_24, ::showExamples)
        sheet.action(R.string.graph_share, R.drawable.round_share_24, ::share)
        sheet.action(R.string.graph_clear, R.drawable.round_delete_24) {
            val before = graph
            load(Graph(options = before.options), false)
            if (!before.isEmpty) message(getString(R.string.graph_deleted)) { load(before, false) }
        }
        sheet.show()
    }

    private fun showSaved() {
        val sheet = ListSheet(this, R.string.graph_my_graphs)
        if (!graph.isEmpty) sheet.action(R.string.graph_save_this, R.drawable.ic_plus_24, ::askName)
        val saved = viewModel.savedGraphs
        if (saved.isEmpty()) sheet.text(R.string.graph_none_saved)
        for (item in saved) {
            val row = sheet.action(item.name, R.drawable.ic_graph_24) { load(item.graph, false) }
            sheet.endButton(row, R.drawable.round_delete_24, R.string.graph_delete) {
                viewModel.savedGraphs = viewModel.savedGraphs.filter { it.name != item.name }
                sheet.content.removeView(row)
            }
        }
        sheet.show()
    }

    private fun askName() {
        val sheet = ListSheet(this, R.string.graph_save_this)
        val name = sheet.field(R.string.graph_name, graph.lines.first { it.text.isNotBlank() }.text.take(40), isNumber = false)
        sheet.text(R.string.graph_name_note)
        sheet.action(getString(R.string.graph_save), R.drawable.round_check_circle_24, closes = false) {
            val text = name.text.toString().trim().take(60)
            if (text.isEmpty()) return@action
            viewModel.savedGraphs = listOf(SavedGraph(text, graph)) + viewModel.savedGraphs.filter { it.name != text }
            sheet.dismiss()
        }
        sheet.show()
    }

    private fun showExamples() {
        val sheet = ListSheet(this, R.string.graph_examples)
        for (example in GRAPH_EXAMPLES) sheet.action(example.lines.joinToString("   "), null) {
            val before = graph
            load(example.toGraph(before.options.copy(degrees = false)), true)
            if (!before.isEmpty) message(getString(R.string.graph_replaced)) { load(before, false) }
        }
        for (example in ExtensionStore.get(this).graphs) sheet.action(example.name, extensionIcon(example.icon)) {
            val before = graph
            load(example.graph, true)
            if (!before.isEmpty) message(getString(R.string.graph_replaced)) { load(before, false) }
        }
        sheet.show()
    }

    private fun showLineMenu(id: Int) {
        val line = line(id) ?: return
        val plot = viewModel.scene.value?.results?.get(id)?.plot
        val sheet = ListSheet(this, line.text.ifBlank { getString(R.string.graph_hint) })
        sheet.lineStyle(line, graphView.colors, { color -> change(id) { it.copy(color = color) } }, { style -> change(id) { it.copy(style = style) } })
        if (plot is Plot.OfX) {
            sheet.action(R.string.graph_analyze, R.drawable.round_search_24) { analyze(line, plot) }
            sheet.action(R.string.graph_table, R.drawable.ic_table_24) {
                val view = graphView.viewport
                val step = Sampler.gridStep(view.width, 20)
                showTable(this, line.text, Math.ceil(view.left / step) * step, step, plot.f)
            }
            sheet.action(R.string.graph_add_derivative, R.drawable.ic_plus_24) {
                addFormula(id, plot, isDerivative = true)
            }
            sheet.action(R.string.graph_add_antiderivative, R.drawable.ic_plus_24) {
                addFormula(id, plot, isDerivative = false)
            }
        }
        if (plot is Plot.Points && plot.points.size > 1) sheet.action(R.string.graph_fit_curve, R.drawable.ic_graph_24) { showFits(id, plot.points) }
        sheet.action(R.string.graph_duplicate, R.drawable.ic_content_copy_24) { insertLine(line.text, id, false) }
        sheet.action(R.string.graph_delete, R.drawable.round_delete_24) { deleteLine(id, true) }
        sheet.show()
    }

    private fun addFormula(id: Int, plot: Plot.OfX, isDerivative: Boolean) {
        val text = line(id)?.text ?: return
        lifecycleScope.launch {
            val formula = withContext(Dispatchers.Default) { formulaOf(plot.node, isDerivative, graph.options.degrees, viewModel.library) }
            when {
                formula != null -> insertLine("y=$formula", id, false)
                // The engine can still calculate the slope without a formula
                isDerivative && !text.contains("{") -> insertLine("y=∂(${text.substringAfter("=")}, x)", id, false)
                else -> insertLine("y=∫(${text.substringAfter("=").substringBefore("{").replace("x", "t")}, t, 0, x)", id, false)
            }
        }
    }

    private fun analyze(line: GraphLine, plot: Plot.OfX) {
        val view = graphView.viewport
        val degrees = graph.options.degrees
        lifecycleScope.launch {
            val (analysis, derivative, antiderivative) = withContext(Dispatchers.Default) {
                Triple(
                    Analyzer(view.left - view.width, view.right + view.width, degrees).analyze(plot.f),
                    formulaOf(plot.node, true, degrees, viewModel.library), formulaOf(plot.node, false, degrees, viewModel.library)
                )
            }
            if (!isFinishing) showAnalysis(this@GraphActivity, line.text, analysis, derivative, antiderivative) { point ->
                select(line.id)
                graphView.showPoint(line.id, point.x, point.y, point.kind)
            }
        }
    }

    private fun showFits(id: Int, points: List<Pair<Double, Double>>) {
        val sheet = ListSheet(this, R.string.graph_fit_curve)
        sheet.text(R.string.graph_fit_note)
        val fits = listOf(
            R.string.graph_fit_line to Fit.polynomial(points, 1), R.string.graph_fit_parabola to Fit.polynomial(points, 2), R.string.graph_fit_cubic to Fit.polynomial(points, 3),
            R.string.graph_fit_exponential to Fit.exponential(points), R.string.graph_fit_power to Fit.power(points)
        )
        for ((name, fit) in fits) if (fit != null) {
            sheet.text(getString(R.string.graph_fit_quality, getString(name), Labels.number(Math.rint(fit.quality * 1e4) / 1e4)))
            sheet.action(fit.text, null) { insertLine(fit.text, id, false) }
        }
        sheet.show()
    }

    private fun share() {
        val picture = graphView.toBitmap()
        lifecycleScope.launch {
            val uri = withContext(Dispatchers.IO) {
                try {
                    val folder = File(cacheDir, "shared").apply { mkdirs() }
                    val file = File(folder, "graph.png")
                    file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    FileProvider.getUriForFile(this@GraphActivity, "$packageName.files", file)
                } catch (_: IOException) {
                    null
                }
            } ?: return@launch
            val intent = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent.clipData = android.content.ClipData.newRawUri(null, uri)
            startActivity(Intent.createChooser(intent, getString(R.string.graph_share)))
        }
    }
}
