package yetzio.yetcalc.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.withClip
import yetzio.yetcalc.R
import yetzio.yetcalc.utils.getThemeColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

private const val TURN = 2 * PI.toFloat()
private const val FILL_TIME = 250f
private const val CHECK_TIME = 260f

/** Takes the place of a button while something is installed: waves fill it, signs hop, and a check mark ends it. */
class InstallingView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val isMoving = ValueAnimator.areAnimatorsEnabled()
    private val density = resources.displayMetrics.density
    private val accent = context.getThemeColor(R.attr.calcTextDefaultColor)
    private val onAccent = context.getThemeColor(R.attr.calcBackgroundDefault)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = onAccent
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = ResourcesCompat.getFont(context, R.font.nunitosans)
    }
    private val pill = Path()
    private val waves = Path()
    private var start = 0L
    private var end: Long? = null
    private var inset = 0f

    /** The times come from outside, so that the picture goes on when the list is drawn again. The [inset] is the one of the button. */
    fun show(start: Long, end: Long?, inset: Int) {
        this.start = start
        this.end = end
        this.inset = inset.toFloat()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        val time = if (isMoving) (now - start) / 1000f else 0f
        val sinceEnd = end?.let { if (isMoving) (now - it).toFloat() else FILL_TIME + CHECK_TIME }
        // Small files come at once and their size is not known before, so this only gets slower until the end is there
        val waiting = if (isMoving) 0.85f * (1 - exp(-((end ?: now) - start) / 500f)) else 0.5f
        val part = if (sinceEnd == null) waiting else waiting + (1 - waiting) * min(1f, sinceEnd / FILL_TIME)

        val top = inset
        val bottom = height - inset
        val radius = (bottom - top) / 2
        pill.rewind()
        pill.addRoundRect(0f, top, width.toFloat(), bottom, radius, radius, Path.Direction.CW)
        canvas.withClip(pill) {
            drawColor((accent and 0xFFFFFF) or (0x38 shl 24))
            // A bit more than full, so that no wave is left at the end
            val level = bottom - (bottom - top + 4 * density) * part
            // The one behind is lighter and runs the other way
            drawWaves(this, level - density, time * -3.2f, bottom, (accent and 0xFFFFFF) or (0x70 shl 24))
            if (sinceEnd == null || sinceEnd < FILL_TIME) drawSigns(this, time, accent)
            drawWaves(this, level, time * 4.5f, bottom, accent)
            // The part of the signs that is under the waves
            if (sinceEnd == null || sinceEnd < FILL_TIME) withClip(waves) { drawSigns(this, time, onAccent) }
        }
        if (sinceEnd != null && sinceEnd >= FILL_TIME) drawCheck(canvas, min(1f, (sinceEnd - FILL_TIME) / CHECK_TIME))
        if (isMoving && isShown) postInvalidateOnAnimation()
    }

    private fun drawWaves(canvas: Canvas, level: Float, shift: Float, bottom: Float, color: Int) {
        waves.rewind()
        waves.moveTo(0f, bottom)
        val steps = 32
        for (i in 0..steps) {
            val x = width * i / steps.toFloat()
            waves.lineTo(x, level + 2.2f * density * sin(x / width * TURN * 1.6f + shift))
        }
        waves.lineTo(width.toFloat(), bottom)
        waves.close()
        fill.color = color
        canvas.drawPath(waves, fill)
    }

    private fun drawSigns(canvas: Canvas, time: Float, color: Int) {
        text.color = color
        text.textSize = 18 * density
        for ((i, sign) in listOf("+", "×", "÷").withIndex()) {
            val hop = abs(sin(time * 5 - i * 0.7f)) * 4 * density
            val x = width / 2f + (i - 1) * 17 * density
            canvas.drawText(sign, x, height / 2f + 2 * density - hop - (text.ascent() + text.descent()) / 2, text)
        }
    }

    private fun drawCheck(canvas: Canvas, part: Float) {
        // Gets a little too big before it settles
        val scale = (1 - (1 - part) * (1 - part)) + 0.35f * sin(part * PI.toFloat())
        canvas.save()
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(scale * density, scale * density)
        line.strokeWidth = 2.6f
        canvas.drawLines(floatArrayOf(-6.5f, 0.3f, -2f, 4.8f, -2f, 4.8f, 7f, -4.6f), line)
        canvas.restore()
    }

    companion object {
        /** How long installing is shown at least, and how long the end takes, in milliseconds. */
        val minimum get() = if (ValueAnimator.areAnimatorsEnabled()) 900L else 0L
        val ending get() = if (ValueAnimator.areAnimatorsEnabled()) 750L else 0L
    }
}
