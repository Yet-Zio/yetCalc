package yetzio.yetcalc.floating

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.service.quicksettings.TileService
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import kotlin.math.abs
import android.widget.TextView
import android.widget.SeekBar
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.view.children
import androidx.core.view.updateLayoutParams
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import androidx.core.content.edit
import yetzio.yetcalc.component.SharedPrefs
import yetzio.yetcalc.component.displayNumber
import kotlinx.coroutines.launch
import yetzio.yetcalc.R
import yetzio.yetcalc.component.CalcResult
import yetzio.yetcalc.component.Calculator
import yetzio.yetcalc.component.ResultLoader
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.component.loadSettings
import yetzio.yetcalc.models.HistoryViewModel
import yetzio.yetcalc.utils.copyToClipboard
import yetzio.yetcalc.utils.setVibOnClick
import yetzio.yetcalc.widget.KeypadLayout

private const val CHANNEL = "floating"
private const val NOTIFICATION_ID = 1
private const val ACTION_CLOSE = "yetzio.yetcalc.CLOSE_FLOATING"

private const val WIDTH_DP = 264
private const val KEYPAD_DP = 280
private const val OTHER_DP = 170 // Everything above the keys and some space around the window

/** Shows a small calculator above other apps until it is closed. Android requires a notification for that. */
class FloatingCalcService : Service() {
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val calculator = Calculator()
    private val resultLoader = ResultLoader(mainScope, calculator::evaluate)
    private val input = KeypadInput()

