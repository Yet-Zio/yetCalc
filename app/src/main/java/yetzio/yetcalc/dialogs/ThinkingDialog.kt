package yetzio.yetcalc.dialogs

import android.content.Context
import android.view.LayoutInflater
import android.widget.TextView
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import yetzio.yetcalc.R
import yetzio.yetcalc.widget.ThinkingView
import java.math.RoundingMode
import java.text.NumberFormat

private const val LINE_TIME = 3500L

/** Shows that the language model is working, with a calculator that thinks along and a new line every few seconds. */
class ThinkingDialog(context: Context, onCancel: () -> Unit) {
    private val root = LayoutInflater.from(context).inflate(R.layout.dialog_thinking, null)
    private val picture: ThinkingView = root.findViewById(R.id.thinkingPicture)
    private val percent: TextView = root.findViewById(R.id.thinkingPercent)
    private val line: TextView = root.findViewById(R.id.thinkingLine)
    private val note: TextView = root.findViewById(R.id.thinkingNote)
    private val formula: TextView = root.findViewById(R.id.thinkingFormula)
    private val percentFormat = NumberFormat.getPercentInstance().apply { roundingMode = RoundingMode.DOWN }

    // A new order every time
    private val lines = context.resources.getStringArray(R.array.thinking_lines).toList().shuffled()
    private var next = 0
    private val changeLine = object : Runnable {
        override fun run() {
            // It is slower to read than to see, so the text only fades
            line.animate().alpha(0f).setDuration(200).withEndAction {
                line.text = lines[next++ % lines.size]
                line.animate().alpha(1f).setDuration(200)
            }
            line.postDelayed(this, LINE_TIME)
        }
    }

    private val dialog = MaterialAlertDialogBuilder(context, R.style.UnitConvDialogTheme)
        .setView(root)
        .setNegativeButton(android.R.string.cancel) { _, _ -> onCancel() }
        .setCancelable(false)
        .show().also { it.colorButtons() }

    init {
        line.text = lines[next++]
        line.postDelayed(changeLine, LINE_TIME)
    }

    /** From 0 to 1, or null while it is not known. */
    fun showProgress(progress: Float?) {
        picture.progress = progress
        percent.isInvisible = progress == null
        if (progress != null) percent.text = percentFormat.format(progress)
    }

    fun showPreparing(isPreparing: Boolean) { note.isVisible = isPreparing && !formula.isVisible }

    /** What the model has written so far. */
    fun showFormula(text: String) {
        picture.isWriting = text.isNotEmpty()
        if (text.isNotEmpty()) note.isVisible = false
        formula.isVisible = text.isNotEmpty()
        formula.text = text
    }

    fun dismiss() {
        line.removeCallbacks(changeLine)
        dialog.dismiss()
    }
}
