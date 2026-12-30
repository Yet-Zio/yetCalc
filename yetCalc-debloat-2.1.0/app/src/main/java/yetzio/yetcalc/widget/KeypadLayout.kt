package yetzio.yetcalc.widget

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.text.Layout
import android.text.TextPaint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import com.google.android.material.button.MaterialButton
import yetzio.yetcalc.R
import yetzio.yetcalc.component.blend
import yetzio.yetcalc.component.contrast
import yetzio.yetcalc.utils.getThemeColor
import kotlin.math.abs
import kotlin.math.min

/**
 * A grid of keys that always fills the space it gets, on any screen. The size of a key and its text
 * follow from the size of a cell, and text that is still too wide is made smaller.
 *
 * Keys are round or a bit wider, or stretched to the width of the cell with app:keypadPill. Their fill is made from the
 * colors of the theme, and they get less round while they are pressed.
 */
class KeypadLayout @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ViewGroup(context, attrs) {
    private val columns: Int
    private val pill: Boolean

    init {
        val a = context.obtainStyledAttributes(attrs, R.styleable.KeypadLayout)
        columns = a.getInt(R.styleable.KeypadLayout_keypadColumns, 4)
        pill = a.getBoolean(R.styleable.KeypadLayout_keypadPill, false)
        a.recycle()
    }

    class LayoutParams(context: Context, attrs: AttributeSet?) : ViewGroup.LayoutParams(context, attrs) {
        val span: Int
        internal val role: Int
        internal var row = 0
        internal var column = 0
        internal var textSize = 0f
        internal var iconSize = 0
        internal var animator: ValueAnimator? = null

        init {
            val a = context.obtainStyledAttributes(attrs, R.styleable.KeypadLayout_Layout)
            span = a.getInt(R.styleable.KeypadLayout_Layout_layout_keypadSpan, 1)
            role = a.getInt(R.styleable.KeypadLayout_Layout_layout_keyRole, PLAIN)
            a.recycle()
        }
    }

    override fun onViewAdded(child: View) {
        super.onViewAdded(child)
        if(child is MaterialButton) fillKey(child)
        child.setOnTouchListener(::keepFastTap)
    }

    // Digits are close to the background and operators stand out more, but the text always stays readable
    private fun fillKey(key: MaterialButton) {
        val strength = when((key.layoutParams as LayoutParams).role) {
            NUMBER -> 0.09
            OPERATOR -> 0.24
            else -> return
        }
        val background = context.getThemeColor(R.attr.darkViewColor)
        val accent = context.getThemeColor(R.attr.calcTextDefaultColor)
        val text = key.currentTextColor
        val wanted = min(4.5, contrast(text, background))
        val fill = (10 downTo 0).map { blend(background, accent, strength * it / 10) }.first { contrast(text, it) >= wanted }
        key.backgroundTintList = ColorStateList.valueOf(fill)
    }

    private fun animateCorners(key: MaterialButton, pressed: Boolean) {
        val params = key.layoutParams as LayoutParams
        if(params.role == PLAIN || key.height == 0) return

        params.animator?.cancel()
        val round = min(key.width, key.height) / 2
        params.animator = ValueAnimator.ofInt(key.cornerRadius.coerceAtMost(round), if(pressed) (round * 0.5f).toInt() else round).apply {
            duration = if(pressed) 90 else 260
            interpolator = DecelerateInterpolator()
            addUpdateListener { key.cornerRadius = it.animatedValue as Int }
            start()
        }
    }

