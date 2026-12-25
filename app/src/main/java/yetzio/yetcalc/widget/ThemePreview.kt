package yetzio.yetcalc.widget

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import androidx.annotation.ColorInt

/** A circle split into the colors of a theme: the accent color above, the background and the color of = below. */
class ThemePreview(
    private val density: Float, @ColorInt private val background: Int, @ColorInt private val accent: Int, @ColorInt private val equals: Int
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val circle = RectF()

    override fun getIntrinsicWidth() = (28 * density).toInt()
    override fun getIntrinsicHeight() = intrinsicWidth

    override fun draw(canvas: Canvas) {
        val size = minOf(bounds.width(), bounds.height()) - 3 * density
        circle.set(0f, 0f, size, size)
        circle.offset(bounds.exactCenterX() - size / 2, bounds.exactCenterY() - size / 2)

        paint.style = Paint.Style.FILL
        for ((color, start, sweep) in listOf(Triple(accent, 180f, 180f), Triple(background, 90f, 90f), Triple(equals, 0f, 90f))) {
            paint.color = color
            canvas.drawArc(circle, start, sweep, true, paint)
        }

        // Keeps a part visible that has the same color as the card
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f * density
        paint.color = accent
        canvas.drawOval(circle, paint)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
