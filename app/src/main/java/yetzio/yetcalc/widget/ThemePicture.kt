package yetzio.yetcalc.widget

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import yetzio.yetcalc.component.ColorRole
import yetzio.yetcalc.component.ColorTheme

/** A small calculator in the colors of a theme. */
class ThemePicture(private val density: Float, theme: ColorTheme) : Drawable() {
    private val colors = theme.readable().colors
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val area = RectF()

    override fun getIntrinsicWidth() = (60 * density).toInt()
    override fun getIntrinsicHeight() = (84 * density).toInt()

    private fun fill(canvas: Canvas, role: ColorRole, left: Float, top: Float, right: Float, bottom: Float, radius: Float) {
        paint.style = Paint.Style.FILL
        paint.color = colors.getValue(role)
        area.set(left, top, right, bottom)
        canvas.drawRoundRect(area, radius, radius, paint)
    }

    override fun draw(canvas: Canvas) {
        val saved = canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        val width = bounds.width().toFloat()
        val height = bounds.height().toFloat()
        val unit = width / 60
        fill(canvas, ColorRole.BACKGROUND, 0f, 0f, width, height, 10 * unit)
        fill(canvas, ColorRole.BOX, 6 * unit, 6 * unit, 30 * unit, 13 * unit, 3.5f * unit)
        fill(canvas, ColorRole.TEXT, 24 * unit, 19 * unit, 54 * unit, 23 * unit, 2 * unit)
        fill(canvas, ColorRole.SECONDARY_TEXT, 36 * unit, 26 * unit, 54 * unit, 29 * unit, 1.5f * unit)

        val keypad = 34 * unit
        fill(canvas, ColorRole.KEYPAD, 0f, keypad, width, height, 10 * unit)
        for (row in 0..3) for (column in 0..3) {
            val x = (10.5f + column * 13) * unit
            val y = keypad + (8 + row * 11.5f) * unit
            val role = when {
                row == 3 && column == 3 -> ColorRole.EQUALS
                row == 0 && column == 0 -> ColorRole.CLEAR
                column == 3 -> ColorRole.PRESSED
                else -> ColorRole.ACCENT
            }
            val size = (if (role == ColorRole.EQUALS || role == ColorRole.PRESSED) 4.6f else 2.4f) * unit
            fill(canvas, role, x - size, y - size, x + size, y + size, size)
        }

        // Otherwise a theme like the one in use would have no edge
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = density
        paint.color = colors.getValue(ColorRole.SECONDARY_TEXT)
        paint.alpha = 90
        area.set(density / 2, density / 2, width - density / 2, height - density / 2)
        canvas.drawRoundRect(area, 10 * unit, 10 * unit, paint)
        canvas.restoreToCount(saved)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
