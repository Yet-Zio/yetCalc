package yetzio.yetcalc.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.content.res.ResourcesCompat
import yetzio.yetcalc.R
import yetzio.yetcalc.component.MINUTES_PER_DAY
import yetzio.yetcalc.component.blend
import yetzio.yetcalc.component.contrast
import yetzio.yetcalc.component.readableOn
import yetzio.yetcalc.utils.getThemeColor
import java.text.NumberFormat
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val MAX_SIZE = 340f

/** A clock for 24 hours with noon at the top. It has a hand for every place, and the lower half is night. */
class WorldClockView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    class Hand(val label: String, val minute: Int, val isHome: Boolean)

    var hands = listOf<Hand>()
        set(value) {
            // The place of the user is drawn last, so that it is on top
            field = value.sortedBy { it.isHome }
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val font = if (isInEditMode) null else ResourcesCompat.getFont(context, R.font.nunitosans)
    private val ringColor = blend(
        context.getThemeColor(R.attr.boxBackgroundColor), context.getThemeColor(R.attr.textExpressionColor), 0.12
    )
    private val numberColor = context.getThemeColor(R.attr.textResultColor)
    private val dayColor: Int
    private val nightColor: Int
    private val accent = context.getThemeColor(R.attr.calcTextDefaultColor)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font }
    private val disc = RectF()
    private val numbers = NumberFormat.getIntegerInstance()

    init {
        val colors = listOf(R.attr.textExpressionColor, R.attr.calcBackgroundDefault).map { context.getThemeColor(it) }
        dayColor = colors.maxBy { contrast(it, 0xFF000000.toInt()) }
        nightColor = colors.minBy { contrast(it, 0xFF000000.toInt()) }
    }

    private fun sp(size: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, resources.displayMetrics)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(width, min(width, (MAX_SIZE * density).toInt()))
    }

    override fun onDraw(canvas: Canvas) {
        val centerX = width / 2f
        val centerY = height / 2f
        val outer = min(centerX, centerY)
        // Large fonts must not take the space of the clock itself
        val numberSize = min(sp(12f), outer * 0.1f)
        val radius = outer - numberSize * 2.1f

        fill.color = ringColor
        canvas.drawCircle(centerX, centerY, outer, fill)
        disc.set(centerX - radius, centerY - radius, centerX + radius, centerY + radius)
        fill.color = nightColor
        canvas.drawArc(disc, 0f, 180f, true, fill)
        fill.color = dayColor
        canvas.drawArc(disc, 180f, 180f, true, fill)

        drawHours(canvas, centerX, centerY, radius, numberSize)
        drawSunAndMoon(canvas, centerX, centerY, radius)

        // Places with the same time share a hand
        for (group in hands.groupBy { it.minute }.values.sortedBy { hands -> hands.any { it.isHome } }) {
            drawHand(canvas, centerX, centerY, radius, group)
        }

        fill.color = ringColor
        canvas.drawCircle(centerX, centerY, 7 * density, fill)
        fill.color = accent
        canvas.drawCircle(centerX, centerY, 4.5f * density, fill)
    }

    private fun drawHours(canvas: Canvas, centerX: Float, centerY: Float, radius: Float, size: Float) {
        text.textAlign = Paint.Align.CENTER
        text.textSize = size
        text.isFakeBoldText = false
        text.color = numberColor
        fill.color = numberColor
        val distance = radius + size * 1.05f
        for (hour in 0 until 24) {
            val angle = Math.toRadians((hour - 12) * 15.0)
            val x = centerX + distance * sin(angle).toFloat()
            val y = centerY - distance * cos(angle).toFloat()
            if (hour % 3 == 0) canvas.drawText(numbers.format(hour), x, y + size * 0.36f, text)
            else canvas.drawCircle(x, y, 1.2f * density, fill)
        }
    }

    private fun drawSunAndMoon(canvas: Canvas, centerX: Float, centerY: Float, radius: Float) {
        val size = radius * 0.07f
        val distance = radius * 0.3f
        line.strokeWidth = 1.6f * density
        line.color = withAlpha(nightColor, 110)
        fill.color = line.color
        canvas.drawCircle(centerX, centerY - distance, size * 0.75f, fill)
        for (ray in 0 until 8) {
            val x = sin(ray * Math.PI / 4).toFloat()
            val y = cos(ray * Math.PI / 4).toFloat()
            canvas.drawLine(
                centerX + x * size * 1.25f, centerY - distance + y * size * 1.25f,
                centerX + x * size * 1.7f, centerY - distance + y * size * 1.7f, line
            )
        }

        fill.color = withAlpha(dayColor, 140)
        canvas.drawCircle(centerX, centerY + distance, size * 1.2f, fill)
        fill.color = nightColor
        canvas.drawCircle(centerX + size * 0.6f, centerY + distance - size * 0.35f, size, fill)
    }

    private fun drawHand(canvas: Canvas, centerX: Float, centerY: Float, radius: Float, group: List<Hand>) {
        val minute = group.first().minute
        val isHome = group.any { it.isHome }
        val isDay = minute in MINUTES_PER_DAY / 4 until MINUTES_PER_DAY * 3 / 4
        val background = if (isDay) dayColor else nightColor
        val color = if (isHome) readableOn(accent, background) else if (isDay) nightColor else dayColor

        canvas.save()
        // The hand is drawn to the right and turned, noon is at the top
        val degrees = minute * 360f / MINUTES_PER_DAY + 90f
        canvas.rotate(degrees, centerX, centerY)
        val end = radius - 8 * density
        line.color = color
        line.strokeWidth = (if (isHome) 3.5f else 1.8f) * density
        canvas.drawLine(centerX, centerY, centerX + end, centerY, line)
        fill.color = color
        canvas.drawCircle(centerX + end, centerY, (if (isHome) 5f else 3.5f) * density, fill)

        text.color = color
        text.textSize = min(sp(if (isHome) 13f else 12f), radius * 0.11f)
        text.isFakeBoldText = isHome
        val names = group.sortedByDescending { it.isHome }.joinToString(", ") { it.label }
        val label = TextUtils.ellipsize(names, text, radius * 0.66f, TextUtils.TruncateAt.END).toString()
        val gap = 4 * density
        // On the left side the name would be upside down
        if (minute < MINUTES_PER_DAY / 2) {
            canvas.rotate(180f, centerX, centerY)
            text.textAlign = Paint.Align.LEFT
            canvas.drawText(label, centerX - end + 9 * density, centerY - gap, text)
        } else {
            text.textAlign = Paint.Align.RIGHT
            canvas.drawText(label, centerX + end - 9 * density, centerY - gap, text)
        }
        canvas.restore()
    }

    private fun withAlpha(color: Int, alpha: Int) = color and 0xFFFFFF or (alpha shl 24)
}