    /**
     * While the app is busy, the end of one tap can be handled after the next tap on the same key has started.
     * The key is then no longer pressed when the finger is lifted, and Android ignores the second tap.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun keepFastTap(key: View, event: MotionEvent): Boolean {
        if(key is MaterialButton && key.isEnabled) when(event.actionMasked){
            MotionEvent.ACTION_DOWN -> animateCorners(key, true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> animateCorners(key, false)
        }
        if(event.actionMasked == MotionEvent.ACTION_UP && key.isEnabled && !key.isPressed){
            val inside = event.x >= 0 && event.y >= 0 && event.x < key.width && event.y < key.height
            if(inside) key.isPressed = true
        }
        return false
    }

    override fun generateLayoutParams(attrs: AttributeSet?) = LayoutParams(context, attrs)
    override fun checkLayoutParams(p: ViewGroup.LayoutParams?) = p is LayoutParams
    override fun shouldDelayChildPressedState() = false

    private val cells get() = (0 until childCount).map { getChildAt(it) }.filter { it.visibility != GONE }

    private fun placeInGrid(): Int {
        var row = 0
        var column = 0
        for(child in cells){
            val params = child.layoutParams as LayoutParams
            if(column + params.span > columns){
                row++
                column = 0
            }
            params.row = row
            params.column = column
            column += params.span
        }
        return row + 1
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val rows = placeInGrid()
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = if(MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) dp(64f).toInt() * rows
            else MeasureSpec.getSize(heightMeasureSpec)

        val cellWidth = (width - paddingLeft - paddingRight).coerceAtLeast(0).toFloat() / columns
        val cellHeight = (height - paddingTop - paddingBottom).coerceAtLeast(0).toFloat() / rows

        for(child in cells){
            val params = child.layoutParams as LayoutParams
            val available = cellWidth * params.span

            if(child is MaterialButton){
                measureKey(child, params, available, cellHeight)
            }
            else{
                val heightSpec = if(params.height == ViewGroup.LayoutParams.MATCH_PARENT) MeasureSpec.EXACTLY else MeasureSpec.AT_MOST
                child.measure(
                    MeasureSpec.makeMeasureSpec((available - dp(4f)).toInt().coerceAtLeast(0), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(cellHeight.toInt(), heightSpec)
                )
            }
        }
        setMeasuredDimension(width, height)
    }

    private fun measureKey(key: MaterialButton, params: LayoutParams, cellWidth: Float, cellHeight: Float) {
        if(params.textSize == 0f){
            params.textSize = key.textSize
            params.iconSize = key.iconSize
        }

        val keyHeight: Float
        val keyWidth: Float
        if(pill){
            keyHeight = min(cellHeight * 0.88f, dp(MAX_KEY))
            keyWidth = cellWidth * 0.9f
        }
        else{
            keyHeight = min(min(cellWidth, cellHeight) * 0.92f, dp(MAX_KEY))
            // Fills cells that are wider than high, without getting much longer than a round key
            keyWidth = if(params.role == PLAIN) keyHeight else min(cellWidth * 0.92f, keyHeight * 1.35f)
        }

        // The sizes in the layout files are meant for a key of this height. Text grows slower than the keys
        val ratio = keyHeight / dp(if(pill) 34f else 60f)
        val scale = if(ratio < 1) ratio else 1 + (ratio - 1) * 0.4f
        var size = min(params.textSize * scale, keyHeight * 0.6f)

        val paint = TextPaint(key.paint).apply { textSize = size }
        val textWidth = Layout.getDesiredWidth(key.text, paint)
        val maxTextWidth = keyWidth * 0.84f
        if(textWidth > maxTextWidth) size *= maxTextWidth / textWidth

        if(abs(key.textSize - size) > 0.5f) key.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        if(params.iconSize > 0){
            val iconSize = min(params.iconSize * scale, keyHeight * 0.7f).toInt()
            if(key.iconSize != iconSize) key.iconSize = iconSize
        }

        val round = min(keyWidth, keyHeight).toInt() / 2
        if(params.role != PLAIN && params.animator?.isRunning != true && key.cornerRadius != round) key.cornerRadius = round

        key.measure(
            MeasureSpec.makeMeasureSpec(keyWidth.toInt(), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(keyHeight.toInt(), MeasureSpec.EXACTLY)
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val rows = (cells.maxOfOrNull { (it.layoutParams as LayoutParams).row } ?: 0) + 1
        val cellWidth = (width - paddingLeft - paddingRight).toFloat() / columns
        val cellHeight = (height - paddingTop - paddingBottom).toFloat() / rows

        for(child in cells){
            val params = child.layoutParams as LayoutParams
            val column = if(layoutDirection == View.LAYOUT_DIRECTION_RTL) columns - params.column - params.span else params.column
            val left = (paddingLeft + cellWidth * column + (cellWidth * params.span - child.measuredWidth) / 2).toInt()
            val top = (paddingTop + cellHeight * params.row + (cellHeight - child.measuredHeight) / 2).toInt()
            child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
        }
    }

    private fun dp(value: Float) = value * resources.displayMetrics.density

    private companion object {
        const val MAX_KEY = 112f

        // The values of layout_keyRole
        const val PLAIN = 0
        const val NUMBER = 1
        const val OPERATOR = 2
    }
}
