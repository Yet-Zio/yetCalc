package yetzio.yetcalc.widget

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.InputDevice
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.OverScroller
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import yetzio.yetcalc.R
import yetzio.yetcalc.component.blend
import yetzio.yetcalc.component.isDark
import yetzio.yetcalc.component.contrast
import yetzio.yetcalc.graph.Analyzer
import yetzio.yetcalc.graph.Camera
import yetzio.yetcalc.graph.Curve
import yetzio.yetcalc.graph.GraphOptions
import yetzio.yetcalc.graph.Labels
import yetzio.yetcalc.graph.LineStyle
import yetzio.yetcalc.graph.Plot
import yetzio.yetcalc.graph.PointKind
import yetzio.yetcalc.graph.Sampler
import yetzio.yetcalc.graph.Scene
import yetzio.yetcalc.graph.Viewport
import yetzio.yetcalc.utils.getThemeColor
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

// Hues that stay different with color vision deficiencies
private val HUES = intArrayOf(0xFF0072B2.toInt(), 0xFFD55E00.toInt(), 0xFF009E73.toInt(), 0xFFCC79A7.toInt(), 0xFFE69F00.toInt(), 0xFF56B4E9.toInt(), 0xFF8A4FD0.toInt(), 0xFFB3202C.toInt())

private const val CURVE_CONTRAST = 3.0

/** The colors of curves, changed as little as needed to be seen on the background of the theme. */
fun graphColors(background: Int): IntArray = IntArray(HUES.size) { i ->
    val target = if (isDark(background)) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    (0..20).map { blend(HUES[i], target, it / 20.0) }.firstOrNull { contrast(it, background) >= CURVE_CONTRAST } ?: target
}

/** A place on a curve that is shown with its coordinates. */
class Trace(val line: Int, val x: Double, val y: Double, val kind: PointKind?)

