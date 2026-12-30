package yetzio.yetcalc.widget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import androidx.core.content.res.ResourcesCompat
import yetzio.yetcalc.R
import yetzio.yetcalc.component.City
import yetzio.yetcalc.component.Sun
import yetzio.yetcalc.component.WorldMap
import yetzio.yetcalc.component.blend
import yetzio.yetcalc.component.wrapDegrees
import yetzio.yetcalc.utils.getThemeColor
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.min

/** A world map that turns below the sun: it is noon in the middle and midnight at the edges. */
class WorldMapView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    val scrubber = TimeScrubber(this)
    private var time = Instant.now()
    private var cities = listOf<City>()
    private var home: City? = null

    private val density = resources.displayMetrics.density
    private val background = context.getThemeColor(R.attr.boxBackgroundColor)
    private val textColor = context.getThemeColor(R.attr.textExpressionColor)
    private val accent = context.getThemeColor(R.attr.calcTextDefaultColor)
    private val night = blend(background, textColor, 0.2)
    private val dusk = blend(background, textColor, 0.38)
    private val day = blend(background, textColor, 0.62)

    private val dots = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = if (isInEditMode) null else ResourcesCompat.getFont(context, R.font.nunitosans)
        textSize = min(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, resources.displayMetrics), 18 * density)
        strokeWidth = 4 * density
        strokeJoin = Paint.Join.ROUND
    }

    // The land for each of the three colors, as x and y
    private val points = List(3) { FloatArray(WorldMap.COLUMNS * WorldMap.rowCount * 2) }
    private val counts = IntArray(3)

    fun show(time: Instant, cities: List<City>, home: City) {
        this.time = time
        this.cities = cities
        this.home = home
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(width, width * WorldMap.rowCount / WorldMap.COLUMNS)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent) = scrubber.onTouch(event)

    override fun onDraw(canvas: Canvas) {
        val sun = Sun(time)
        val utc = time.atOffset(ZoneOffset.UTC)
        val center = (720 - utc.hour * 60 - utc.minute) / 4.0
        fun x(longitude: Double) = ((wrapDegrees(longitude - center) + 180) / 360 * width).toFloat()
        val cell = width.toFloat() / WorldMap.COLUMNS

        counts.fill(0)
        for (row in 0 until WorldMap.rowCount) {
            for (column in 0 until WorldMap.COLUMNS) {
                if (!WorldMap.isLand(row, column)) continue
                val longitude = WorldMap.longitude(column)
                val height = sun.height(WorldMap.latitude(row), longitude)
                // The sky is still bright until the sun is about 6 degrees below the horizon
                val color = if (height > 0) 2 else if (height > -0.1) 1 else 0
                points[color][counts[color]++] = x(longitude)
                points[color][counts[color]++] = (row + 0.5f) * cell
            }
        }
        dots.strokeWidth = cell * 0.72f
        for ((index, color) in listOf(night, dusk, day).withIndex()) {
            dots.color = color
            canvas.drawPoints(points[index], 0, counts[index], dots)
        }
        drawCities(canvas, ::x, cell)
    }

    private fun drawCities(canvas: Canvas, x: (Double) -> Float, cell: Float) {
        val shown = cities.filter { it.latitude != null && it.longitude != null }.sortedByDescending { it === home }
        val markers = shown.map { city ->
            val y = ((WorldMap.TOP - city.latitude!!) / WorldMap.DEGREES).toFloat() * cell
            Triple(city, x(city.longitude!!), y.coerceIn(0f, height.toFloat()))
        }
        for ((city, cityX, cityY) in markers) {
            fill.color = background
            canvas.drawCircle(cityX, cityY, (if (city === home) 7f else 5f) * density, fill)
            fill.color = if (city === home) accent else textColor
            canvas.drawCircle(cityX, cityY, (if (city === home) 5f else 3.2f) * density, fill)
        }

        // Names that would cover another one are left out, the cards below have all of them
        val used = mutableListOf<RectF>()
        for ((city, cityX, cityY) in markers) {
            text.isFakeBoldText = city === home
            val gap = 9 * density
            val textWidth = text.measureText(city.name)
            val left = if (cityX + gap + textWidth < width) cityX + gap else cityX - gap - textWidth
            val baseline = (cityY + text.textSize * 0.35f).coerceIn(text.textSize, height - 4 * density)
            val area = RectF(left, baseline - text.textSize, left + textWidth, baseline + text.textSize * 0.2f)
            if (left < 0 || used.any { RectF.intersects(it, area) }) continue
            used += area

            text.style = Paint.Style.STROKE
            text.color = background
            canvas.drawText(city.name, left, baseline, text)
            text.style = Paint.Style.FILL
            text.color = if (city === home) accent else textColor
            canvas.drawText(city.name, left, baseline, text)
        }
    }
}
