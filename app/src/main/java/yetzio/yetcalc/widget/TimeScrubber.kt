package yetzio.yetcalc.widget

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import yetzio.yetcalc.component.MINUTES_PER_DAY
import kotlin.math.abs

/** Lets [view] be swiped to change the time. Its width is one day, and the page can still be scrolled up and down. */
class TimeScrubber(private val view: View) {
    /** Called when a swipe starts, and then with all the minutes it moved so far. */
    var onStart: () -> Unit = {}
    var onMove: (minutes: Double) -> Unit = {}

    private val slop = ViewConfiguration.get(view.context).scaledTouchSlop
    private var startX = 0f
    private var startY = 0f
    private var isSwiping = false

    @SuppressLint("ClickableViewAccessibility")
    fun onTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.x
                startY = event.y
                isSwiping = false
            }
            MotionEvent.ACTION_MOVE -> {
                val moved = event.x - startX
                if (!isSwiping && abs(moved) > slop && abs(moved) > abs(event.y - startY)) {
                    isSwiping = true
                    startX = event.x
                    view.parent.requestDisallowInterceptTouchEvent(true)
                    onStart()
                }
                if (isSwiping) onMove((event.x - startX).toDouble() / view.width * MINUTES_PER_DAY)
            }
        }
        return true
    }
}
