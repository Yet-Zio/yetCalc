package yetzio.yetcalc.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** The background of the hidden version screen: a meadow at dusk. Its flowers are the rose curves r = |cos(nθ/2)| of the graphing mode. */
class BloomView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    /** [x] and [y] are parts of the view, [size] is the radius in dp. */
    private class Flower(val x: Float, val y: Float, val size: Float, petals: Int, val outer: Int, val inner: Int, val phase: Float) {
        val petals = rose(petals)
        val stem = Path()
    }

    private class Petal(val x: Float, val y: Float, val size: Float, val phase: Float, val color: Int)

    private val density = resources.displayMetrics.density
    private val skyPaint = Paint()
    private val sunPaint = Paint()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = STEM
    }
    private val farHill = Path()
    private val nearHill = Path()

    // From back to front
    private val flowers = listOf(
        Flower(0.27f, 0.72f, 13f, 5, PEACH, WINE, 0.1f),
        Flower(0.73f, 0.70f, 14f, 6, LILAC, WINE, 0.6f),
        Flower(0.40f, 0.79f, 11f, 5, PINK, GOLD, 0.35f),
        Flower(0.61f, 0.80f, 12f, 7, CREAM, PEACH, 0.8f),
        Flower(0.10f, 0.60f, 25f, 7, PINK, WINE, 0.25f),
        Flower(0.90f, 0.57f, 27f, 5, GOLD, WINE, 0.7f),
        Flower(0.20f, 0.83f, 21f, 6, CREAM, PINK, 0.5f),
        Flower(0.80f, 0.82f, 22f, 7, PINK, GOLD, 0f),
        Flower(0.04f, 0.86f, 20f, 5, LILAC, GOLD, 0.9f),
        Flower(0.97f, 0.87f, 19f, 6, PEACH, WINE, 0.4f)
    )
    private val petals = Random(11).let { random ->
        List(16) {
            Petal(random.nextFloat(), random.nextFloat(), 2f + random.nextFloat() * 2f, random.nextFloat(), listOf(PINK, PEACH, CREAM, LILAC)[it % 4])
        }
    }

    // Everything repeats after one round, so the animation has no visible start. It stands still if animations are turned off
    private var progress = 0f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 24_000
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            progress = it.animatedValue as Float
            invalidate()
        }
    }

    private fun wave(rounds: Int, phase: Float = 0f) = sin(2 * PI * (progress * rounds + phase)).toFloat()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (ValueAnimator.areAnimatorsEnabled()) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        if (width == 0 || height == 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        skyPaint.shader = LinearGradient(0f, 0f, 0f, h * 0.8f, SKY, null, Shader.TileMode.CLAMP)
        sunPaint.shader = RadialGradient(w / 2, h * 0.62f, h * 0.45f, SUN, 0, Shader.TileMode.CLAMP)
        hill(farHill, 0.74f, 0.66f, 0.76f)
        hill(nearHill, 0.80f, 0.90f, 0.78f)
        for (flower in flowers) flower.stem.apply {
            // Ends at 0, so that it can turn with the flower around its root
            val length = h * (1.05f - flower.y)
            rewind()
            moveTo(0f, 0f)
            quadTo(flower.size * density * 0.5f, -length / 2, 0f, -length)
        }
    }

    private fun hill(path: Path, left: Float, middle: Float, right: Float) {
        path.rewind()
        path.moveTo(0f, height.toFloat())
        path.lineTo(0f, height * left)
        path.quadTo(width / 2f, height * (2 * middle - (left + right) / 2), width.toFloat(), height * right)
        path.lineTo(width.toFloat(), height.toFloat())
        path.close()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawPaint(skyPaint)
        canvas.drawPaint(sunPaint)
        paint.color = FAR_HILL
        canvas.drawPath(farHill, paint)
        paint.color = NEAR_HILL
        canvas.drawPath(nearHill, paint)

        for (flower in flowers) draw(canvas, flower)

        for (petal in petals) {
            // Falls through the whole view once per round
            val y = (petal.y + progress) % 1f
            val x = petal.x + 0.05f * wave(3, petal.phase)
            paint.color = petal.color
            paint.alpha = (200 * sin(PI * y)).toInt()
            canvas.save()
            canvas.translate(x * width, y * height)
            canvas.rotate(360 * (progress * 3 + petal.phase))
            val size = petal.size * density
            canvas.drawOval(-size, -size / 2, size, size / 2, paint)
            canvas.restore()
        }
    }

    private fun draw(canvas: Canvas, flower: Flower) {
        val radius = flower.size * density * (1f + 0.06f * wave(4, flower.phase))
        canvas.save()
        canvas.translate(flower.x * width, height * 1.05f)
        canvas.rotate(3f * wave(5, flower.phase))
        stemPaint.strokeWidth = flower.size * density * 0.13f
        canvas.drawPath(flower.stem, stemPaint)
        canvas.translate(0f, -height * (1.05f - flower.y))
        canvas.rotate(12f * wave(1, flower.phase))
        canvas.scale(radius, radius)
        paint.color = flower.outer
        canvas.drawPath(flower.petals, paint)
        canvas.scale(0.55f, 0.55f)
        paint.color = flower.inner
        paint.alpha = 150
        canvas.drawPath(flower.petals, paint)
        paint.color = HEART
        canvas.drawCircle(0f, 0f, 0.34f, paint)
        canvas.restore()
    }

    private companion object {
        const val PINK = 0xFFFF7FA8.toInt()
        const val PEACH = 0xFFFFA36B.toInt()
        const val GOLD = 0xFFFFD166.toInt()
        const val CREAM = 0xFFFFEBD6.toInt()
        const val LILAC = 0xFFC9A0F5.toInt()
        const val WINE = 0xFF9E2A5B.toInt()
        const val HEART = 0xFF5A2A1C.toInt()
        const val STEM = 0xFF2F6B4A.toInt()
        const val FAR_HILL = 0xFF3B2350.toInt()
        const val NEAR_HILL = 0xFF17301F.toInt()
        const val SUN = 0xB3FFB26B.toInt()
        val SKY = intArrayOf(0xFF241640.toInt(), 0xFF6B2A66.toInt(), 0xFFC9506A.toInt())

        /** A rose curve with the radius 1. */
        fun rose(petals: Int) = Path().apply {
            val steps = petals * 24
            for (i in 0 until steps) {
                val angle = 2 * PI * i / steps
                val r = abs(cos(petals * angle / 2))
                val x = (r * cos(angle)).toFloat()
                val y = (r * sin(angle)).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }
}
