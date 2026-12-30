package yetzio.yetcalc.widget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import androidx.core.content.res.ResourcesCompat
import yetzio.yetcalc.R
import yetzio.yetcalc.component.MINUTES_PER_DAY
import yetzio.yetcalc.component.blend
import yetzio.yetcalc.component.contrast
import yetzio.yetcalc.component.isDark
import yetzio.yetcalc.utils.getThemeColor
import java.text.NumberFormat
import kotlin.math.min

/**
 * The hours of a place during the day of the user, so that the strips of several places can be compared from top to bottom.
 * The brightest part is from 9 to 17, the darkest is night.
 */
class HourStripView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    val scrubber = TimeScrubber(this)
    private var minute = 0
    private var ahead = 0

    private val density = resources.displayMetrics.density
    private val background = context.getThemeColor(R.attr.boxBackgroundColor)
    private val textColor = context.getThemeColor(R.attr.textExpressionColor)
    private val page = context.getThemeColor(R.attr.calcBackgroundDefault)
    private val accent = context.getThemeColor(R.attr.calcTextDefaultColor)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = if (isInEditMode) null else ResourcesCompat.getFont(context, R.font.nunitosans)
        textSize = min(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, resources.displayMetrics), 15 * density)
        textAlign = Paint.Align.CENTER
    }
    private val numbers = NumberFormat.getIntegerInstance()
    private val bar = RectF()
    private val shape = Path()

    /** The [minute] is the time of day of the user, and the place is [ahead] minutes of it. */
    fun show(minute: Int, ahead: Int) {
        this.minute = minute
        this.ahead = ahead
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (36 * density).toInt())

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent) = scrubber.onTouch(event)

    // From night to day, which is always the brightest
    private val shades = listOf(page, blend(background, accent, 0.4), blend(background, accent, 0.75))
        .let { if (isDark(page)) it else it.reversed() }

    private fun colorOf(hour: Int) = when (hour) {
        in 9..16 -> shades[2]
        in 6..20 -> shades[1]
        else -> shades[0]
    }

    override fun onDraw(canvas: Canvas) {
        bar.set(0f, 5 * density, width.toFloat(), height - 5 * density)
        shape.reset()
        shape.addRoundRect(bar, 9 * density, 9 * density, Path.Direction.CW)
        val hourWidth = width / 24f

        canvas.save()
        canvas.clipPath(shape)
        // Hours that are cut at the edges are drawn too, zones can differ by parts of an hour
        val start = Math.floorDiv(ahead, 60)
        fun left(hour: Int) = (hour * 60 - ahead) / 60f * hourWidth
        for (hour in start..start + 24) {
            fill.color = colorOf(hour.mod(24))
            canvas.drawRect(left(hour), bar.top, left(hour) + hourWidth - density, bar.bottom, fill)
        }
        // On top of all hours, because large numbers are wider than one
        for (hour in start..start + 24) {
            val local = hour.mod(24)
            val left = left(hour)
            if (local % 3 == 0 && left >= 0 && left + hourWidth <= width) {
                text.color = listOf(textColor, page).maxBy { contrast(it, colorOf(local)) }
                canvas.drawText(numbers.format(local), left + hourWidth / 2, bar.centerY() + text.textSize * 0.36f, text)
            }
        }
        canvas.restore()

        val x = (minute.toFloat() / MINUTES_PER_DAY * width).coerceIn(3 * density, width - 3 * density)
        fill.color = background
        canvas.drawRoundRect(x - 3 * density, 0f, x + 3 * density, height.toFloat(), 3 * density, 3 * density, fill)
        fill.color = textColor
        canvas.drawRoundRect(x - 1.5f * density, 0f, x + 1.5f * density, height.toFloat(), 2 * density, 2 * density, fill)
    }
}