/** Draws a [Scene] and lets the user move, zoom and follow curves. */
class GraphView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val background = context.getThemeColor(R.attr.calcBackgroundDefault)
    private val foreground = context.getThemeColor(R.attr.textExpressionColor)
    val colors = graphColors(background)

    var camera = Camera()
        set(value) {
            field = value.limited()
            invalidate()
        }
    var options = GraphOptions()
        set(value) { field = value; invalidate() }
    /** Both axes keep the same relation to each other while zooming. */
    var keepsRatio = true
    var scene: Scene? = null
        set(value) {
            if (field !== value) {
                field = value
                shapes = value?.curves?.map { Shape(it, value.view) }.orEmpty()
                trace = trace?.let(::refreshed)
                invalidate()
            }
        }
    var trace: Trace? = null
        private set(value) { field = value; onTrace?.invoke(value); invalidate() }

    /** The visible part changed, so that a new scene is needed. */
    var onCamera: ((Camera) -> Unit)? = null
    /** A curve was tapped, or null for a tap next to all curves. */
    var onSelect: ((Int?) -> Unit)? = null
    var onTrace: ((Trace?) -> Unit)? = null

    private fun paint(color: Int, width: Float = 1f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val minorPaint = paint(blend(background, foreground, 0.06))
    private val majorPaint = paint(blend(background, foreground, 0.16))
    private val axisPaint = paint(blend(background, foreground, 0.7), 1.5f)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = blend(background, foreground, 0.75)
        textSize = 12 * resources.displayMetrics.scaledDensity
        typeface = ResourcesCompat.getFont(context, R.font.nunitosans)
    }
    private val haloPaint = Paint(textPaint).apply {
        color = background
        style = Paint.Style.STROKE
        strokeWidth = 3 * density
    }
    private val curvePaint = paint(foreground)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val matrix = Matrix()
    private val box = RectF()

    /** The view with the current camera. */
    val viewport: Viewport get() = camera.view(width / density.toDouble(), height / density.toDouble())
    val widthDp get() = (width / density).toInt()
    val heightDp get() = (height / density).toInt()

    private fun toX(x: Double) = ((x - camera.x) / camera.unitX * density + width / 2.0).toFloat()
    private fun toY(y: Double) = ((camera.y - y) / camera.unitY * density + height / 2.0).toFloat()
    private fun fromX(x: Float) = camera.x + (x - width / 2.0) / density * camera.unitX
    private fun fromY(y: Float) = camera.y - (y - height / 2.0) / density * camera.unitY

    /** A curve in parts of the size of the drawn area, which stay exact at every zoom. */
    private inner class Shape(val curve: Curve, view: Viewport) {
        val lines = Path()
        val area = Path()
        val bitmap: Bitmap? = curve.mask?.let { mask ->
            val color = ColorUtils.setAlphaComponent(colors[curve.line.color], 70)
            Bitmap.createBitmap(IntArray(mask.inside.size) { if (mask.inside[it]) color else 0 }, mask.columns, mask.rows, Bitmap.Config.ARGB_8888)
        }

        init {
            fun x(x: Double) = ((x - view.left) / view.width * SIZE).toFloat()
            fun y(y: Double) = ((view.top - y) / view.height * SIZE).toFloat()
            val side = (curve.plot as? Plot.OfX)?.side ?: 0
            for (line in curve.parts) {
                lines.moveTo(x(line[0]), y(line[1]))
                for (i in 2 until line.size step 2) lines.lineTo(x(line[i]), y(line[i + 1]))
                if (side != 0) {
                    val end = if (side > 0) y(view.top) else y(view.bottom)
                    area.moveTo(x(line[0]), end)
                    for (i in line.indices step 2) area.lineTo(x(line[i]), y(line[i + 1]).coerceIn(0f, SIZE))
                    area.lineTo(x(line[line.size - 2]), end)
                    area.close()
                }
            }
        }
    }

    private var shapes: List<Shape> = emptyList()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        onCamera?.invoke(camera)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(background)
        val view = viewport
        val columns = max((width / density / 70).toInt(), 2)
        val rows = max((height / density / 60).toInt(), 2)
        val stepX = if (options.piLabels) Labels.piStep(view.width, columns) else Sampler.gridStep(view.width, columns)
        val stepY = if (keepsRatio && !options.piLabels && camera.unitX == camera.unitY) stepX else Sampler.gridStep(view.height, rows)
        val ticksX = Sampler.ticks(view.left, view.right, stepX)
        val ticksY = Sampler.ticks(view.bottom, view.top, stepY)
        if (options.grid) drawGrid(canvas, view, stepX, stepY, ticksX, ticksY)

        scene?.let { scene ->
            // From the parts of the drawn area to the screen
            matrix.setScale(
                (scene.view.width / camera.unitX * density / SIZE).toFloat(), (scene.view.height / camera.unitY * density / SIZE).toFloat()
            )
            matrix.postTranslate(toX(scene.view.left), toY(scene.view.top))
            for (shape in shapes) drawArea(canvas, shape)
        }
        if (options.axes) {
            canvas.drawLine(toX(0.0), 0f, toX(0.0), height.toFloat(), axisPaint)
            canvas.drawLine(0f, toY(0.0), width.toFloat(), toY(0.0), axisPaint)
        }
        for (shape in shapes) if (shape.curve.line.id != scene?.selected) drawCurve(canvas, shape)
        if (options.labels) drawLabels(canvas, stepX, stepY, ticksX, ticksY)
        for (shape in shapes) if (shape.curve.line.id == scene?.selected) drawCurve(canvas, shape)
        drawPoints(canvas)
        trace?.let { drawTrace(canvas, it) }
    }

    private fun drawGrid(canvas: Canvas, view: Viewport, stepX: Double, stepY: Double, ticksX: List<Double>, ticksY: List<Double>) {
        for (x in Sampler.ticks(view.left, view.right, stepX / 5)) canvas.drawLine(toX(x), 0f, toX(x), height.toFloat(), minorPaint)
        for (y in Sampler.ticks(view.bottom, view.top, stepY / 5)) canvas.drawLine(0f, toY(y), width.toFloat(), toY(y), minorPaint)
        for (x in ticksX) canvas.drawLine(toX(x), 0f, toX(x), height.toFloat(), majorPaint)
        for (y in ticksY) canvas.drawLine(0f, toY(y), width.toFloat(), toY(y), majorPaint)
    }

    private fun drawLabels(canvas: Canvas, stepX: Double, stepY: Double, ticksX: List<Double>, ticksY: List<Double>) {
        val gap = 4 * density
        val line = textPaint.textSize
        fun text(value: String, x: Float, y: Float) {
            canvas.drawText(value, x, y, haloPaint)
            canvas.drawText(value, x, y, textPaint)
        }
        // The numbers stay at the edge when the axis is outside
        val baseline = (toY(0.0) + line + gap).coerceIn(line + gap, height - gap * 2)
        for (x in ticksX) {
            if (abs(x) < stepX / 2) continue
            val label = if (options.piLabels) Labels.piTick(x, stepX) else Labels.tick(x, stepX)
            val place = toX(x) - textPaint.measureText(label) / 2
            if (place > gap && place + textPaint.measureText(label) < width - gap) text(label, place, baseline)
        }
        for (y in ticksY) {
            if (abs(y) < stepY / 2) continue
            val label = Labels.tick(y, stepY)
            val size = textPaint.measureText(label)
            val place = (toX(0.0) - size - gap * 1.5f).coerceIn(gap, max(width - size - gap, gap))
            val height = toY(y) + line * 0.35f
            if (height > line && height < this.height - gap && abs(height - baseline) > line * 0.9f) text(label, place, height)
        }
        if (toX(0.0) in 0f..width.toFloat() && toY(0.0) in 0f..height.toFloat()) text("0", toX(0.0) - textPaint.measureText("0") - gap * 1.5f, baseline)
    }

    private fun drawArea(canvas: Canvas, shape: Shape) {
        shape.bitmap?.let { bitmap ->
            box.set(0f, 0f, SIZE, SIZE)
            matrix.mapRect(box)
            canvas.drawBitmap(bitmap, null, box, bitmapPaint)
        }
        if (!shape.area.isEmpty) {
            shape.area.transform(matrix, path)
            fillPaint.color = ColorUtils.setAlphaComponent(colors[shape.curve.line.color], 50)
            canvas.drawPath(path, fillPaint)
        }
    }

    private fun drawCurve(canvas: Canvas, shape: Shape) {
        val line = shape.curve.line
        val isSelected = line.id == scene?.selected
        curvePaint.color = colors[line.color]
        curvePaint.strokeWidth = (if (isSelected) 3.5f else 2.5f) * density

        (shape.curve.plot as? Plot.Points)?.let { plot ->
            for ((x, y) in plot.points) if (x.isFinite() && y.isFinite()) {
                fillPaint.color = background
                canvas.drawCircle(toX(x), toY(y), 6.5f * density, fillPaint)
                fillPaint.color = colors[line.color]
                canvas.drawCircle(toX(x), toY(y), 5 * density, fillPaint)
            }
            return
        }
        val isStrict = when (val plot = shape.curve.plot) {
            is Plot.OfX -> plot.strict
            is Plot.Region -> plot.strict
            else -> false
        }
        curvePaint.pathEffect = when {
            line.style == LineStyle.DASHED || isStrict && line.style == LineStyle.SOLID -> DashPathEffect(floatArrayOf(9 * density, 7 * density), 0f)
            line.style == LineStyle.DOTTED -> DashPathEffect(floatArrayOf(0.1f, 6 * density), 0f)
            else -> null
        }
        shape.lines.transform(matrix, path)
        canvas.drawPath(path, curvePaint)
    }

    private fun drawPoints(canvas: Canvas) {
        val scene = scene ?: return
        val color = shapes.find { it.curve.line.id == scene.selected }?.let { colors[it.curve.line.color] } ?: return
        for (point in scene.points) {
            fillPaint.color = color
            canvas.drawCircle(toX(point.x), toY(point.y), 5.5f * density, fillPaint)
            fillPaint.color = background
            canvas.drawCircle(toX(point.x), toY(point.y), 3.2f * density, fillPaint)
        }
    }

    private fun drawTrace(canvas: Canvas, trace: Trace) {
        val shape = shapes.find { it.curve.line.id == trace.line } ?: return
        val color = colors[shape.curve.line.color]
        val x = toX(trace.x)
        val y = toY(trace.y)
        if (x < -20 * density || x > width + 20 * density || y < -20 * density || y > height + 20 * density) return

        // The slope as a short part of the tangent
        slope(trace)?.let { slope ->
            val dy = slope * camera.unitX / camera.unitY
            val length = 34 * density / hypot(1.0, dy)
            curvePaint.pathEffect = null
            curvePaint.strokeWidth = 1.5f * density
            curvePaint.color = blend(background, foreground, 0.6)
            canvas.drawLine((x - length).toFloat(), (y + length * dy).toFloat(), (x + length).toFloat(), (y - length * dy).toFloat(), curvePaint)
        }
        fillPaint.color = ColorUtils.setAlphaComponent(color, 60)
        canvas.drawCircle(x, y, 14 * density, fillPaint)
        fillPaint.color = color
        canvas.drawCircle(x, y, 6 * density, fillPaint)

        val texts = traceTexts(trace)
        val padding = 10 * density
        val lineHeight = textPaint.textSize * 1.35f
        val boxWidth = texts.maxOf { textPaint.measureText(it) } + padding * 2
        val boxHeight = lineHeight * texts.size + padding * 1.2f
        val left = (x - boxWidth / 2).coerceIn(padding / 2, max(width - boxWidth - padding / 2, padding / 2))
        val top = if (y - boxHeight - 22 * density > 0) y - boxHeight - 22 * density else y + 22 * density
        box.set(left, top, left + boxWidth, top + boxHeight)
        fillPaint.color = context.getThemeColor(R.attr.boxBackgroundColor)
        canvas.drawRoundRect(box, 12 * density, 12 * density, fillPaint)
        curvePaint.color = color
        curvePaint.strokeWidth = 1.5f * density
        curvePaint.pathEffect = null
        canvas.drawRoundRect(box, 12 * density, 12 * density, curvePaint)
        val color0 = textPaint.color
        textPaint.color = foreground
        canvas.withTranslation(left + padding, top + padding * 0.6f + textPaint.textSize) {
            texts.forEachIndexed { i, text -> drawText(text, 0f, i * lineHeight, textPaint) }
        }
        textPaint.color = color0
    }

    /** What the box next to the marked place says. */
    fun traceTexts(trace: Trace): List<String> {
        val name = when (trace.kind) {
            PointKind.ZERO -> R.string.graph_zero
            PointKind.Y_INTERCEPT -> R.string.graph_intercept
            PointKind.MINIMUM -> R.string.graph_minimum
            PointKind.MAXIMUM -> R.string.graph_maximum
            PointKind.INFLECTION -> R.string.graph_inflection
            PointKind.INTERSECTION -> R.string.graph_intersection
            null -> null
        }
        return listOfNotNull(
            name?.let(context::getString),
            "(${Labels.coordinate(trace.x, camera.unitX)}, ${Labels.coordinate(trace.y, camera.unitY)})",
            slope(trace)?.let { context.getString(R.string.graph_slope, Labels.coordinate(it, camera.unitY / camera.unitX / 10)) }
        )
    }

    private fun slope(trace: Trace): Double? {
        val plot = scene?.curves?.find { it.line.id == trace.line }?.plot as? Plot.OfX ?: return null
        val h = max(camera.unitX / 100, abs(trace.x) * 1e-9)
        val slope = (plot.f(trace.x + h) - plot.f(trace.x - h)) / (2 * h)
        val left = (trace.y - plot.f(trace.x - h)) / h
        // A corner has no slope
        return slope.takeIf { it.isFinite() && abs(left - slope) < 0.05 * (1 + abs(slope)) }?.let { if (abs(it) < 1e-9) 0.0 else it }
    }

    // After a slider moved, the marker stays on its curve
    private fun refreshed(trace: Trace): Trace? {
        val curve = scene?.curves?.find { it.line.id == trace.line } ?: return null
        val point = scene?.points?.find { trace.kind != null && it.kind == trace.kind && abs(it.x - trace.x) < camera.unitX * 20 }
        if (point != null) return Trace(trace.line, point.x, point.y, point.kind)
        // The special points are only known after the curve was chosen
        if (!isTracing) scene?.takeIf { it.selected == trace.line }?.points?.minByOrNull { hypot(toX(it.x) - toX(trace.x), toY(it.y) - toY(trace.y)) }?.let {
            if (hypot(toX(it.x) - toX(trace.x), toY(it.y) - toY(trace.y)) < 14 * density) return Trace(trace.line, it.x, it.y, it.kind)
        }
        val plot = curve.plot as? Plot.OfX ?: return Trace(trace.line, trace.x, trace.y, null)
        return Trace(trace.line, trace.x, plot.f(trace.x), null).takeIf { it.y.isFinite() }
    }

    fun clearTrace() { trace = null }

    /** Marks a place of the curve [line], for example one from the analysis. */
    fun showPoint(line: Int, x: Double, y: Double, kind: PointKind?) {
        if (x !in viewport.left..viewport.right || y !in viewport.bottom..viewport.top) moveTo(camera.copy(x = x, y = y))
        trace = Trace(line, x, y, kind)
    }

    // ---- Touch ----

    private val scroller = OverScroller(context)
    private var animator: ValueAnimator? = null
    private var isTracing = false
    private var flungX = 0
    private var flungY = 0

    private fun changed(value: Camera) {
        camera = value
        onCamera?.invoke(camera)
    }

    /** Moves the view to another place in a short animation. */
    fun moveTo(target: Camera) {
        val end = target.limited()
        val start = camera
        animator?.cancel()
        scroller.forceFinished(true)
        if (!ValueAnimator.areAnimatorsEnabled()) return changed(end)
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                val part = (it.animatedValue as Float).toDouble()
                // The last step is exact
                changed(if (part == 1.0) end else Camera(
                    start.x + (end.x - start.x) * part, start.y + (end.y - start.y) * part,
                    start.unitX * (end.unitX / start.unitX).pow(part), start.unitY * (end.unitY / start.unitY).pow(part)
                ))
            }
            start()
        }
    }

    fun zoomBy(factor: Double) = moveTo(camera.copy(unitX = camera.unitX / factor, unitY = camera.unitY / factor))

    private fun zoomed(factorX: Double, factorY: Double, focusX: Float, focusY: Float): Camera {
        val x = fromX(focusX)
        val y = fromY(focusY)
        val next = camera.copy(unitX = camera.unitX / factorX, unitY = camera.unitY / factorY).limited()
        return next.copy(x = x - (focusX - width / 2.0) / density * next.unitX, y = y + (focusY - height / 2.0) / density * next.unitY)
    }

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val factor = detector.scaleFactor.toDouble()
            // Fingers next to each other only change the x axis
            fun axis(now: Float, before: Float) = if (now > 48 * density && before > 48 * density) (now / before).toDouble() else 1.0
            changed(
                if (keepsRatio) zoomed(factor, factor, detector.focusX, detector.focusY)
                else zoomed(axis(detector.currentSpanX, detector.previousSpanX), axis(detector.currentSpanY, detector.previousSpanY), detector.focusX, detector.focusY)
            )
            return true
        }
    }).apply { isQuickScaleEnabled = false }

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            scroller.forceFinished(true)
            animator?.cancel()
            isTracing = trace?.let { hypot(toX(it.x) - e.x, toY(it.y) - e.y) < 36 * density } == true
            return true
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val hit = nearest(e.x, e.y)
            trace = hit
            onSelect?.invoke(hit?.line)
            performClick()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            moveTo(zoomed(2.0, 2.0, e.x, e.y))
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            if (isTracing) follow(e2.x, e2.y)
            else changed(camera.copy(x = camera.x + distanceX / density * camera.unitX, y = camera.y - distanceY / density * camera.unitY))
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            if (isTracing || scaleDetector.isInProgress) return false
            flungX = 0
            flungY = 0
            scroller.fling(0, 0, velocityX.toInt(), velocityY.toInt(), Int.MIN_VALUE, Int.MAX_VALUE, Int.MIN_VALUE, Int.MAX_VALUE)
            postInvalidateOnAnimation()
            return true
        }
    })

    override fun computeScroll() {
        if (!scroller.computeScrollOffset()) return
        val dx = scroller.currX - flungX
        val dy = scroller.currY - flungY
        flungX = scroller.currX
        flungY = scroller.currY
        changed(camera.copy(x = camera.x - dx / density * camera.unitX, y = camera.y + dy / density * camera.unitY))
        postInvalidateOnAnimation()
    }

    @SuppressLint("ClickableViewAccessibility") // The gesture detector calls performClick
    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent.requestDisallowInterceptTouchEvent(true)
        scaleDetector.onTouchEvent(event)
        if (!scaleDetector.isInProgress) gestures.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) isTracing = false
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    // A mouse wheel zooms at the pointer
    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.isFromSource(InputDevice.SOURCE_CLASS_POINTER) && event.action == MotionEvent.ACTION_SCROLL) {
            val factor = 1.2.pow(event.getAxisValue(MotionEvent.AXIS_VSCROLL).toDouble())
            changed(zoomed(factor, factor, event.x, event.y))
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    // The closest place of all curves to a finger
    private fun nearest(x: Float, y: Float): Trace? {
        val limit = 26 * density
        scene?.points?.minByOrNull { hypot(toX(it.x) - x, toY(it.y) - y) }?.let { point ->
            val selected = scene?.selected
            if (selected != null && hypot(toX(point.x) - x, toY(point.y) - y) < limit) return Trace(selected, point.x, point.y, point.kind)
        }
        val hits = shapes.mapNotNull { shape -> closest(shape.curve, x, y)?.let { Pair(shape.curve.line.id, it) } }
        val (line, place) = hits.minByOrNull { (_, place) -> hypot(toX(place.first) - x, toY(place.second) - y) } ?: return null
        return Trace(line, place.first, place.second, null).takeIf { hypot(toX(it.x) - x, toY(it.y) - y) < limit }
    }

    private fun closest(curve: Curve, x: Float, y: Float): Pair<Double, Double>? {
        (curve.plot as? Plot.Points)?.let { plot -> return plot.points.minByOrNull { hypot(toX(it.first) - x, toY(it.second) - y) } }
        var best: Pair<Double, Double>? = null
        var distance = Float.MAX_VALUE
        for (line in curve.parts) for (i in 0 until line.size - 3 step 2) {
            val ax = toX(line[i])
            val ay = toY(line[i + 1])
            val bx = toX(line[i + 2])
            val by = toY(line[i + 3])
            val length = (bx - ax) * (bx - ax) + (by - ay) * (by - ay)
            val part = if (length == 0f) 0f else (((x - ax) * (bx - ax) + (y - ay) * (by - ay)) / length).coerceIn(0f, 1f)
            val d = hypot(ax + (bx - ax) * part - x, ay + (by - ay) * part - y)
            if (d < distance) {
                distance = d
                best = Pair(line[i] + (line[i + 2] - line[i]) * part, line[i + 1] + (line[i + 3] - line[i + 1]) * part)
            }
        }
        val exact = curve.plot as? Plot.OfX ?: return best
        return best?.let { (px, py) -> Pair(px, exact.f(px).takeIf { it.isFinite() } ?: py) }
    }

    // Moves the marker along its curve and holds it at special places
    private fun follow(x: Float, y: Float) {
        val old = trace ?: return
        val curve = scene?.curves?.find { it.line.id == old.line } ?: return
        if (scene?.selected == old.line) scene?.points?.minByOrNull { hypot(toX(it.x) - x, toY(it.y) - y) }?.let { point ->
            val isNear = if (curve.plot is Plot.OfX) abs(toX(point.x) - x) < 9 * density else hypot(toX(point.x) - x, toY(point.y) - y) < 12 * density
            if (isNear) {
                if (old.kind != point.kind || old.x != point.x) trace = Trace(old.line, point.x, point.y, point.kind)
                return
            }
        }
        val plot = curve.plot
        val place = if (plot is Plot.OfX) fromX(x).let { Pair(it, plot.f(it)) } else closest(curve, x, y)
        if (place != null && place.second.isFinite()) trace = Trace(old.line, place.first, place.second, null)
    }

    /** The graph as a picture. */
    fun toBitmap(): Bitmap = createBitmap(max(width, 1), max(height, 1)).also { draw(Canvas(it)) }

    /** The camera that shows the curves best, with everything that belongs to them. */
    fun fitted(): Camera {
        val scene = scene ?: return Camera()
        val points = scene.curves.mapNotNull { it.plot as? Plot.Points }.flatMap { it.points }
        val start = Camera(unitX = Camera.START_UNIT * (if (options.degrees) 36 else 1))
        var left = Double.MAX_VALUE
        var right = -Double.MAX_VALUE
        var bottom = Double.MAX_VALUE
        var top = -Double.MAX_VALUE
        fun add(x: Double, y: Double) {
            if (!x.isFinite() || !y.isFinite()) return
            left = min(left, x); right = max(right, x); bottom = min(bottom, y); top = max(top, y)
        }
        points.forEach { add(it.first, it.second) }
        if (points.isEmpty()) {
            val view = start.view(widthDp.toDouble(), heightDp.toDouble())
            for (curve in scene.curves) when (val plot = curve.plot) {
                is Plot.OfX -> {
                    val special = Analyzer(view.left, view.right, options.degrees).points(plot.f)
                    if (special.isNotEmpty()) special.forEach { add(it.x, it.y) }
                    else {
                        // Poles would make everything else flat
                        val values = (0..200).map { plot.f(view.left + view.width * it / 200) }.filter { it.isFinite() }.sorted()
                        if (values.isNotEmpty()) {
                            add(view.left, values[values.size / 4])
                            add(view.right, values[values.size * 3 / 4])
                        }
                    }
                }
                is Plot.OfY, is Plot.Region -> Unit
                else -> for (line in curve.parts) for (i in line.indices step 2) add(line[i], line[i + 1])
            }
        }
        if (left > right || widthDp == 0 || heightDp == 0) return start
        if (points.isEmpty() && scene.curves.any { it.plot is Plot.OfX }) {
            // Enough space around the special points to see where the curve goes
            val space = max((right - left) * 0.6, start.unitX * widthDp / 7).coerceAtMost(max(start.unitX * widthDp / 2 - (right - left) / 2, start.unitX * widthDp / 20))
            left -= space
            right += space
        }
        val unitX = max((right - left) * 1.15 / widthDp, 1e-9)
        val unitY = max((top - bottom) * 1.5 / heightDp, 1e-9)
        val middle = Camera((left + right) / 2, (bottom + top) / 2, unitX, unitY)
        val isFlat = right - left < 1e-9 || top - bottom < 1e-9
        return when {
            isFlat -> middle.copy(unitX = if (right - left < 1e-9) start.unitX else unitX, unitY = start.unitY)
            // The same scale on both axes looks right as long as it does not hide too much
            keepsRatio && unitY / unitX in 0.05..3.0 || keepsRatio && scene.curves.any { it.plot is Plot.Polar || it.plot is Plot.Implicit || it.plot is Plot.Parametric } ->
                max(unitX, unitY).let { middle.copy(unitX = it, unitY = it) }
            else -> middle
        }.limited()
    }

    private companion object {
        const val SIZE = 1000f
    }
}
