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
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.view.children
import androidx.core.view.updateLayoutParams
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import yetzio.yetcalc.R
import yetzio.yetcalc.component.CalcResult
import yetzio.yetcalc.component.Calculator
import yetzio.yetcalc.component.ResultLoader
import yetzio.yetcalc.component.getDefSharedPrefs
import yetzio.yetcalc.component.loadSettings
import yetzio.yetcalc.extension.ExtensionStore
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
    private val calculator = Calculator()
    private val resultLoader = ResultLoader(mainScope, calculator::evaluate)
    private val input = KeypadInput()

    private lateinit var windowManager: WindowManager
    private var window: View? = null
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var expressionText: TextView
    private lateinit var resultText: TextView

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
        calculator.library = ExtensionStore.get(this).library
        calculator.loadSettings(getDefSharedPrefs())
        if (window == null) showWindow()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        setRunning(false)
        removeWindow()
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

        val keypad: KeypadLayout = view.findViewById(R.id.floatingKeypad)
        keypad.updateLayoutParams { height = dp(KEYPAD_DP).coerceAtMost(screen.heightPixels - dp(OTHER_DP)) }
        for (key in keypad.children) key.setOnClickListener { onKey(key as MaterialButton) }

        view.findViewById<View>(R.id.floatingCopy).setOnClickListener { copyToClipboard(resultText.text.toString().ifEmpty { input.text }) }
        view.findViewById<View>(R.id.floatingClose).setOnClickListener { stopSelf() }
        view.findViewById<View>(R.id.floatingHeader).setOnTouchListener(::drag)

        // Not focusable, so the keyboard and the back gesture still belong to the app below
        params = WindowManager.LayoutParams(
            dp(WIDTH_DP).coerceAtMost(screen.widthPixels), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = savedX ?: ((screen.widthPixels - width) / 2)
            y = savedY ?: (screen.heightPixels / 5)
        }

        try {
            windowManager.addView(view, params)
        } catch (e: RuntimeException) {
            // The permission was taken away
            Log.w("yetCalc", "Floating calculator could not be shown", e)
            stopSelf()
            return
        }
        window = view
        view.post { moveTo(params.x, params.y) }
        showInput()
    }

    private fun removeWindow() {
        window?.let(windowManager::removeView)
        window = null
    }

    private var dragX = 0f
    private var dragY = 0f

    @SuppressLint("ClickableViewAccessibility")
    private fun drag(@Suppress("UNUSED_PARAMETER") view: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragX = params.x - event.rawX
                dragY = params.y - event.rawY
            }
            MotionEvent.ACTION_MOVE -> moveTo((dragX + event.rawX).toInt(), (dragY + event.rawY).toInt())
        }
        return true
    }

    /** Keeps the whole window on the screen. */
    private fun moveTo(x: Int, y: Int) {
        val view = window ?: return
        params.x = x.coerceIn(0, (resources.displayMetrics.widthPixels - view.width).coerceAtLeast(0))
        params.y = y.coerceIn(0, (resources.displayMetrics.heightPixels - view.height).coerceAtLeast(0))
        savedX = params.x
        savedY = params.y
        windowManager.updateViewLayout(view, params)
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
            resultLoader.load(input.text) { resultText.text = it.shown ?: "" }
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
                    CoroutineScope(Dispatchers.IO).launch { calculator.addToHistory(expression, result.text) }
                }
                is CalcResult.Formula, is CalcResult.Solutions -> resultText.text = result.shown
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
