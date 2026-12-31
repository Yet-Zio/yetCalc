package yetzio.yetcalc.dialogs

import android.content.Context
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import yetzio.yetcalc.R
import yetzio.yetcalc.graph.Analysis
import yetzio.yetcalc.graph.GraphLine
import yetzio.yetcalc.graph.GraphSlider
import yetzio.yetcalc.graph.Labels
import yetzio.yetcalc.graph.LineStyle
import yetzio.yetcalc.graph.PointKind
import yetzio.yetcalc.graph.SpecialPoint
import yetzio.yetcalc.graph.Symmetry
import yetzio.yetcalc.graph.graphNumberOrNull

/** Adds the colors and styles of a [line] to a sheet. */
fun ListSheet.lineStyle(line: GraphLine, colors: IntArray, onColor: (Int) -> Unit, onStyle: (LineStyle) -> Unit) {
    val density = context.resources.displayMetrics.density
    val row = LinearLayout(context).apply { setPadding((12 * density).toInt(), 0, (12 * density).toInt(), 0) }
    val names = context.resources.getStringArray(R.array.graph_colors)
    val dots = colors.mapIndexed { i, color ->
        ImageButton(context).apply {
            background = null
            imageTintList = ColorStateList.valueOf(color)
            contentDescription = names[i]
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            val padding = (9 * density).toInt()
            setPadding(padding, padding, padding, padding)
        }.also { row.addView(it, LinearLayout.LayoutParams(0, (48 * density).toInt(), 1f)) }
    }
    fun mark(chosen: Int) = dots.forEachIndexed { i, dot ->
        dot.setImageResource(if (i == chosen) R.drawable.dot_chosen else R.drawable.dot)
        dot.isSelected = i == chosen
    }
    mark(line.color)
    dots.forEachIndexed { i, dot -> dot.setOnClickListener { mark(i); onColor(i) } }
    content.addView(row)

    val styles = ChipGroup(context).apply {
        isSingleSelection = true
        isSelectionRequired = true
        setPadding((20 * density).toInt(), 0, (20 * density).toInt(), 0)
    }
    val labels = mapOf(LineStyle.SOLID to R.string.graph_solid, LineStyle.DASHED to R.string.graph_dashed, LineStyle.DOTTED to R.string.graph_dotted)
    for ((style, label) in labels) {
        val chip = LayoutInflater.from(context).inflate(R.layout.item_graph_chip, styles, false) as Chip
        chip.setText(label)
        styles.addView(chip)
        chip.isChecked = style == line.style
        chip.setOnClickListener { onStyle(style) }
    }
    content.addView(styles)
}

fun pointName(context: Context, kind: PointKind): String = context.getString(
    when (kind) {
        PointKind.ZERO -> R.string.graph_zero
        PointKind.Y_INTERCEPT -> R.string.graph_intercept
        PointKind.MINIMUM -> R.string.graph_minimum
        PointKind.MAXIMUM -> R.string.graph_maximum
        PointKind.INFLECTION -> R.string.graph_inflection
        PointKind.INTERSECTION -> R.string.graph_intersection
    }
)