    private lateinit var windowManager: WindowManager
    private var window: View? = null
    private var headerWindow: View? = null
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var headerParams: WindowManager.LayoutParams
    private lateinit var expressionText: TextView
    private lateinit var resultText: TextView
    private var opacity = 0.92f
    private var isActive = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        setRunning(true)
        windowManager = getSystemService(WindowManager::class.java)
        calculator.m_history.ctx = applicationContext
        calculator.m_history.histViewModel = HistoryViewModel.getInstance()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CLOSE) {
            stopSelf()
            return START_NOT_STICKY
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, createNotification(), type)
        calculator.loadSettings(getDefSharedPrefs())
        opacity = getDefSharedPrefs().getFloat(SharedPrefs.FLOATING_OPACITY_KEY, 0.92f).coerceIn(0.35f, 1f)
        if (window == null) showWindow()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        setRunning(false)
        removeWindow()
        resultLoader.dispose()
        mainScope.cancel()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The theme, font or size of the screen can be different now
        if (window != null) {
            removeWindow()
            showWindow()
        }
    }

    private fun setRunning(running: Boolean) {
        isRunning = running
        TileService.requestListeningState(this, ComponentName(this, FloatingTileService::class.java))
    }

    private fun createNotification() = run {
        val channel = NotificationChannel(CHANNEL, getString(R.string.floating_title), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)

        val close = PendingIntent.getService(
            this, 0, Intent(this, FloatingCalcService::class.java).setAction(ACTION_CLOSE), PendingIntent.FLAG_IMMUTABLE
        )
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_baseline_calculate_24)
            .setContentTitle(getString(R.string.floating_title))
            .setContentText(getString(R.string.floating_notification))
            .setContentIntent(close)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    @SuppressLint("InflateParams")
    private fun showWindow() {
        val view = LayoutInflater.from(withSavedTheme()).inflate(R.layout.floating_calc, null)
        expressionText = view.findViewById(R.id.floatingExpression)
        resultText = view.findViewById(R.id.floatingResult)
        val screen = resources.displayMetrics

        // A separate header lets the calculator body pass touches through while inactive.
        val header = view.findViewById<View>(R.id.floatingHeader)
        (view as ViewGroup).removeView(header)
        header.setBackgroundResource(R.drawable.floating_bg)
        header.clipToOutline = true
        // The complete header is the drag/toggle target; child action buttons retain their own taps.
        header.setOnTouchListener(::headerTouch)

        val keypad: KeypadLayout = view.findViewById(R.id.floatingKeypad)
        keypad.updateLayoutParams { height = dp(KEYPAD_DP).coerceAtMost(screen.heightPixels - dp(OTHER_DP)) }
        for (key in keypad.children) key.setOnClickListener { onKey(key as MaterialButton) }

        header.findViewById<View>(R.id.floatingCopy).setOnClickListener {
            copyToClipboard(resultText.text.toString().ifEmpty { input.text })
        }
        header.findViewById<View>(R.id.floatingClose).setOnClickListener { stopSelf() }

        val opacitySlider = view.findViewById<SeekBar>(R.id.floatingOpacity)
        opacitySlider.progress = (((opacity - 0.35f) / 0.65f) * 100f).toInt().coerceIn(0, 100)
        opacitySlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                opacity = 0.35f + (progress / 100f) * 0.65f
                updateWindowAppearance()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                getDefSharedPrefs().edit { putFloat(SharedPrefs.FLOATING_OPACITY_KEY, opacity) }
            }
        })

        // Keypad children receive events first. Consume unhandled body touches so
        // taps inside the active overlay cannot leak through to the app underneath.
        view.isClickable = true
        view.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) setActive(false)
            true
        }

        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        val initialX = savedX ?: ((screen.widthPixels - dp(WIDTH_DP)) / 2)
        val initialY = savedY ?: (screen.heightPixels / 5)
        val width = dp(WIDTH_DP).coerceAtMost(screen.widthPixels)

        params = WindowManager.LayoutParams(
            width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            baseFlags or (if (isActive) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            alpha = if (isActive) opacity else opacity * 0.35f
            x = initialX
            y = initialY + dp(44)
        }

        headerParams = WindowManager.LayoutParams(
            width,
            dp(44),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            baseFlags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            alpha = if (isActive) opacity else opacity * 0.8f
            x = initialX
            y = initialY
        }

        try {
            windowManager.addView(view, params)
            window = view
            windowManager.addView(header, headerParams)
            headerWindow = header
        } catch (e: RuntimeException) {
            try { windowManager.removeView(header) } catch (_: RuntimeException) { }
            try { windowManager.removeView(view) } catch (_: RuntimeException) { }
            window = null
            headerWindow = null
            Log.w("yetCalc", "Floating calculator could not be shown", e)
            stopSelf()
            return
        }

        keypad.children.forEach { it.isEnabled = isActive }
        view.post { moveTo(initialX, initialY) }
        showInput()
    }

    private fun removeWindow() {
        headerWindow?.let {
            try { windowManager.removeView(it) } catch (_: IllegalArgumentException) { }
        }
        headerWindow = null
        window?.let {
            try { windowManager.removeView(it) } catch (_: IllegalArgumentException) { }
        }
        window = null
    }

    private var downX = 0f
    private var downY = 0f
    private var downWindowX = 0
    private var downWindowY = 0
    private var headerMoved = false

    @SuppressLint("ClickableViewAccessibility")
    private fun headerTouch(@Suppress("UNUSED_PARAMETER") view: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_OUTSIDE -> {
                setActive(false)
                return true
            }
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                downWindowX = headerParams.x
                downWindowY = headerParams.y
                headerMoved = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (abs(dx) < dp(8) && abs(dy) < dp(8)) return true
                headerMoved = true
                moveTo(downWindowX + dx.toInt(), downWindowY + dy.toInt())
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!headerMoved && event.actionMasked == MotionEvent.ACTION_UP) setActive(!isActive)
                return true
            }
        }
        return true
    }

    private fun updateWindowAppearance() {
        val body = window
        val header = headerWindow
        params.alpha = if (isActive) opacity else (opacity * 0.35f).coerceIn(0.12f, 0.35f)
        val touchFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        // Assign the complete flag set on every transition, clearing NOT_TOUCHABLE when active.
        params.flags = if (isActive) touchFlags
            else touchFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        headerParams.alpha = if (isActive) opacity else opacity * 0.8f
        headerParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        try {
            if (body != null) windowManager.updateViewLayout(body, params)
            if (header != null) windowManager.updateViewLayout(header, headerParams)
        } catch (_: IllegalArgumentException) {
            // The overlay may have been removed during a configuration change.
        }
    }

    private fun setActive(active: Boolean) {
        if (isActive == active) return
        isActive = active
        window?.findViewById<KeypadLayout>(R.id.floatingKeypad)?.let { keypad ->
            keypad.children.forEach { it.isEnabled = active }
        }
        updateWindowAppearance()
    }

    /** Move the header and calculator body together, preserving their shared position. */
    private fun moveTo(x: Int, y: Int) {
        val body = window ?: return
        val header = headerWindow ?: return
        val totalHeight = dp(44) + body.height
        val maxX = (resources.displayMetrics.widthPixels - body.width).coerceAtLeast(0)
        val maxY = (resources.displayMetrics.heightPixels - totalHeight).coerceAtLeast(0)
        val left = x.coerceIn(0, maxX)
        val top = y.coerceIn(0, maxY)
        savedX = left
        savedY = top
        headerParams.x = left
        headerParams.y = top
        params.x = left
        params.y = top + dp(44)
        windowManager.updateViewLayout(header, headerParams)
        windowManager.updateViewLayout(body, params)
    }

    private fun onKey(key: MaterialButton) {
        setVibOnClick(applicationContext)
        when (key.id) {
            R.id.floatingClear -> input.clear()
            R.id.floatingDelete -> input.delete()
            R.id.floatingBracket -> input.typeBracket()
            R.id.floatingEquals -> {
                calculate()
                return
            }
            // The text of the key is not always what is calculated, like ÷
            else -> input.type(key.tag as? String ?: key.text.toString())
        }
        showInput()
    }

    private fun showInput() {
        expressionText.text = input.text
        if (input.canCalculate()) {
            // Unfinished input is usually invalid, errors are only shown on =
            resultLoader.load(input.text) { resultText.text = (it as? CalcResult.Value)?.text?.let { value -> displayNumber(value, getDefSharedPrefs().getInt(SharedPrefs.DISPLAY_PRECISION_KEY, 6).coerceIn(3, 15)) } ?: "" }
        } else {
            resultLoader.cancel()
            resultText.text = ""
        }
    }

    private fun calculate() {
        if (!input.canCalculate()) return

        val expression = input.text
        resultLoader.loadNow(expression) { result ->
            when (result) {
                is CalcResult.Value -> {
                    input.showResult(result.text)
                    showInput()
                    ioScope.launch { calculator.addToHistory(expression, result.text) }
                }
                is CalcResult.Error -> resultText.setText(result.message)
            }
        }
    }

    companion object {
        var isRunning = false
            private set

        // Where the user left the window
        private var savedX: Int? = null
        private var savedY: Int? = null
    }
}
