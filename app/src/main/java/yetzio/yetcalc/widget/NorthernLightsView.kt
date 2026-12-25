package yetzio.yetcalc.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import yetzio.yetcalc.R
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/** The background of the hidden version screen: moving northern lights and stars above mountains. */
class NorthernLightsView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private class Star(val x: Float, val y: Float, val size: Float, val phase: Float)

    private val density = resources.displayMetrics.density
    private val sky = BitmapFactory.decodeResource(resources, R.drawable.northern_lights)
    private val skyPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val target = RectF()
    private val farMountains = Path()
    private val nearMountains = Path()
    private val stars = Random(7).let { random ->
        List(45) { Star(random.nextFloat(), random.nextFloat() * 0.55f, 0.5f + random.nextFloat() * 0.9f, random.nextFloat()) }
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
        mountains(farMountains, 0.80f, 0.86f, 0.74f, 0.84f, 0.77f, 0.87f, 0.79f)
        mountains(nearMountains, 0.90f, 0.84f, 0.93f, 0.88f, 0.95f, 0.86f, 0.91f)
    }

    private fun mountains(path: Path, vararg heights: Float) {
        path.rewind()
        path.moveTo(0f, height.toFloat())
        heights.forEachIndexed { index, y -> path.lineTo(width * index / (heights.size - 1f), height * y) }
        path.lineTo(width.toFloat(), height.toFloat())
        path.close()
    }

    override fun onDraw(canvas: Canvas) {
        // The picture is larger than the view, so that it can move without showing its edges
        val scale = max(width / sky.width.toFloat(), height / sky.height.toFloat()) * (1.16f + 0.03f * wave(1, 0.25f))
        val skyWidth = sky.width * scale
        val skyHeight = sky.height * scale
        val left = (width - skyWidth) / 2 + width * 0.05f * wave(1)
        val top = (height - skyHeight) / 2
        target.set(left, top, left + skyWidth, top + skyHeight)
        canvas.drawBitmap(sky, null, target, skyPaint)

        paint.color = Color.WHITE
        for (star in stars) {
            paint.alpha = (130 + 90 * wave(6, star.phase)).toInt()
            canvas.drawCircle(star.x * width, star.y * height, star.size * density, paint)
        }

        paint.color = FAR_COLOR
        canvas.drawPath(farMountains, paint)
        paint.color = NEAR_COLOR
        canvas.drawPath(nearMountains, paint)
    }

    private companion object {
        const val FAR_COLOR = 0xFF0B2622.toInt()
        const val NEAR_COLOR = 0xFF05130F.toInt()
    }
}
