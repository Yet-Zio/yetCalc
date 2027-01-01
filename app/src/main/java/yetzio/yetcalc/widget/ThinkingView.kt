package yetzio.yetcalc.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.core.content.res.ResourcesCompat
import yetzio.yetcalc.R
import yetzio.yetcalc.utils.getThemeColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val TURN = 2 * PI.toFloat()
private const val WAVES = 14
// The language model needs the processor more than the picture does
private const val FRAME_TIME = 40L
private const val AROUND_SIZE = 12f

/** A small calculator that thinks, with signs around it, in a ring of waves that shows the progress. */
class ThinkingView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    /** From 0 to 1, or null while it is not known. */
    var progress: Float? = null
        set(value) {
            field = value
            if (!isMoving) shown = value ?: 0f
            invalidate()
        }
    /** The calculator is happy once it knows what to write. */
    var isWriting = false
        set(value) { field = value; invalidate() }

    /** Pictures that circle the calculator instead of the signs. */
    var around: List<Drawable> = emptyList()
    /** How long one picture of the animation stays, in milliseconds. */
    var frameTime = FRAME_TIME

    private val isMoving = ValueAnimator.areAnimatorsEnabled()
    private val start = SystemClock.uptimeMillis()
    private var shown = 0f

    private val accent = context.getThemeColor(R.attr.calcTextDefaultColor)
    private val bodyColor = context.getThemeColor(R.attr.equalsButtonColor)
    private val screenColor = context.getThemeColor(R.attr.calcBackgroundDefault)
    private val signColor = context.getThemeColor(R.attr.textResultColor)

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = ResourcesCompat.getFont(context, R.font.nunitosans)
    }
    private val path = Path()
    private val signs = listOf("+", "π", "×", "√", "÷", "%")

    private fun faded(color: Int, part: Float) = (color and 0xFFFFFF) or (((color ushr 24) * part.coerceIn(0f, 1f)).toInt() shl 24)

    override fun onDraw(canvas: Canvas) {
        val time = if (isMoving) (SystemClock.uptimeMillis() - start) / 1000f else 0f
        // One unit is a hundredth of the view
        val unit = min(width, height) / 100f
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(unit, unit)
        drawRing(canvas, time)
        if (around.isEmpty()) drawSigns(canvas, time) else drawAround(canvas, time)
        drawCalculator(canvas, time)
        canvas.restore()
        if (isMoving && isShown) postInvalidateDelayed(frameTime)
    }

    private fun drawRing(canvas: Canvas, time: Float) {
        val target = progress
        val from: Float
        val length: Float
        if (target == null) {
            from = time * 0.35f
            length = 0.18f + 0.1f * sin(time * 2)
        } else {
            // Follows slowly, so that the steps are not seen, and never goes back
            if (isMoving) shown += (target - shown).coerceAtLeast(0f) * 0.12f
            from = 0f
            length = shown
        }
        line.strokeWidth = 3.4f
        line.color = faded(accent, 0.2f)
        if (length < 0.97f) {
            path.rewind()
            // A gap on both sides, because the ends are round
            path.addArc(-45f, -45f, 45f, 45f, (from + length) * 360 - 90 + 6, (1 - length) * 360 - 12)
            canvas.drawPath(path, line)
        }
        line.color = accent
        path.rewind()
        val steps = (length * 220).toInt().coerceAtLeast(1)
        for (i in 0..steps) {
            val part = length * i / steps
            val angle = (from + part) * TURN - TURN / 4
            // The waves run along the ring, and are flat at its ends
            val edge = min(1f, min(part, length - part) * 25)
            val radius = 45f + 1.7f * edge * sin((from + part) * TURN * WAVES - time * 5)
            val x = radius * cos(angle)
            val y = radius * sin(angle)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, line)
    }

    private fun drawSigns(canvas: Canvas, time: Float) {
        for ((i, sign) in signs.withIndex()) {
            val angle = TURN * i / signs.size + time * 0.5f
            val beat = sin(time * 2.2f + i * 1.7f)
            text.textSize = 10f + 1.8f * beat
            text.color = faded(if (i % 2 == 0) accent else signColor, 0.75f + 0.25f * beat)
            val radius = 33.5f + 1.5f * beat
            canvas.drawText(sign, radius * cos(angle), radius * sin(angle) - (text.ascent() + text.descent()) / 2, text)
        }
    }

    private fun drawAround(canvas: Canvas, time: Float) {
        for ((i, picture) in around.withIndex()) {
            val angle = TURN * i / around.size + time * 0.7f
            val beat = sin(time * 2.2f + i * 1.7f)
            canvas.save()
            canvas.translate(33f * cos(angle), 33f * sin(angle))
            // Drawables have whole numbers as bounds, so they are drawn large and made smaller
            val scale = (AROUND_SIZE + 1.5f * beat) / 100
            canvas.scale(scale, scale)
            picture.setBounds(-50, -50, 50, 50)
            picture.draw(canvas)
            canvas.restore()
        }
    }

    private fun drawCalculator(canvas: Canvas, time: Float) {
        canvas.save()
        // Hops a little and leans from side to side
        canvas.translate(0f, -1.6f * kotlin.math.abs(sin(time * 3)))
        canvas.rotate(5f * sin(time * 1.5f))
        fill.color = bodyColor
        canvas.drawRoundRect(-15f, -20f, 15f, 20f, 6f, 6f, fill)
        fill.color = screenColor
        canvas.drawRoundRect(-11.5f, -16.5f, 11.5f, 1f, 3.5f, 3.5f, fill)
        drawFace(canvas, time)

        // One key after the other is pressed, in an order that looks random
        val pressed = (time * 5).toInt().let { (it * 7 + it / 6) % 6 }
        for (key in 0 until 6) {
            fill.color = if (key == pressed && isMoving) accent else faded(screenColor, 0.55f)
            val x = -8f + 8f * (key % 3)
            val y = 6.5f + 7f * (key / 3)
            canvas.drawCircle(x, y, if (key == pressed && isMoving) 2.9f else 2.5f, fill)
        }
        canvas.restore()
    }

    private fun drawFace(canvas: Canvas, time: Float) {
        line.color = accent
        line.strokeWidth = 1.6f
        fill.color = accent
        if (isWriting) {
            for (x in listOf(-5f, 5f)) canvas.drawArc(x - 2.2f, -11f, x + 2.2f, -6f, 200f, 140f, false, line)
            canvas.drawArc(-3f, -8f, 3f, -2.5f, 20f, 140f, false, line)
            return
        }
        // Looks up at the signs while it thinks, and blinks from time to time
        val lookX = 2.2f * sin(time * 0.9f)
        val lookY = -0.8f + 0.8f * cos(time * 0.7f)
        val isBlinking = isMoving && time % 3.1f > 2.95f
        for (x in listOf(-5f, 5f)) {
            if (isBlinking) canvas.drawLine(x + lookX - 1.8f, -9f + lookY, x + lookX + 1.8f, -9f + lookY, line)
            else canvas.drawOval(x + lookX - 1.7f, -11.4f + lookY, x + lookX + 1.7f, -6.8f + lookY, fill)
        }
        canvas.drawLine(-1.6f + lookX * 0.6f, -3f, 1.8f + lookX * 0.6f, -3.4f, line)
    }
}
