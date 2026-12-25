package yetzio.yetcalc.widget

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.text.Layout
import android.text.TextPaint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.ActionMode
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.doOnPreDraw
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textview.MaterialTextView
import yetzio.yetcalc.R
import kotlin.math.abs

interface CalcTextListener {
    fun onUpdate()
    fun onCutText()
    fun onSolve(selectedText: String): String
}

class CalcText : TextInputEditText {
    var listeners: ArrayList<CalcTextListener> = ArrayList()
    private val SOLVE_ACTION_ID = 1000

    constructor(context: Context?) : super(context!!)
    constructor(context: Context?, attrs: AttributeSet?) : super(context!!, attrs)
    constructor(context: Context?, attrs: AttributeSet?, defStyle: Int) : super(context!!, attrs, defStyle)

    init {
        customSelectionActionModeCallback = object : ActionMode.Callback {
            override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                menu.add(Menu.NONE, SOLVE_ACTION_ID, Menu.NONE, "Solve")
                return true
            }

            override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
                return false
            }

            override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                return when (item.itemId) {
                    SOLVE_ACTION_ID -> {
                        handleSolveAction()
                        mode.finish()
                        true
                    }
                    else -> false
                }
            }

            override fun onDestroyActionMode(mode: ActionMode) {}
        }
    }

    // Some keyboards show up by themselves for text editors, even with showSoftInputOnFocus turned off
    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        return if(showSoftInputOnFocus) super.onCreateInputConnection(outAttrs) else null
    }

    /** If set, long text gets smaller to fit, down to about half of this size. Longer text scrolls. */
    var maxTextSize = 0f
        set(value) {
            field = value
            fitText()
        }

    private fun fitText() {
        if(maxTextSize <= 0f) return

        val available = width - compoundPaddingLeft - compoundPaddingRight
        val paint = TextPaint(paint).apply { textSize = maxTextSize }
        val needed = Layout.getDesiredWidth(text ?: "", paint)

        val scale = if(available <= 0 || needed <= available) 1f else (available / needed * 0.98f).coerceAtLeast(0.55f)
        val size = maxTextSize * scale
        if(abs(textSize - size) > 0.5f) setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
    }

    override fun onTextChanged(text: CharSequence?, start: Int, lengthBefore: Int, lengthAfter: Int) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter)
        fitText()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if(w != oldw) post { fitText() }
    }

    fun scrollToStart() {
        doOnPreDraw {
            post { layout?.let { scrollTo(it.getLineLeft(0).toInt().coerceAtLeast(0), 0) } }
        }
    }

    fun addListener(listener: CalcTextListener) {
        try {
            listeners.add(listener)
        } catch (e: NullPointerException) {
            e.printStackTrace()
        }
    }

    private fun handleSolveAction() {
        val selectedText = text.toString().substring(selectionStart, selectionEnd)

        val solveResult = listeners.firstNotNullOfOrNull { listener ->
            runCatching { listener.onSolve(selectedText) }.getOrNull()
        }

        solveResult?.let { result ->
            showSolveResultDialog(selectedText, result)
        }
    }

    private fun showSolveResultDialog(expression: String, result: String) {
        val dialogView = LayoutInflater.from(context).inflate(R.layout.expression_solve_dialog, null)
        val expressionTextView = dialogView.findViewById<MaterialTextView>(R.id.tv_expression)
        val resultTextView = dialogView.findViewById<MaterialTextView>(R.id.tv_result)
        val btnCopy = dialogView.findViewById<MaterialButton>(R.id.btn_copy)
        val btnShare = dialogView.findViewById<MaterialButton>(R.id.btn_share)
        val btnClose = dialogView.findViewById<MaterialButton>(R.id.btn_close)

        val dialog = MaterialAlertDialogBuilder(context, com.google.android.material.R.style.ThemeOverlay_Material3_MaterialAlertDialog)
            .setView(dialogView)
            .create()

        expressionTextView.apply {
            setText(expression)
        }

        resultTextView.apply {
            setText(result)
        }

        // Copy button
        btnCopy.setOnClickListener {
            (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                .setPrimaryClip(ClipData.newPlainText("Solved Result", result))
            dialog.dismiss()
        }

        // Share button
        btnShare.setOnClickListener {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "Expression: $expression\nResult: $result")
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share Result"))
            dialog.dismiss()
        }

        btnClose.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }

    override fun onTextContextMenuItem(id: Int): Boolean {
        val consumed = super.onTextContextMenuItem(id)
        when (id) {
            android.R.id.cut -> onTextCut()
            android.R.id.paste -> onTextPaste()
            android.R.id.copy -> onTextCopy()
        }
        return consumed
    }

    // Keys of a hardware keyboard
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val before = text.toString()
        val handled = super.onKeyDown(keyCode, event)
        if(text.toString() != before) onTextPaste()
        return handled
    }

    fun onTextCut() {
        for (listener in listeners)
            listener.onCutText()
    }

    fun onTextCopy() {}

    fun onTextPaste() {
        for (listener in listeners)
            listener.onUpdate()
    }
}