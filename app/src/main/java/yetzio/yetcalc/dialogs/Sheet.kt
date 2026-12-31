package yetzio.yetcalc.dialogs

import android.content.Context
import android.content.res.ColorStateList
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputLayout
import yetzio.yetcalc.R
import yetzio.yetcalc.utils.getThemeColor

/** Shows [content] as a sheet in the colors of the theme. */
fun showSheet(context: Context, content: View): BottomSheetDialog {
    val dialog = BottomSheetDialog(context)
    dialog.setContentView(content)
    // The background of the sheet itself is seen behind the navigation bar, and only exists after the first layout
    (content.parent as View).doOnLayout { it.backgroundTintList = ColorStateList.valueOf(context.getThemeColor(R.attr.boxBackgroundColor)) }
    dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
    dialog.behavior.skipCollapsed = true
    dialog.show()
    return dialog
}

/** A sheet with a title and rows. Everything is added before [show]. */
class ListSheet(val context: Context, title: CharSequence) {
    constructor(context: Context, @StringRes title: Int) : this(context, context.getString(title))

    private val inflater = LayoutInflater.from(context)
    private val root = inflater.inflate(R.layout.sheet_list, null)
    val content: ViewGroup = root.findViewById(R.id.sheetContent)
    private var dialog: BottomSheetDialog? = null

    init {
        root.findViewById<TextView>(R.id.sheetTitle).text = title
    }

    fun show() { dialog = showSheet(context, root) }
    fun dismiss() { dialog?.dismiss() }

    fun text(text: CharSequence): TextView = (inflater.inflate(R.layout.item_sheet_text, content, false) as TextView).also {
        it.text = text
        content.addView(it)
    }

    fun text(@StringRes text: Int) = text(context.getString(text))

    /** A row that closes the sheet, unless [closes] is false. */
    fun action(text: CharSequence, @DrawableRes icon: Int?, closes: Boolean = true, onClick: (() -> Unit)?): View {
        val row = inflater.inflate(R.layout.item_sheet_action, content, false)
        row.findViewById<TextView>(R.id.actionText).text = text
        row.findViewById<ImageView>(R.id.actionIcon).apply { if (icon == null) isVisible = false else setImageResource(icon) }
        if (onClick == null) row.background = null else row.setOnClickListener {
            if (closes) dismiss()
            onClick()
        }
        content.addView(row)
        return row
    }

    fun action(@StringRes text: Int, @DrawableRes icon: Int?, onClick: () -> Unit) = action(context.getString(text), icon, true, onClick)

    /** A small button at the end of a [row], like delete. */
    fun endButton(row: View, @DrawableRes icon: Int, @StringRes description: Int, onClick: () -> Unit) {
        row.findViewById<MaterialButton>(R.id.actionEnd).apply {
            isVisible = true
            setIconResource(icon)
            contentDescription = context.getString(description)
            setOnClickListener { onClick() }
        }
    }

    fun toggle(@StringRes text: Int, isChecked: Boolean, onChange: (Boolean) -> Unit) {
        val row = action(context.getString(text), null, closes = false) {}
        val switch = row.findViewById<MaterialSwitch>(R.id.actionSwitch)
        switch.isVisible = true
        switch.isChecked = isChecked
        row.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = MaterialSwitch::class.java.name
                info.isCheckable = true
                info.isChecked = switch.isChecked
            }
        }
        row.setOnClickListener {
            switch.isChecked = !switch.isChecked
            onChange(switch.isChecked)
        }
    }

    fun field(@StringRes hint: Int, value: String, isNumber: Boolean = true, parent: ViewGroup = content): EditText {
        val box = inflater.inflate(R.layout.item_sheet_field, parent, false) as TextInputLayout
        box.hint = context.getString(hint)
        parent.addView(box)
        return box.findViewById<EditText>(R.id.fieldText).apply {
            inputType = if (isNumber) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
                else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setText(value)
            id = View.generateViewId()
        }
    }
}
