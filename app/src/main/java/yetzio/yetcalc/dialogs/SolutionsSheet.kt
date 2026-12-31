package yetzio.yetcalc.dialogs

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import yetzio.yetcalc.R
import yetzio.yetcalc.component.CalcResult

/** Lists the solutions of [equation]. A tap on a value passes it to [onUse]. */
fun showSolutions(context: Context, equation: String, solutions: CalcResult.Solutions, onUse: (String) -> Unit) {
    val dialog = BottomSheetDialog(context)
    val inflater = LayoutInflater.from(context)
    val sheet = inflater.inflate(R.layout.sheet_solutions, null)
    val list = sheet.findViewById<ViewGroup>(R.id.solutionList)

    sheet.findViewById<TextView>(R.id.solutionEquation).text = equation
    sheet.findViewById<View>(R.id.solutionNote).isVisible = solutions.mayHaveMore

    for ((index, line) in solutions.lines.withIndex()) {
        if (index > 0) inflater.inflate(R.layout.item_divider, list)
        for (assignment in line) {
            val row = inflater.inflate(R.layout.item_solution, list, false)
            // Inequalities have no single value
            val value = assignment.substringAfter(" = ", "")
            row.findViewById<TextView>(R.id.solutionText).text = assignment
            row.setOnClickListener {
                onUse(value.ifEmpty { assignment })
                dialog.dismiss()
            }
            row.findViewById<View>(R.id.solutionCopy).setOnClickListener {
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("yetCalc", value.ifEmpty { assignment }))
                dialog.dismiss()
            }
            list.addView(row)
        }
    }

    dialog.setContentView(sheet)
    (sheet.parent as View).setBackgroundColor(android.graphics.Color.TRANSPARENT)
    dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
    dialog.show()
}