/** Shows what is known about a function. A tap on a point passes it to [onPoint]. */
fun showAnalysis(context: Context, title: String, analysis: Analysis, derivative: String?, antiderivative: String?, onPoint: (SpecialPoint) -> Unit) {
    val sheet = ListSheet(context, title)
    fun number(value: Double) = Labels.number(value)
    for ((kind, points) in analysis.points.groupBy { it.kind }) {
        sheet.text(pointName(context, kind))
        for (point in points.take(20)) sheet.action("(${number(point.x)}, ${number(point.y)})", null) { onPoint(point) }
        if (points.size > 20) sheet.text(context.getString(R.string.graph_more_points, points.size - 20))
    }
    val facts = listOf(
        R.string.graph_range to listOfNotNull(analysis.lowest?.let { "y ≥ ${number(it)}" }, analysis.highest?.let { "y ≤ ${number(it)}" }).joinToString(",  "),
        R.string.graph_vertical_asymptotes to analysis.verticalAsymptotes.take(10).joinToString(",  ") { "x = ${number(it)}" },
        R.string.graph_horizontal_asymptotes to analysis.horizontalAsymptotes.joinToString(",  ") { "y = ${number(it)}" },
        R.string.graph_symmetry to when (analysis.symmetry) {
            Symmetry.EVEN -> context.getString(R.string.graph_even)
            Symmetry.ODD -> context.getString(R.string.graph_odd)
            null -> ""
        },
        R.string.graph_period to analysis.period?.let { period ->
            val part = period / Math.PI
            if (kotlin.math.abs(part - Math.rint(part)) < 1e-9 && part > 0.5) "${if (part < 1.5) "" else Math.rint(part).toInt()}π" else number(period)
        }.orEmpty(),
        R.string.graph_derivative to derivative.orEmpty(),
        R.string.graph_antiderivative to antiderivative.orEmpty()
    )
    for ((name, text) in facts) if (text.isNotEmpty()) {
        sheet.text(name)
        sheet.action(text, null, onClick = null)
    }
    sheet.text(R.string.graph_analysis_note)
    sheet.show()
}

/** A table of values with a start and a distance that can be changed. */
fun showTable(context: Context, title: String, start: Double, step: Double, f: (Double) -> Double) {
    val sheet = ListSheet(context, title)
    val density = context.resources.displayMetrics.density
    val fields = LinearLayout(context)
    sheet.content.addView(fields)
    val from = sheet.field(R.string.graph_table_start, Labels.number(start), parent = fields)
    val by = sheet.field(R.string.graph_table_step, Labels.number(step), parent = fields)
    for (i in 0 until 2) (fields.getChildAt(i).layoutParams as LinearLayout.LayoutParams).apply {
        width = 0
        weight = 1f
        marginStart = ((if (i == 0) 20 else 4) * density).toInt()
        marginEnd = ((if (i == 0) 4 else 20) * density).toInt()
    }
    val inflater = LayoutInflater.from(context)
    val rows = List(41) { inflater.inflate(R.layout.item_table_row, sheet.content, false).also(sheet.content::addView) }
    fun fill() {
        val first = graphNumberOrNull(from.text.toString()) ?: return
        val distance = graphNumberOrNull(by.text.toString())?.takeIf { it != 0.0 } ?: return
        rows.forEachIndexed { i, row ->
            val x = first + i * distance
            row.findViewById<TextView>(R.id.tableX).text = Labels.number(x)
            row.findViewById<TextView>(R.id.tableY).text = Labels.number(f(x))
        }
    }
    from.doAfterTextChanged { fill() }
    by.doAfterTextChanged { fill() }
    fill()
    sheet.show()
}

/** Lets the user type the value and the limits of a slider. */
fun showSliderSettings(context: Context, name: String, slider: GraphSlider, onSave: (GraphSlider) -> Unit) {
    val sheet = ListSheet(context, name)
    val value = sheet.field(R.string.graph_slider_value, Labels.number(slider.value))
    val min = sheet.field(R.string.graph_slider_min, Labels.number(slider.min))
    val max = sheet.field(R.string.graph_slider_max, Labels.number(slider.max))
    val step = sheet.field(R.string.graph_slider_step, Labels.number(slider.step))
    val note = sheet.text(R.string.graph_slider_wrong).apply { isVisible = false }
    sheet.action(context.getString(R.string.graph_save), R.drawable.round_check_circle_24, closes = false) {
        val numbers = listOf(value, min, max, step).map { graphNumberOrNull(it.text.toString()) ?: Double.NaN }
        // A value outside of the limits moves them
        val changed = GraphSlider(numbers[0], minOf(numbers[1], numbers[0]), maxOf(numbers[2], numbers[0]), numbers[3])
        if (numbers.none { it.isNaN() } && changed.isValid) {
            onSave(changed)
            sheet.dismiss()
        } else note.isVisible = true
    }
    sheet.show()
}
